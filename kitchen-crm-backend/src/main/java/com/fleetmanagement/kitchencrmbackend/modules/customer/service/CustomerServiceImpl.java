package com.fleetmanagement.kitchencrmbackend.modules.customer.service;

import com.fleetmanagement.kitchencrmbackend.modules.customer.dto.*;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.*;
import com.fleetmanagement.kitchencrmbackend.modules.customer.repository.*;
import com.fleetmanagement.kitchencrmbackend.modules.architect.entity.Architect;
import com.fleetmanagement.kitchencrmbackend.modules.architect.repository.ArchitectRepository;
import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.ProjectTypes;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional
public class CustomerServiceImpl implements CustomerService {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.design.service.DesignJobService designJobService;

    @Autowired
    private CustomerPipelineRepository pipelineRepository;

    @Autowired
    private WorkflowHistoryRepository workflowHistoryRepository;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.quotation.service.QuotationStageEffects quotationStageEffects;
    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.quotation.service.QuotationApprovals quotationApprovals;
    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.quotationwork.service.QuotationWorkStageEffects quotationWorkStageEffects;
    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.customer.stagerequest.StageRequestCloser stageRequestCloser;

    @Autowired
    private ArchitectRepository architectRepository;

    @Override
    public ApiResponse<Page<CustomerDto>> getAllCustomers(String search, String name, String email,
                                                          Customer.CustomerStatus status,
                                                          Customer.LeadSourceType leadSourceType,
                                                          String address, String kitchenTypes, String projectType,
                                                          LocalDateTime createdFrom, LocalDateTime createdTo,
                                                          Pageable pageable) {
        return getAllCustomers(search, name, email, status, leadSourceType, address, kitchenTypes, projectType,
                createdFrom, createdTo, false, pageable);
    }

    @Override
    public ApiResponse<Page<CustomerDto>> getAllCustomers(String search, String name, String email,
                                                          Customer.CustomerStatus status,
                                                          Customer.LeadSourceType leadSourceType,
                                                          String address, String kitchenTypes, String projectType,
                                                          LocalDateTime createdFrom, LocalDateTime createdTo,
                                                          boolean starredOnly, Pageable pageable) {
        Specification<Customer> spec = CustomerSpecifications.withFilters(
                search, name, email, status, leadSourceType, address, kitchenTypes, projectType,
                createdFrom, createdTo);
        if (starredOnly) {
            spec = spec.and((root, query, cb) -> cb.isTrue(root.get("highlighted")));
        }
        Page<Customer> customers = customerRepository.findAll(spec, pageable);
        Page<CustomerDto> customerDtos = customers.map(this::convertToDto);
        return ApiResponse.success(customerDtos);
    }

    @Override
    public ApiResponse<CustomerDto> setHighlighted(Long id, boolean highlighted) {
        if (customerRepository.setHighlighted(id, highlighted) == 0) {
            return ApiResponse.error("Customer not found");
        }
        Customer customer = customerRepository.findById(id).orElse(null);
        if (customer == null) {
            return ApiResponse.error("Customer not found");
        }
        customer.setHighlighted(highlighted); // the update query bypassed the loaded entity
        return ApiResponse.success(highlighted ? "Customer starred" : "Star removed", convertToDto(customer));
    }

    @Override
    public ApiResponse<CustomerDto> getCustomerById(Long id) {
        Customer customer = customerRepository.findById(id).orElse(null);
        if (customer == null) {
            return ApiResponse.error("Customer not found");
        }
        return ApiResponse.success(convertToDto(customer));
    }

    @Override
    public ApiResponse<CustomerDto> createCustomer(CustomerCreateDto customerCreateDto, String createdBy,
                                                   boolean mayChooseStage) {
        if (customerCreateDto.getEmail() != null &&
                customerRepository.existsByEmail(customerCreateDto.getEmail())) {
            return ApiResponse.error("Email already exists");
        }
        if (!ProjectTypes.anyChosen(customerCreateDto.getProjectTypes())) {
            return ApiResponse.error(ProjectTypes.REQUIRED);
        }
        // Quotation Stage needs the customer's design, and a customer that does not exist yet has
        // none: it is reached from the customer's page, where the design PDF is uploaded.
        if (mayChooseStage && customerCreateDto.getStatus() == Customer.CustomerStatus.QUOTE_GIVEN) {
            return ApiResponse.error("Add the customer first, then move them to Quotation Stage with the design");
        }

        Customer customer = convertToEntity(customerCreateDto);
        if (!mayChooseStage) {
            // Choosing a stage is not theirs to do: whatever was sent, the customer starts as a Lead.
            customer.setStatus(Customer.CustomerStatus.LEAD);
        }

        customer.setLeadSourceType(customerCreateDto.getLeadSourceType() != null
                ? customerCreateDto.getLeadSourceType()
                : Customer.LeadSourceType.NONE);

        // Project network. On create, absent and empty both simply mean "nobody".
        List<ProjectNetworkMemberDto> members = resolveIncomingNetwork(
                customerCreateDto.getProjectNetwork(),
                customerCreateDto.getLeadSources(),
                customerCreateDto.getArchitectId(),
                customerCreateDto.getReferralName(), customerCreateDto.getReferralContact(),
                customerCreateDto.getReferralLocation(), customerCreateDto.getReferralDesignation(),
                customerCreateDto.getReferralFirm(), customerCreateDto.getReferralEmail(),
                customerCreateDto.getManualLeadName(), customerCreateDto.getManualLeadContact());
        try {
            applyProjectNetwork(customer, members != null ? members : List.of());
        } catch (ProjectNetworkException e) {
            return ApiResponse.error(e.getMessage());
        }

        Customer savedCustomer = customerRepository.save(customer);

        // Create initial pipeline entry
        CustomerPipeline pipeline = new CustomerPipeline();
        pipeline.setCustomer(savedCustomer);
        pipelineRepository.save(pipeline);

        // Create workflow history entry
        WorkflowHistory history = new WorkflowHistory();
        history.setCustomer(savedCustomer);
        history.setPreviousState(null);
        history.setNewState(savedCustomer.getStatus().name());
        history.setChangedBy(createdBy);
        history.setChangeReason("Customer created");
        history.setTimestamp(LocalDateTime.now());
        workflowHistoryRepository.save(history);

        return ApiResponse.success("Customer created successfully", convertToDto(savedCustomer));
    }

    @Override
    public ApiResponse<CustomerDto> updateCustomer(Long id, CustomerDto customerDto, String updatedBy) {
        Customer existingCustomer = customerRepository.findById(id).orElse(null);
        if (existingCustomer == null) {
            return ApiResponse.error("Customer not found");
        }

        // Check email uniqueness. Objects.equals, not existingCustomer.getEmail().equals(...):
        // email is optional, so the stored value is routinely null, and dereferencing it threw an
        // NPE (HTTP 500) on every attempt to add an email to a customer that did not have one.
        if (customerDto.getEmail() != null &&
                !Objects.equals(existingCustomer.getEmail(), customerDto.getEmail()) &&
                customerRepository.existsByEmail(customerDto.getEmail())) {
            return ApiResponse.error("Email already exists");
        }

        // Null = the form did not send it (an older screen, or a save that only touches something
        // else): the types stay. A list must name at least one. Checked here, written only after
        // the project network below has been accepted: the entity is managed, so anything set on
        // it before an error answer would still be flushed with the transaction.
        if (customerDto.getProjectTypes() != null && !ProjectTypes.anyChosen(customerDto.getProjectTypes())) {
            return ApiResponse.error(ProjectTypes.REQUIRED);
        }

        existingCustomer.setName(customerDto.getName());
        existingCustomer.setContact(customerDto.getContact());
        existingCustomer.setEmail(customerDto.getEmail());
        existingCustomer.setAddress(customerDto.getAddress());
        existingCustomer.setKitchenTypes(customerDto.getKitchenTypes());
        existingCustomer.setSqft(customerDto.getSqft());
        existingCustomer.setPlace(customerDto.getPlace());
        existingCustomer.setContactPerson(customerDto.getContactPerson());
        existingCustomer.setFollowUpNotes(customerDto.getFollowUpNotes());

        // Explicit, and easy to forget: without this the form's Lead source would appear to save
        // and silently not, the way status still does (status is changed through
        // updateCustomerStatus instead, which records the note and the history entry).
        if (customerDto.getLeadSourceType() != null) {
            existingCustomer.setLeadSourceType(customerDto.getLeadSourceType());
        }

        // Project network: null means "not specified, leave it alone"; a list (including an
        // empty one) replaces it wholesale.
        List<ProjectNetworkMemberDto> members = resolveIncomingNetwork(
                customerDto.getProjectNetwork(),
                customerDto.getLeadSources(),
                customerDto.getArchitectId(),
                customerDto.getReferralName(), customerDto.getReferralContact(),
                customerDto.getReferralLocation(), customerDto.getReferralDesignation(),
                customerDto.getReferralFirm(), customerDto.getReferralEmail(),
                customerDto.getManualLeadName(), customerDto.getManualLeadContact());
        if (members != null) {
            try {
                applyProjectNetwork(existingCustomer, members);
            } catch (ProjectNetworkException e) {
                return ApiResponse.error(e.getMessage());
            }
        }
        String typesBefore = existingCustomer.getProjectTypes();
        if (customerDto.getProjectTypes() != null) {
            existingCustomer.setProjectTypes(ProjectTypes.format(customerDto.getProjectTypes()));
        }

        Customer updatedCustomer = customerRepository.save(existingCustomer);
        // A design per project type: the customer's designs follow a change of their types.
        designJobService.projectTypesChanged(updatedCustomer, typesBefore);

        // Create workflow history entry
        WorkflowHistory history = new WorkflowHistory();
        history.setCustomer(updatedCustomer);
        history.setPreviousState("Customer Update");
        history.setNewState("Customer Updated");
        history.setChangedBy(updatedBy);
        history.setChangeReason("Customer information updated");
        history.setTimestamp(LocalDateTime.now());
        workflowHistoryRepository.save(history);

        return ApiResponse.success("Customer updated successfully", convertToDto(updatedCustomer));
    }

    @Override
    public ApiResponse<String> deleteCustomer(Long id) {
        Customer customer = customerRepository.findById(id).orElse(null);
        if (customer == null) {
            return ApiResponse.error("Customer not found");
        }

        customerRepository.delete(customer);
        return ApiResponse.success("Customer deleted successfully");
    }

    @Override
    public ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus,
                                                    String changedBy, String reason) {
        return updateCustomerStatus(id, newStatus, changedBy, reason, null, null, null, null, false);
    }

    @Override
    public ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus, String changedBy,
                                                    String reason, Long designerId, java.time.LocalDate designDueDate,
                                                    String designPriority, Long changedByUserId, boolean changedByAdmin) {
        return updateCustomerStatus(id, newStatus, changedBy, reason, designerId, designDueDate, designPriority,
                changedByUserId, changedByAdmin, null);
    }

    @Override
    public ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus, String changedBy,
                                                    String reason, Long designerId, java.time.LocalDate designDueDate,
                                                    String designPriority, Long changedByUserId, boolean changedByAdmin,
                                                    Long approveQuotationId) {
        return updateCustomerStatus(id, newStatus, changedBy, reason, designerId, designDueDate, designPriority,
                null, null, null, changedByUserId, changedByAdmin, approveQuotationId);
    }

    @Override
    public ApiResponse<String> updateCustomerStatus(Long id, Customer.CustomerStatus newStatus, String changedBy,
                                                    String reason, Long designerId, java.time.LocalDate designDueDate,
                                                    String designPriority, Long wardrobeDesignerId,
                                                    java.time.LocalDate wardrobeDesignDueDate, String wardrobeDesignPriority,
                                                    Long changedByUserId, boolean changedByAdmin,
                                                    Long approveQuotationId) {
        Customer customer = customerRepository.findById(id).orElse(null);
        if (customer == null) {
            return ApiResponse.error("Customer not found");
        }

        // Saved again in the stage they are in: nothing happens and nothing is written — except the
        // admin handing a design that waits for a designer to one (Design Stage, from To assign).
        // A designer is changed in Designs, never by setting the stage again.
        if (customer.getStatus() == newStatus && !(newStatus == Customer.CustomerStatus.DESIGN_STAGE && changedByAdmin
                && designJobService.waitingForDesigner(id))) {
            return ApiResponse.success("Already in " + stageLabel(newStatus));
        }

        // Back from Follow Up to Design or Quotation Stage: staff ask the admin (the owner's rule,
        // 2026-10-29). The screens send the request when they get this answer.
        if (!changedByAdmin && com.fleetmanagement.kitchencrmbackend.modules.customer.stagerequest.CustomerStageRequestService
                .needsApproval(customer.getStatus(), newStatus)) {
            return ApiResponse.error(com.fleetmanagement.kitchencrmbackend.modules.customer.stagerequest.CustomerStageRequestService.NEEDS_APPROVAL);
        }

        // Confirmed approves one completed quotation: a chosen one must be one of them.
        String choiceError = quotationStageEffects.checkChoice(id, newStatus, approveQuotationId);
        if (choiceError != null) {
            return ApiResponse.error(choiceError);
        }

        // Moving to Design assigns the design to a designer when the admin does it. Validated before
        // anything is written, so a missing/invalid designer leaves the status unchanged.
        if (newStatus == Customer.CustomerStatus.DESIGN_STAGE) {
            // One choice per design (the owner's rule, 2026-12-24): the first for the kitchen design
            // or a customer's only one, the second for the wardrobe design.
            com.fleetmanagement.kitchencrmbackend.modules.design.service.DesignJobService.DesignChoice first =
                    new com.fleetmanagement.kitchencrmbackend.modules.design.service.DesignJobService.DesignChoice(
                            designerId, designDueDate, designPriority);
            com.fleetmanagement.kitchencrmbackend.modules.design.service.DesignJobService.DesignChoice second =
                    new com.fleetmanagement.kitchencrmbackend.modules.design.service.DesignJobService.DesignChoice(
                            wardrobeDesignerId, wardrobeDesignDueDate, wardrobeDesignPriority);
            java.util.List<String> types = com.fleetmanagement.kitchencrmbackend.modules.design.rules.DesignTypes
                    .typesOf(customer.getProjectTypes());
            java.util.Map<String, com.fleetmanagement.kitchencrmbackend.modules.design.service.DesignJobService.DesignChoice>
                    choices = new java.util.HashMap<>();
            if (types.size() == 1) {
                choices.put(types.get(0), designerId != null || wardrobeDesignerId == null ? first : second);
            } else {
                choices.put(com.fleetmanagement.kitchencrmbackend.modules.design.rules.DesignTypes.KITCHEN, first);
                choices.put(com.fleetmanagement.kitchencrmbackend.modules.design.rules.DesignTypes.WARDROBE, second);
            }
            String designError = designJobService.ensureAssignedForDesignStage(
                    customer, choices, reason, changedByUserId, changedByAdmin);
            if (designError != null) {
                return ApiResponse.error(designError);
            }
        }

        // Quotation Stage needs the customer's design: approved in Designs, or uploaded as an existing
        // one (the upload endpoint moves the customer itself, so this path only confirms it is there).
        if (newStatus == Customer.CustomerStatus.QUOTE_GIVEN
                && customer.getStatus() != Customer.CustomerStatus.QUOTE_GIVEN) {
            String designError = designJobService.requireDesignForQuotationStage(customer);
            if (designError != null) {
                return ApiResponse.error(designError);
            }
        }

        // Out of Design Stage while a designer is making the design: only the admin, and the design is
        // then cancelled (the owner's rule, 2026-10-29). Staff wait for the admin's approval of it.
        boolean leavesDesign = customer.getStatus() == Customer.CustomerStatus.DESIGN_STAGE
                && newStatus != Customer.CustomerStatus.DESIGN_STAGE;
        String designWith = leavesDesign ? designJobService.openDesignWith(id) : null;
        if (designWith != null && !changedByAdmin) {
            return ApiResponse.error("The design is still with " + designWith
                    + ". The customer moves on when the admin approves it; ask the admin to move them otherwise");
        }

        String previousStatus = customer.getStatus().name();
        boolean stageChanges = customer.getStatus() != newStatus;
        boolean leavesConfirmed = quotationStageEffects.leavesConfirmed(id, newStatus);
        customer.setStatus(newStatus);
        customerRepository.save(customer);

        // Out of Confirmed (but not to Lost): the approval was theirs as a confirmed customer, so it is
        // taken back — confirming them again approves one quotation, never a second one.
        int approvalsTakenBack = leavesConfirmed ? quotationApprovals.takeBack(id) : 0;

        // Confirmed / Lost carry the customer's quotations with them (see QuotationStageEffects).
        int quotationsChanged = stageChanges ? quotationStageEffects.apply(id, newStatus, approveQuotationId, changedBy) : 0;
        boolean designCancelled = designWith != null && designJobService.cancelOpenDesign(id);
        // A request to move them, still waiting, is overtaken by this move.
        if (stageChanges) {
            stageRequestCloser.customerMoved(id, stageLabel(newStatus));
        }
        // Back to Design, or Lost: quotation work for them leaves the board (see QuotationWorkStageEffects).
        int workRemoved = stageChanges ? quotationWorkStageEffects.customerMoved(id, newStatus) : 0;

        // Create workflow history entry
        WorkflowHistory history = new WorkflowHistory();
        history.setCustomer(customer);
        history.setPreviousState(previousStatus);
        history.setNewState(newStatus.name());
        history.setChangedBy(changedBy);
        history.setChangeReason(reason != null ? reason : "Status updated");
        history.setTimestamp(LocalDateTime.now());
        workflowHistoryRepository.save(history);

        String takenBack = com.fleetmanagement.kitchencrmbackend.modules.quotation.service.QuotationApprovals.takenBack(approvalsTakenBack)
                + com.fleetmanagement.kitchencrmbackend.modules.quotationwork.service.QuotationWorkStageEffects.removed(workRemoved)
                + (designCancelled ? "; the design " + designWith + " was making is cancelled" : "");
        if (quotationsChanged > 0) {
            String what = newStatus == Customer.CustomerStatus.CONFIRMED ? "approved" : "cancelled";
            return ApiResponse.success("Customer status updated; " + quotationsChanged
                    + (quotationsChanged == 1 ? " quotation " : " quotations ") + what + takenBack);
        }
        return ApiResponse.success(takenBack.isEmpty() ? "Customer status updated successfully" : "Customer status updated" + takenBack);
    }

    private static String stageLabel(Customer.CustomerStatus s) {
        return switch (s) {
            case LEAD -> "Lead";
            case POTENTIAL -> "Potential";
            case DESIGN_STAGE -> "Design Stage";
            case QUOTE_GIVEN -> "Quotation Stage";
            case FOLLOW_UP -> "Follow Up";
            case NEGOTIATIONS -> "Negotiations";
            case CONFIRMED -> "Confirmed";
            case LOST -> "Lost";
        };
    }

    @Override
    public ApiResponse<Map<String, Long>> getCustomerStatistics(String projectType) {
        Map<String, Long> stats = new HashMap<>();
        CustomerSpecifications.ProjectTypeFilter filter = CustomerSpecifications.projectTypeFilter(projectType);

        for (Customer.CustomerStatus status : Customer.CustomerStatus.values()) {
            Long count = filter == null
                    ? customerRepository.countByStatus(status)
                    : customerRepository.count(CustomerSpecifications.hasProjectType(filter)
                            .and((root, query, cb) -> cb.equal(root.get("status"), status)));
            stats.put(status.name().toLowerCase(), count);
        }

        stats.put("total", filter == null
                ? customerRepository.count()
                : customerRepository.count(CustomerSpecifications.hasProjectType(filter)));

        return ApiResponse.success(stats);
    }

    private CustomerDto convertToDto(Customer customer) {
        CustomerDto dto = new CustomerDto();
        dto.setId(customer.getId());
        dto.setName(customer.getName());
        dto.setHighlighted(Boolean.TRUE.equals(customer.getHighlighted()));
        dto.setContact(customer.getContact());
        dto.setEmail(customer.getEmail());
        dto.setAddress(customer.getAddress());
        dto.setKitchenTypes(customer.getKitchenTypes());
        dto.setProjectTypes(ProjectTypes.list(customer.getProjectTypes()));
        dto.setSqft(customer.getSqft());
        dto.setPlace(customer.getPlace());
        dto.setContactPerson(customer.getContactPerson());
        dto.setFollowUpNotes(customer.getFollowUpNotes());
        dto.setStatus(customer.getStatus());
        dto.setCreatedAt(customer.getCreatedAt());
        dto.setUpdatedAt(customer.getUpdatedAt());
        
        // A null memberType means the row holds a pre-V95 channel value the converter cannot map
        // to a person. V95 deletes those, so this only guards a database written by an older jar
        // after the migration — dropping the row beats rendering a blank entry the form then
        // refuses to save.
        List<ProjectNetworkMemberDto> network = customer.getProjectNetwork().stream()
                .filter(m -> m.getMemberType() != null)
                .map(this::toMemberDto)
                .toList();
        dto.setProjectNetwork(network);
        dto.setLeadSourceType(customer.getLeadSourceType());

        // Legacy fields, still emitted so an older cached bundle keeps rendering.
        dto.setLeadSources(network);
        if (customer.getArchitect() != null) {
            dto.setArchitectId(customer.getArchitect().getId());
            dto.setArchitectName(customer.getArchitect().getArchitectureName());
        }
        dto.setManualLeadName(customer.getManualLeadName());
        dto.setManualLeadContact(customer.getManualLeadContact());
        dto.setReferralName(customer.getReferralName());
        dto.setReferralContact(customer.getReferralContact());
        dto.setReferralLocation(customer.getReferralLocation());
        dto.setReferralDesignation(customer.getReferralDesignation());
        dto.setReferralFirm(customer.getReferralFirm());
        dto.setReferralEmail(customer.getReferralEmail());

        return dto;
    }

    /** Thrown when an incoming network member references an architect that does not exist. */
    private static class ProjectNetworkException extends RuntimeException {
        ProjectNetworkException(String message) {
            super(message);
        }
    }

    /**
     * Replaces the customer's project network with exactly {@code incoming}.
     *
     * <p>Follows the same replace-children idiom as ApplianceCustomerServiceImpl.applyDto:
     * clear the existing collection in place (orphanRemoval deletes the rows) and re-add, with
     * sortOrder taken from list position. Never reassign the list — that breaks orphanRemoval.
     */
    private void applyProjectNetwork(Customer customer, List<ProjectNetworkMemberDto> incoming) {
        // Build and fully validate the replacement list BEFORE touching the customer. The old
        // order — clear first, resolve architects inside the loop — meant an unknown architect id
        // threw half-way through, and because the caller catches that and returns an error
        // response rather than rethrowing, this @Transactional method returned normally and
        // COMMITTED: orphanRemoval had already deleted every existing row. The user saw "save
        // failed" while their project network was destroyed.
        List<CustomerProjectNetworkMember> replacement = new ArrayList<>();

        for (ProjectNetworkMemberDto dto : incoming) {
            CustomerProjectNetworkMember.MemberType type = dto.effectiveType();
            // Null covers both a blank row and a stale bundle sending a channel value that is
            // no longer a person; either way there is nobody to record.
            if (type == null) {
                continue;
            }

            CustomerProjectNetworkMember member = new CustomerProjectNetworkMember();

            if (type.isLinked() && dto.getArchitectId() != null) {
                Architect architect = architectRepository.findById(dto.getArchitectId())
                        .orElseThrow(() -> new ProjectNetworkException(
                                "Architect not found: " + dto.getArchitectId()));
                member.setMemberType(type);
                member.setArchitect(architect);
                // Firm/phone live on the architects row; they are not duplicated here.
            } else {
                // A linked type with no record behind it is a shape nothing can render or save,
                // so it becomes a referral, which keeps the text and is a valid row. Without
                // keeping the text, opening a legacy architect-sourced customer and saving an
                // unrelated field would silently wipe the referrer's name and number.
                member.setMemberType(CustomerProjectNetworkMember.MemberType.REFERRAL);
                member.setReferralName(trimToNull(dto.getReferralName()));
                member.setReferralContact(trimToNull(dto.getReferralContact()));
                member.setReferralLocation(trimToNull(dto.getReferralLocation()));
                member.setReferralDesignation(trimToNull(dto.getReferralDesignation()));
                member.setReferralFirm(trimToNull(dto.getReferralFirm()));
                member.setReferralEmail(trimToNull(dto.getReferralEmail()));
            }

            member.setSortOrder(replacement.size());
            replacement.add(member);
        }

        // Nothing below can fail, so the collection is only ever cleared on a path that commits
        // the full replacement. Clear in place — reassigning the list breaks orphanRemoval.
        customer.clearProjectNetwork();
        replacement.forEach(customer::addProjectNetworkMember);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Decides what an incoming payload means for the project network.
     *
     * <p>Returns {@code null} for "not specified — leave it alone", or a list to replace it with
     * (an empty list clears it).
     *
     * <p>The two fallbacks exist only so a cached older frontend bundle still saves across a
     * deploy: {@code leadSources} was this field's name before V95, and before V92 the referrer
     * was a handful of flat columns, which fold into a single REFERRAL member.
     */
    private List<ProjectNetworkMemberDto> resolveIncomingNetwork(
            List<ProjectNetworkMemberDto> projectNetwork,
            List<ProjectNetworkMemberDto> legacyLeadSources,
            Long legacyArchitectId,
            String referralName, String referralContact,
            String referralLocation, String referralDesignation,
            String referralFirm, String referralEmail,
            String manualLeadName, String manualLeadContact) {
        if (projectNetwork != null) {
            return projectNetwork;
        }
        if (legacyLeadSources != null) {
            return legacyLeadSources;
        }

        if (legacyArchitectId == null
                && !StringUtils.hasText(manualLeadName)
                && !StringUtils.hasText(referralName)) {
            return null;
        }

        ProjectNetworkMemberDto dto = new ProjectNetworkMemberDto();
        if (legacyArchitectId != null) {
            dto.setMemberType(CustomerProjectNetworkMember.MemberType.ARCHITECT);
            dto.setArchitectId(legacyArchitectId);
        } else {
            dto.setMemberType(CustomerProjectNetworkMember.MemberType.REFERRAL);
        }
        dto.setReferralName(StringUtils.hasText(referralName) ? referralName : manualLeadName);
        dto.setReferralContact(StringUtils.hasText(referralContact) ? referralContact : manualLeadContact);
        dto.setReferralLocation(referralLocation);
        dto.setReferralDesignation(referralDesignation);
        dto.setReferralFirm(referralFirm);
        dto.setReferralEmail(referralEmail);
        return List.of(dto);
    }

    private ProjectNetworkMemberDto toMemberDto(CustomerProjectNetworkMember member) {
        ProjectNetworkMemberDto dto = new ProjectNetworkMemberDto();
        dto.setId(member.getId());
        dto.setMemberType(member.getMemberType());
        // Legacy name, emitted so an older cached bundle still renders the entry.
        dto.setSourceType(member.getMemberType() != null ? member.getMemberType().name() : null);
        dto.setSortOrder(member.getSortOrder());

        Architect architect = member.getArchitect();
        if (architect != null) {
            dto.setArchitectId(architect.getId());
            dto.setArchitectName(architect.getArchitectureName());
            dto.setArchitectFirm(architect.getFirm());
            dto.setArchitectContact(architect.getContactNumber());
            dto.setArchitectPartnerType(architect.getPartnerType());
        }

        dto.setReferralName(member.getReferralName());
        dto.setReferralContact(member.getReferralContact());
        dto.setReferralLocation(member.getReferralLocation());
        dto.setReferralDesignation(member.getReferralDesignation());
        dto.setReferralFirm(member.getReferralFirm());
        dto.setReferralEmail(member.getReferralEmail());
        return dto;
    }

    private Customer convertToEntity(CustomerCreateDto dto) {
        Customer customer = new Customer();
        customer.setName(dto.getName());
        customer.setContact(dto.getContact());
        customer.setEmail(dto.getEmail());
        customer.setAddress(dto.getAddress());
        customer.setKitchenTypes(dto.getKitchenTypes());
        customer.setProjectTypes(ProjectTypes.format(dto.getProjectTypes()));
        customer.setSqft(dto.getSqft());
        customer.setPlace(dto.getPlace());
        customer.setContactPerson(dto.getContactPerson());
        customer.setFollowUpNotes(dto.getFollowUpNotes());
        customer.setStatus(dto.getStatus() != null ? dto.getStatus() : Customer.CustomerStatus.LEAD);
        return customer;
    }
}