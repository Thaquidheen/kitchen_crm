package com.fleetmanagement.kitchencrmbackend.modules.customer.controller;

import com.fleetmanagement.kitchencrmbackend.modules.customer.dto.*;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import com.fleetmanagement.kitchencrmbackend.modules.customer.service.CustomerService;
import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import com.fleetmanagement.kitchencrmbackend.modules.permission.service.PermissionService;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/customers")
@CrossOrigin(origins = "*", maxAge = 3600)
public class CustomerController {

    /**
     * Sort keys are interpolated straight into Sort.by(), which throws
     * PropertyReferenceException — surfacing as a 500 — for anything that is not a mapped
     * scalar property. That includes leadSourceType now it is a collection, and has always
     * included any typo a client sends. Unknown keys fall back to createdAt.
     */
    private static final Set<String> SORTABLE = Set.of(
            "name", "email", "contact", "status", "place", "sqft", "createdAt", "updatedAt");

    @Autowired
    private CustomerService customerService;

    @Autowired
    private PermissionService permissionService;

    /**
     * What a person without "See customer details" gets: enough to pick the customer by name
     * (quotations, designs), and none of the contact details, notes or network.
     */
    private static CustomerDto nameOnly(CustomerDto full) {
        CustomerDto dto = new CustomerDto();
        dto.setId(full.getId());
        dto.setName(full.getName());
        dto.setHighlighted(full.getHighlighted());
        dto.setPlace(full.getPlace());
        dto.setKitchenTypes(full.getKitchenTypes());
        dto.setProjectTypes(full.getProjectTypes());
        dto.setStatus(full.getStatus());
        dto.setCreatedAt(full.getCreatedAt());
        dto.setUpdatedAt(full.getUpdatedAt());
        return dto;
    }

    /**
     * What a person without "See architects and builders" gets of the project network: who is
     * involved (name, firm, partner type — what the architect picker gives them too) but not a
     * linked architect's or builder's phone, which is the Architects module's to show. Referral
     * people are typed on the customer itself and stay. The legacy leadSources holds the same
     * entries as projectNetwork; both are cleared.
     */
    private static void hidePartnerContacts(CustomerDto dto) {
        if (dto == null) {
            return;
        }
        hideContactsIn(dto.getProjectNetwork());
        hideContactsIn(dto.getLeadSources());
    }

    private static void hideContactsIn(List<ProjectNetworkMemberDto> members) {
        if (members != null) {
            members.forEach(m -> m.setArchitectContact(null));
        }
    }

    /** Every customer answer carrying the network goes through here before it leaves. */
    private void trimForViewer(ApiResponse<CustomerDto> response, UserPrincipal viewer) {
        if (response != null && response.getData() != null
                && !permissionService.can(viewer, Permission.ARCHITECTS_VIEW)) {
            hidePartnerContacts(response.getData());
        }
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<CustomerDto>>> getAllCustomers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Customer.CustomerStatus status,
            @RequestParam(required = false) Customer.LeadSourceType leadSourceType,
            @RequestParam(required = false) String address,
            @RequestParam(required = false) String kitchenTypes,
            @RequestParam(required = false) String projectType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(required = false) Boolean highlighted,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        String safeSortBy = SORTABLE.contains(sortBy) ? sortBy : "createdAt";
        // Starred customers stay at the top, whatever the chosen sort (as on Architects).
        Sort sort = Sort.by(Sort.Order.desc("highlighted")).and(sortDir.equalsIgnoreCase("desc") ?
                Sort.by(safeSortBy).descending() : Sort.by(safeSortBy).ascending());
        boolean starredOnly = Boolean.TRUE.equals(highlighted);
        Pageable pageable = PageRequest.of(page, size, sort);

        LocalDateTime createdFromDt = createdFrom != null ? createdFrom.atStartOfDay() : null;
        LocalDateTime createdToDt = createdTo != null ? createdTo.atTime(LocalTime.MAX) : null;

        boolean seesDetails = permissionService.can(currentUser, Permission.CUSTOMERS_VIEW);
        // Without the details a search may only look at the name, or a phone number could be
        // confirmed by trying it.
        ApiResponse<Page<CustomerDto>> response = seesDetails
                ? customerService.getAllCustomers(
                        search, name, email, status, leadSourceType, address, kitchenTypes, projectType,
                        createdFromDt, createdToDt, starredOnly, pageable)
                : customerService.getAllCustomers(
                        null, name != null ? name : search, null, status, null, null, null, projectType,
                        createdFromDt, createdToDt, starredOnly, pageable);
        if (!seesDetails && response.getData() != null) {
            response.setData(response.getData().map(CustomerController::nameOnly));
        } else if (response.getData() != null && !permissionService.can(currentUser, Permission.ARCHITECTS_VIEW)) {
            response.getData().getContent().forEach(CustomerController::hidePartnerContacts);
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/statistics")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getCustomerStatistics(
            @RequestParam(required = false) String projectType) {
        return ResponseEntity.ok(customerService.getCustomerStatistics(projectType));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerDto>> getCustomerById(@PathVariable Long id,
                                                                    @AuthenticationPrincipal UserPrincipal currentUser) {
        ApiResponse<CustomerDto> response = customerService.getCustomerById(id);
        if (response.getSuccess()) {
            if (response.getData() != null && !permissionService.can(currentUser, Permission.CUSTOMERS_VIEW)) {
                response.setData(nameOnly(response.getData()));
            }
            trimForViewer(response, currentUser);
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CustomerDto>> createCustomer(
            @Valid @RequestBody CustomerCreateDto customerCreateDto,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        ApiResponse<CustomerDto> response = customerService.createCustomer(
                customerCreateDto, currentUser.getName(),
                permissionService.can(currentUser, Permission.CUSTOMERS_CHANGE_STAGE));
        trimForViewer(response, currentUser);

        if (response.getSuccess()) {
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.badRequest().body(response);
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerDto>> updateCustomer(
            @PathVariable Long id,
            @Valid @RequestBody CustomerDto customerDto,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        ApiResponse<CustomerDto> response = customerService.updateCustomer(
                id, customerDto, currentUser.getName());
        trimForViewer(response, currentUser);

        if (response.getSuccess()) {
            return ResponseEntity.ok(response);
        } else {
            return ResponseEntity.badRequest().body(response);
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<String>> deleteCustomer(@PathVariable Long id) {
        return ResponseEntity.ok(customerService.deleteCustomer(id));
    }

    /** Star or unstar a customer: body {"highlighted": true|false}. Shared by the whole team. */
    @PatchMapping("/{id}/highlight")
    public ResponseEntity<ApiResponse<CustomerDto>> setHighlighted(@PathVariable Long id,
                                                                   @RequestBody Map<String, Object> body,
                                                                   @AuthenticationPrincipal UserPrincipal currentUser) {
        boolean on = body != null && Boolean.TRUE.equals(body.get("highlighted"));
        ApiResponse<CustomerDto> result = customerService.setHighlighted(id, on);
        trimForViewer(result, currentUser);
        return Boolean.TRUE.equals(result.getSuccess())
                ? ResponseEntity.ok(result)
                : ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND).body(result);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<String>> updateCustomerStatus(
            @PathVariable Long id,
            @RequestParam Customer.CustomerStatus status,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) Long designerId,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate designDueDate,
            @RequestParam(required = false) String designPriority,
            @RequestParam(required = false) Long wardrobeDesignerId,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate wardrobeDesignDueDate,
            @RequestParam(required = false) String wardrobeDesignPriority,
            @RequestParam(required = false) Long approveQuotationId,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        // Moving to Design: the admin chooses the designer (see CustomerService); every other status,
        // and every other caller, ignores the extras. Confirmed / Lost take the quotations along.
        return ResponseEntity.ok(customerService.updateCustomerStatus(
                id, status, currentUser.getName(), reason, designerId, designDueDate, designPriority,
                wardrobeDesignerId, wardrobeDesignDueDate, wardrobeDesignPriority,
                currentUser.getId(),
                com.fleetmanagement.kitchencrmbackend.security.ViewerScope.isSuperAdmin(currentUser),
                approveQuotationId));
    }

    /**
     * What moving this customer to a stage would do to their quotations (Confirmed approves a
     * completed one, Lost cancels the open ones): shown in the status window before it is saved.
     * Names and statuses only, no amounts.
     */
    @GetMapping("/{id}/quotation-effects")
    public ResponseEntity<ApiResponse<Map<String, Object>>> quotationEffects(
            @PathVariable Long id,
            @RequestParam Customer.CustomerStatus status) {
        return ResponseEntity.ok(ApiResponse.success(quotationStageEffects.preview(id, status)));
    }

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.quotation.service.QuotationStageEffects quotationStageEffects;
}