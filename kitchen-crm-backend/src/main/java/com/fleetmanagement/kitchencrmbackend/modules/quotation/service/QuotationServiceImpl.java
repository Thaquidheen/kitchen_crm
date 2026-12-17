package com.fleetmanagement.kitchencrmbackend.modules.quotation.service;

import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.ProjectTypes;
import com.fleetmanagement.kitchencrmbackend.modules.quotation.margincode.MarginCodeService;
import com.fleetmanagement.kitchencrmbackend.modules.product.entity.Accessory;
import com.fleetmanagement.kitchencrmbackend.modules.product.entity.CabinetType;
import com.fleetmanagement.kitchencrmbackend.modules.product.entity.DoorType;
import com.fleetmanagement.kitchencrmbackend.modules.product.entity.LightProfile;
import com.fleetmanagement.kitchencrmbackend.modules.product.entity.Driver;
import com.fleetmanagement.kitchencrmbackend.modules.product.entity.Connector;
import com.fleetmanagement.kitchencrmbackend.modules.product.entity.Sensor;
import com.fleetmanagement.kitchencrmbackend.modules.product.repository.*;
import com.fleetmanagement.kitchencrmbackend.modules.quotation.dto.*;
import com.fleetmanagement.kitchencrmbackend.modules.quotation.entity.*;
import com.fleetmanagement.kitchencrmbackend.modules.quotation.repository.*;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import com.fleetmanagement.kitchencrmbackend.modules.customer.repository.CustomerRepository;
import com.fleetmanagement.kitchencrmbackend.modules.signature.entity.SignedDocument;
import com.fleetmanagement.kitchencrmbackend.modules.signature.entity.SignatureStatus;
import com.fleetmanagement.kitchencrmbackend.modules.settings.service.SystemSettingService;
import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class QuotationServiceImpl implements QuotationService {

    @Autowired
    private QuotationRepository quotationRepository;

    @Autowired
    private QuotationFolderRepository folderRepository;

    @Autowired
    private MarginCodeService marginCodes;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.quotation.editrequest.QuotationEditRequestService editRequests;

    @Autowired
    private QuotationCompletedEffects completedEffects;
    @Autowired
    private QuotationReopenedEffects reopenedEffects;
    @Autowired
    private QuotationApprovals approvals;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.quotationwork.repository.QuotationJobRepository quotationJobRepository;

    @Autowired
    private QuotationAccessoryRepository accessoryRepository;

    @Autowired
    private QuotationCabinetRepository cabinetRepository;

    @Autowired
    private QuotationDoorRepository doorRepository;

    @Autowired
    private QuotationLightingRepository lightingRepository;

    @Autowired
    private AccessoryRepository productAccessoryRepository;

    @Autowired
    private CabinetTypeRepository cabinetTypeRepository;

    @Autowired
    private DoorTypeRepository doorTypeRepository;

    @Autowired
    private LightProfileRepository lightProfileRepository;

    @Autowired
    private DriverRepository driverRepository;

    @Autowired
    private ConnectorRepository connectorRepository;

    @Autowired
    private SensorRepository sensorRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private PricingService pricingService;

    @Autowired
    private SystemSettingService systemSettingService;

    @Autowired
    private QuotationKitchenRepository kitchenRepository;

    @Autowired
    private QuotationKitchenPlanImageRepository kitchenPlanImageRepository;

    @Autowired
    private QuotationKitchenScopeDetailRepository kitchenScopeDetailRepository;

    @Autowired
    private QuotationElevationRepository elevationRepository;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.customer.repository.CustomerPlanImageRepository customerPlanImageRepository;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.customer.repository.DesignPhaseFileRepository designPhaseFileRepository;

    @Autowired
    private QuotationOtherExpenseRepository otherExpenseRepository;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.product.repository.MaterialRepository materialRepository;

    @Autowired
    private com.fleetmanagement.kitchencrmbackend.modules.product.repository.InnerPanelTypeRepository innerPanelTypeRepository;

    @Override
    public ApiResponse<Page<QuotationSummaryDto>> getAllQuotations(Long customerId, Quotation.QuotationStatus status,
                                                                   String customerName, LocalDateTime fromDate,
                                                                   LocalDateTime toDate, Pageable pageable) {
        Page<Quotation> quotations = quotationRepository.findByFilters(customerId, status, customerName, fromDate, toDate, pageable);
        Page<QuotationSummaryDto> quotationDtos = quotations.map(this::convertToSummaryDto);
        // Mark each folder's latest version. A page (or a filtered list) may hold only some versions
        // of a folder, so the latest is decided over every version of the folders on this page.
        List<Long> folderIds = quotations.getContent().stream()
                .filter(q -> q.getFolder() != null)
                .map(q -> q.getFolder().getId())
                .distinct()
                .toList();
        if (!folderIds.isEmpty()) {
            java.util.Set<Long> latest = latestOfSeveralVersions(quotationRepository.findByFolderIdIn(folderIds));
            quotationDtos.forEach(dto -> dto.setLatestInFolder(latest.contains(dto.getId())));
        }
        return ApiResponse.success(quotationDtos);
    }

    @Override
    public ApiResponse<QuotationDto> getQuotationById(Long id, String userRole) {
        Quotation quotation = quotationRepository.findById(id).orElse(null);
        if (quotation == null) {
            return ApiResponse.error("Quotation not found");
        }

        QuotationDto dto = convertToDto(quotation, userRole);
        return ApiResponse.success(dto);
    }

    @Override
    @Transactional
    public ApiResponse<QuotationDto> createQuotation(QuotationCreateDto dto, String createdBy, String userRole) {
        // Margin codes chosen by staff who choose codes: their percentages, checked before anything is written.
        Map<String, BigDecimal> picked;
        try {
            picked = PricingView.setsMarginCodes(userRole) ? marginCodes.resolve(chosenCodes(
                    dto.getAccessoriesMarginCode(), dto.getCabinetsMarginCode(), dto.getDoorsMarginCode(),
                    dto.getLightingMarginCode(), dto.getMiscellaneousMarginCode(), dto.getAccessoriesMrpMarginCode(),
                    dto.getCabinetsMrpMarginCode(), dto.getDoorsMrpMarginCode(), dto.getLightingMrpMarginCode(),
                    dto.getMiscellaneousMrpMarginCode()),
                    dto.getSourceQuotationId() == null ? Map.of()
                            : marginsOf(quotationRepository.findById(dto.getSourceQuotationId()).orElse(null))) : Map.of();
        } catch (IllegalArgumentException e) {
            return ApiResponse.error(e.getMessage());
        }
        try {
            // Validate customer exists
            Customer customer = customerRepository.findById(dto.getCustomerId()).orElse(null);
            if (customer == null) {
                return ApiResponse.error("Customer not found");
            }

            // Create quotation
            Quotation quotation = new Quotation();
            quotation.setCustomer(customer);
            quotation.setProjectName(dto.getProjectName());

            // Folder / version assignment. "Save as New" (sourceQuotationId set) joins the source's
            // folder as the next version; a brand-new quotation gets its own new folder as V1.
            QuotationFolder folder = null;
            int versionNumber = 1;
            Quotation source = null;
            if (dto.getSourceQuotationId() != null) {
                source = quotationRepository.findById(dto.getSourceQuotationId()).orElse(null);
                if (source != null) {
                    folder = source.getFolder();
                    if (folder == null) {
                        // Source predates folders: create one and adopt the source as V1
                        folder = new QuotationFolder();
                        folder.setCustomer(source.getCustomer());
                        folder.setName(buildFolderName(source.getCustomer().getName(), source.getProjectName()));
                        folder = folderRepository.save(folder);
                        source.setFolder(folder);
                        if (source.getVersionNumber() == null) source.setVersionNumber(1);
                        quotationRepository.save(source);
                    }
                    versionNumber = quotationRepository.findMaxVersionNumberInFolder(folder.getId()) + 1;
                }
            }
            if (folder == null) {
                folder = new QuotationFolder();
                folder.setCustomer(customer);
                folder.setName(buildFolderName(customer.getName(), dto.getProjectName()));
                folder = folderRepository.save(folder);
            }
            quotation.setFolder(folder);
            quotation.setVersionNumber(versionNumber);
            quotation.setValidUntil(LocalDate.now().plusDays(30));
            quotation.setNotes(dto.getNotes());
            quotation.setTermsConditions(dto.getTermsConditions());
            quotation.setWarrantyAndService(dto.getWarrantyAndService());

            // Set the createdBy field using the parameter
            quotation.setCreatedBy(createdBy);
            quotation.setStatus(Quotation.QuotationStatus.DRAFT);

            // Set default values. The old single margin is a margin like the others: the administrator's.
            // Anyone else's quotation keeps the copied one's, or starts at the screen's usual 20.
            boolean callerSetsMargins = PricingView.setsMargins(userRole);
            quotation.setMarginPercentage(callerSetsMargins
                    ? (dto.getMarginPercentage() != null ? dto.getMarginPercentage() : BigDecimal.ZERO)
                    : source != null && source.getMarginPercentage() != null ? source.getMarginPercentage()
                    : BigDecimal.valueOf(20));
            quotation.setTaxPercentage(dto.getTaxPercentage() != null ? dto.getTaxPercentage() : BigDecimal.valueOf(18.0));
            quotation.setTransportationPrice(dto.getTransportationPrice() != null ? dto.getTransportationPrice() : BigDecimal.ZERO);
            quotation.setInstallationPrice(dto.getInstallationPrice() != null ? dto.getInstallationPrice() : BigDecimal.ZERO);
            
            // Use category-specific margins from DTO if provided (super admin can override), otherwise use global defaults
            quotation.setAccessoriesMarginPercentage(picked.getOrDefault("accessories", startingMargin(dto.getAccessoriesMarginPercentage(), source != null ? source.getAccessoriesMarginPercentage() : null, "accessories", callerSetsMargins)));
            quotation.setCabinetsMarginPercentage(picked.getOrDefault("cabinets", startingMargin(dto.getCabinetsMarginPercentage(), source != null ? source.getCabinetsMarginPercentage() : null, "cabinets", callerSetsMargins)));
            quotation.setDoorsMarginPercentage(picked.getOrDefault("doors", startingMargin(dto.getDoorsMarginPercentage(), source != null ? source.getDoorsMarginPercentage() : null, "doors", callerSetsMargins)));
            quotation.setLightingMarginPercentage(picked.getOrDefault("lighting", startingMargin(dto.getLightingMarginPercentage(), source != null ? source.getLightingMarginPercentage() : null, "lighting", callerSetsMargins)));
            
            // Use tax percentages from DTO if provided, otherwise use defaults
            quotation.setAccessoriesTaxPercentage(dto.getAccessoriesTaxPercentage() != null ? dto.getAccessoriesTaxPercentage() : BigDecimal.valueOf(18.0));
            quotation.setCabinetsTaxPercentage(dto.getCabinetsTaxPercentage() != null ? dto.getCabinetsTaxPercentage() : BigDecimal.valueOf(18.0));
            quotation.setDoorsTaxPercentage(dto.getDoorsTaxPercentage() != null ? dto.getDoorsTaxPercentage() : BigDecimal.valueOf(18.0));
            quotation.setLightingTaxPercentage(dto.getLightingTaxPercentage() != null ? dto.getLightingTaxPercentage() : BigDecimal.valueOf(18.0));

            // Miscellaneous (Other Expenses) margin & tax
            quotation.setMiscellaneousMarginPercentage(picked.getOrDefault("miscellaneous", callerSetsMargins
                    ? (dto.getMiscellaneousMarginPercentage() != null ? dto.getMiscellaneousMarginPercentage() : BigDecimal.ZERO)
                    : startingMargin(null, source != null ? source.getMiscellaneousMarginPercentage() : null, "miscellaneous", false)));
            quotation.setMiscellaneousTaxPercentage(dto.getMiscellaneousTaxPercentage() != null ? dto.getMiscellaneousTaxPercentage() : BigDecimal.valueOf(18.0));

            // Per-category MRP (list price) margin & tax — default to the matching offer value when not provided
            quotation.setAccessoriesMrpMarginPercentage(picked.containsKey("mrpAccessories") ? picked.get("mrpAccessories") : startingMrpMargin(dto.getAccessoriesMrpMarginPercentage(), source != null ? source.getAccessoriesMrpMarginPercentage() : null, quotation.getAccessoriesMarginPercentage(), "accessories", callerSetsMargins));
            quotation.setCabinetsMrpMarginPercentage(picked.containsKey("mrpCabinets") ? picked.get("mrpCabinets") : startingMrpMargin(dto.getCabinetsMrpMarginPercentage(), source != null ? source.getCabinetsMrpMarginPercentage() : null, quotation.getCabinetsMarginPercentage(), "cabinets", callerSetsMargins));
            quotation.setDoorsMrpMarginPercentage(picked.containsKey("mrpDoors") ? picked.get("mrpDoors") : startingMrpMargin(dto.getDoorsMrpMarginPercentage(), source != null ? source.getDoorsMrpMarginPercentage() : null, quotation.getDoorsMarginPercentage(), "doors", callerSetsMargins));
            quotation.setLightingMrpMarginPercentage(picked.containsKey("mrpLighting") ? picked.get("mrpLighting") : startingMrpMargin(dto.getLightingMrpMarginPercentage(), source != null ? source.getLightingMrpMarginPercentage() : null, quotation.getLightingMarginPercentage(), "lighting", callerSetsMargins));
            quotation.setAccessoriesMrpTaxPercentage(dto.getAccessoriesMrpTaxPercentage() != null ? dto.getAccessoriesMrpTaxPercentage() : quotation.getAccessoriesTaxPercentage());
            quotation.setCabinetsMrpTaxPercentage(dto.getCabinetsMrpTaxPercentage() != null ? dto.getCabinetsMrpTaxPercentage() : quotation.getCabinetsTaxPercentage());
            quotation.setDoorsMrpTaxPercentage(dto.getDoorsMrpTaxPercentage() != null ? dto.getDoorsMrpTaxPercentage() : quotation.getDoorsTaxPercentage());
            quotation.setLightingMrpTaxPercentage(dto.getLightingMrpTaxPercentage() != null ? dto.getLightingMrpTaxPercentage() : quotation.getLightingTaxPercentage());
            quotation.setMiscellaneousMrpMarginPercentage(picked.containsKey("mrpMiscellaneous") ? picked.get("mrpMiscellaneous") : startingMrpMargin(dto.getMiscellaneousMrpMarginPercentage(), source != null ? source.getMiscellaneousMrpMarginPercentage() : null, quotation.getMiscellaneousMarginPercentage(), "miscellaneous", callerSetsMargins));
            quotation.setMiscellaneousMrpTaxPercentage(dto.getMiscellaneousMrpTaxPercentage() != null ? dto.getMiscellaneousMrpTaxPercentage() : quotation.getMiscellaneousTaxPercentage());

            // Important Note & Payment Terms
            quotation.setImportantNote(dto.getImportantNote());
            quotation.setPaymentAcceptancePct(dto.getPaymentAcceptancePct() != null ? dto.getPaymentAcceptancePct() : BigDecimal.valueOf(60));
            quotation.setPaymentDeliveryPct(dto.getPaymentDeliveryPct() != null ? dto.getPaymentDeliveryPct() : BigDecimal.valueOf(30));
            quotation.setPaymentInstallationPct(dto.getPaymentInstallationPct() != null ? dto.getPaymentInstallationPct() : BigDecimal.valueOf(10));

            // Save quotation first to get ID
            Quotation savedQuotation = quotationRepository.save(quotation);

            // "Save as New" copies a quotation: the lights it already has keep their rates.
            StoredLightingRates storedLightingRates = source != null
                    ? StoredLightingRates.of(lightingRepository.findStoredRatesByQuotationId(source.getId()))
                    : StoredLightingRates.NONE;

            // Save kitchens first (if any)
            boolean hasKitchens = dto.getKitchens() != null && !dto.getKitchens().isEmpty();
            if (hasKitchens) {
                saveKitchens(savedQuotation, dto.getKitchens(), userRole, storedLightingRates);
            } else {
                // Legacy (no kitchens): products live at the quotation level. When kitchens
                // exist, every product is inside a kitchen — saving the top-level lists too
                // would store a second, kitchen-less copy of each item (row bloat on every save).
                saveLineItems(savedQuotation, dto, userRole, storedLightingRates);
            }

            // FIXED: Use PricingService instead of local method
            // This will calculate both category totals AND overall totals
            pricingService.calculateQuotationTotals(savedQuotation);
            quotationRepository.save(savedQuotation);

            return ApiResponse.success("Quotation created successfully", convertToDto(savedQuotation, userRole));

        } catch (Exception e) {
            e.printStackTrace();
            return ApiResponse.error("Failed to create quotation: " + e.getMessage());
        }
    }

    @Override
    public ApiResponse<QuotationDto> updateQuotation(Long id, QuotationDto quotationDto, String updatedBy, String userRole) {
        // Locked first: saves and previews of one quotation queue up (see findByIdForUpdate).
        Quotation existingQuotation = quotationRepository.findByIdForUpdate(id).orElse(null);
        if (existingQuotation == null) {
            return ApiResponse.error("Quotation not found");
        }

        // Check if quotation can be updated — terminal statuses are locked from edits.
        if (existingQuotation.getStatus() == Quotation.QuotationStatus.APPROVED ||
            existingQuotation.getStatus() == Quotation.QuotationStatus.COMPLETE ||
            existingQuotation.getStatus() == Quotation.QuotationStatus.CANCELLED) {
            return ApiResponse.error("Cannot update approved, completed or cancelled quotations");
        }

        // A field withheld from the caller must never be writable by that caller. convertToDto
        // strips marginPercentage (and the base totals) for anyone who is not a super admin, and
        // the builder sends the whole DTO straight back on save — so without this guard a staff
        // save silently writes the withheld value away. That is exactly how margin_percentage
        // reached 0.00 on the quotations whose accessory prices were wiped.
        boolean callerSetsMargins = PricingView.setsMargins(userRole);
        // Margin codes chosen by staff who choose codes: their percentages, checked before anything is written.
        Map<String, BigDecimal> picked;
        try {
            picked = PricingView.setsMarginCodes(userRole) ? marginCodes.resolve(chosenCodes(
                    quotationDto.getAccessoriesMarginCode(), quotationDto.getCabinetsMarginCode(), quotationDto.getDoorsMarginCode(),
                    quotationDto.getLightingMarginCode(), quotationDto.getMiscellaneousMarginCode(), quotationDto.getAccessoriesMrpMarginCode(),
                    quotationDto.getCabinetsMrpMarginCode(), quotationDto.getDoorsMrpMarginCode(), quotationDto.getLightingMrpMarginCode(),
                    quotationDto.getMiscellaneousMrpMarginCode()), marginsOf(existingQuotation)) : Map.of();
        } catch (IllegalArgumentException e) {
            return ApiResponse.error(e.getMessage());
        }

        // Update quotation fields
        existingQuotation.setProjectName(quotationDto.getProjectName());
        existingQuotation.setTransportationPrice(quotationDto.getTransportationPrice());
        existingQuotation.setInstallationPrice(quotationDto.getInstallationPrice());
        if (callerSetsMargins && quotationDto.getMarginPercentage() != null) {
            existingQuotation.setMarginPercentage(quotationDto.getMarginPercentage());
        }
        existingQuotation.setTaxPercentage(quotationDto.getTaxPercentage());
        existingQuotation.setValidUntil(LocalDate.now().plusDays(30));
        existingQuotation.setNotes(quotationDto.getNotes());
        existingQuotation.setTermsConditions(quotationDto.getTermsConditions());
        existingQuotation.setWarrantyAndService(quotationDto.getWarrantyAndService());

        // Update category-specific margin and tax percentages. Offer margins are the
        // administrator's (see startingMargin): a save by anyone else leaves them as they are.
        if (callerSetsMargins) {
            existingQuotation.setAccessoriesMarginPercentage(quotationDto.getAccessoriesMarginPercentage());
            existingQuotation.setCabinetsMarginPercentage(quotationDto.getCabinetsMarginPercentage());
            existingQuotation.setDoorsMarginPercentage(quotationDto.getDoorsMarginPercentage());
            existingQuotation.setLightingMarginPercentage(quotationDto.getLightingMarginPercentage());
            existingQuotation.setMiscellaneousMarginPercentage(quotationDto.getMiscellaneousMarginPercentage());
        } else if (!picked.isEmpty()) {
            // A code left as it was (or "custom") is not sent, and that margin stays as it is.
            if (picked.containsKey("accessories")) existingQuotation.setAccessoriesMarginPercentage(picked.get("accessories"));
            if (picked.containsKey("cabinets")) existingQuotation.setCabinetsMarginPercentage(picked.get("cabinets"));
            if (picked.containsKey("doors")) existingQuotation.setDoorsMarginPercentage(picked.get("doors"));
            if (picked.containsKey("lighting")) existingQuotation.setLightingMarginPercentage(picked.get("lighting"));
            if (picked.containsKey("miscellaneous")) existingQuotation.setMiscellaneousMarginPercentage(picked.get("miscellaneous"));
            if (picked.containsKey("mrpAccessories")) existingQuotation.setAccessoriesMrpMarginPercentage(picked.get("mrpAccessories"));
            if (picked.containsKey("mrpCabinets")) existingQuotation.setCabinetsMrpMarginPercentage(picked.get("mrpCabinets"));
            if (picked.containsKey("mrpDoors")) existingQuotation.setDoorsMrpMarginPercentage(picked.get("mrpDoors"));
            if (picked.containsKey("mrpLighting")) existingQuotation.setLightingMrpMarginPercentage(picked.get("mrpLighting"));
            if (picked.containsKey("mrpMiscellaneous")) existingQuotation.setMiscellaneousMrpMarginPercentage(picked.get("mrpMiscellaneous"));
        }
        existingQuotation.setAccessoriesTaxPercentage(quotationDto.getAccessoriesTaxPercentage());
        existingQuotation.setCabinetsTaxPercentage(quotationDto.getCabinetsTaxPercentage());
        existingQuotation.setDoorsTaxPercentage(quotationDto.getDoorsTaxPercentage());
        existingQuotation.setLightingTaxPercentage(quotationDto.getLightingTaxPercentage());
        existingQuotation.setMiscellaneousTaxPercentage(quotationDto.getMiscellaneousTaxPercentage());

        // Per-category MRP (list price) margin & tax — fall back to the matching offer value when not supplied.
        // The MRP margins are margins like the others: left alone unless the caller may set them.
        if (callerSetsMargins) existingQuotation.setAccessoriesMrpMarginPercentage(quotationDto.getAccessoriesMrpMarginPercentage() != null ? quotationDto.getAccessoriesMrpMarginPercentage() : existingQuotation.getAccessoriesMarginPercentage());
        if (callerSetsMargins) existingQuotation.setCabinetsMrpMarginPercentage(quotationDto.getCabinetsMrpMarginPercentage() != null ? quotationDto.getCabinetsMrpMarginPercentage() : existingQuotation.getCabinetsMarginPercentage());
        if (callerSetsMargins) existingQuotation.setDoorsMrpMarginPercentage(quotationDto.getDoorsMrpMarginPercentage() != null ? quotationDto.getDoorsMrpMarginPercentage() : existingQuotation.getDoorsMarginPercentage());
        if (callerSetsMargins) existingQuotation.setLightingMrpMarginPercentage(quotationDto.getLightingMrpMarginPercentage() != null ? quotationDto.getLightingMrpMarginPercentage() : existingQuotation.getLightingMarginPercentage());
        existingQuotation.setAccessoriesMrpTaxPercentage(quotationDto.getAccessoriesMrpTaxPercentage() != null ? quotationDto.getAccessoriesMrpTaxPercentage() : existingQuotation.getAccessoriesTaxPercentage());
        existingQuotation.setCabinetsMrpTaxPercentage(quotationDto.getCabinetsMrpTaxPercentage() != null ? quotationDto.getCabinetsMrpTaxPercentage() : existingQuotation.getCabinetsTaxPercentage());
        existingQuotation.setDoorsMrpTaxPercentage(quotationDto.getDoorsMrpTaxPercentage() != null ? quotationDto.getDoorsMrpTaxPercentage() : existingQuotation.getDoorsTaxPercentage());
        existingQuotation.setLightingMrpTaxPercentage(quotationDto.getLightingMrpTaxPercentage() != null ? quotationDto.getLightingMrpTaxPercentage() : existingQuotation.getLightingTaxPercentage());
        if (callerSetsMargins) existingQuotation.setMiscellaneousMrpMarginPercentage(quotationDto.getMiscellaneousMrpMarginPercentage() != null ? quotationDto.getMiscellaneousMrpMarginPercentage() : existingQuotation.getMiscellaneousMarginPercentage());
        existingQuotation.setMiscellaneousMrpTaxPercentage(quotationDto.getMiscellaneousMrpTaxPercentage() != null ? quotationDto.getMiscellaneousMrpTaxPercentage() : existingQuotation.getMiscellaneousTaxPercentage());

        // Important Note & Payment Terms
        existingQuotation.setImportantNote(quotationDto.getImportantNote());
        existingQuotation.setPaymentAcceptancePct(quotationDto.getPaymentAcceptancePct());
        existingQuotation.setPaymentDeliveryPct(quotationDto.getPaymentDeliveryPct());
        existingQuotation.setPaymentInstallationPct(quotationDto.getPaymentInstallationPct());

        // What the lights cost now, read before the lines are deleted: a staff save has to put
        // those rates back, because the screen was never sent them (see StoredLightingRates).
        StoredLightingRates storedLightingRates =
                StoredLightingRates.of(lightingRepository.findStoredRatesByQuotationId(id));

        // Delete existing kitchens and line items
        kitchenRepository.deleteByQuotationId(id);
        deleteExistingLineItems(id);

        // Save kitchens (if any)
        if (quotationDto.getKitchens() != null && !quotationDto.getKitchens().isEmpty()) {
            List<QuotationKitchenCreateDto> kitchenCreateDtos = quotationDto.getKitchens().stream().map(k -> {
                QuotationKitchenCreateDto kdto = new QuotationKitchenCreateDto();
                kdto.setKitchenName(k.getKitchenName());
                kdto.setKitchenOrder(k.getKitchenOrder());
                kdto.setTransportationPrice(k.getTransportationPrice());
                kdto.setInstallationPrice(k.getInstallationPrice());
                // Convert scope details and plan images
                if (k.getScopeDetails() != null) {
                    kdto.setScopeDetails(k.getScopeDetails().stream().map(sd -> {
                        QuotationKitchenScopeDetailCreateDto sdto = new QuotationKitchenScopeDetailCreateDto();
                        sdto.setFieldName(sd.getFieldName());
                        sdto.setFieldValue(sd.getFieldValue());
                        sdto.setFieldOrder(sd.getFieldOrder());
                        return sdto;
                    }).toList());
                }
                if (k.getPlanImages() != null) {
                    kdto.setPlanImages(k.getPlanImages().stream().map(pi -> {
                        QuotationKitchenPlanImageCreateDto pidto = new QuotationKitchenPlanImageCreateDto();
                        pidto.setCustomerPlanImageId(pi.getCustomerPlanImageId());
                        pidto.setDesignPhaseFileId(pi.getDesignPhaseFileId());
                        pidto.setImageName(pi.getImageName());
                        pidto.setImageUrl(pi.getImageUrl());
                        pidto.setImageOrder(pi.getImageOrder());
                        return pidto;
                    }).toList());
                }
                // Convert elevations
                if (k.getElevations() != null) {
                    kdto.setElevations(k.getElevations().stream().map(el -> {
                        QuotationElevationCreateDto eldto = new QuotationElevationCreateDto();
                        eldto.setName(el.getName());
                        eldto.setDisplayOrder(el.getDisplayOrder());
                        return eldto;
                    }).toList());
                }
                // Copy kitchen products
                kdto.setAccessories(k.getAccessories());
                kdto.setCabinets(k.getCabinets());
                kdto.setDoors(k.getDoors());
                kdto.setLighting(k.getLighting());
                kdto.setOtherExpenses(k.getOtherExpenses());
                return kdto;
            }).toList();
            saveKitchens(existingQuotation, kitchenCreateDtos, userRole, storedLightingRates);
        }

        // Legacy (no kitchens) only: products live at the quotation level. When kitchens exist,
        // all products are saved inside the kitchens above — saving the top-level lists too
        // stored a second, kitchen-less copy of every item on each save (row bloat: thousands
        // of junk rows per quotation, making every load/save slower).
        boolean hasKitchensUpdate = quotationDto.getKitchens() != null && !quotationDto.getKitchens().isEmpty();
        if (!hasKitchensUpdate) {
            QuotationCreateDto createDto = new QuotationCreateDto();
            createDto.setAccessories(quotationDto.getAccessories());
            createDto.setCabinets(quotationDto.getCabinets());
            createDto.setDoors(quotationDto.getDoors());
            createDto.setLighting(quotationDto.getLighting());
            createDto.setOtherExpenses(quotationDto.getOtherExpenses());

            saveLineItems(existingQuotation, createDto, userRole, storedLightingRates);
        }

        // FIXED: Use PricingService instead of local method
        // This will calculate both category totals AND overall totals
        pricingService.calculateQuotationTotals(existingQuotation);
        Quotation updatedQuotation = quotationRepository.save(existingQuotation);

        return ApiResponse.success("Quotation updated successfully", convertToDto(updatedQuotation, userRole));
    }
    private void calculateQuotationTotals(Quotation quotation) {
        BigDecimal subtotal = BigDecimal.ZERO;

        // Calculate line items total
        List<QuotationAccessory> accessories = accessoryRepository.findByQuotationId(quotation.getId());
        subtotal = subtotal.add(accessories.stream()
                .map(QuotationAccessory::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        List<QuotationCabinet> cabinets = cabinetRepository.findByQuotationId(quotation.getId());
        subtotal = subtotal.add(cabinets.stream()
                .map(QuotationCabinet::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        List<QuotationDoor> doors = doorRepository.findByQuotationId(quotation.getId());
        subtotal = subtotal.add(doors.stream()
                .map(QuotationDoor::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        List<QuotationLighting> lighting = lightingRepository.findByQuotationId(quotation.getId());
        subtotal = subtotal.add(lighting.stream()
                .map(QuotationLighting::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        // Add transportation and installation
        subtotal = subtotal.add(quotation.getTransportationPrice())
                .add(quotation.getInstallationPrice());

        // Calculate margin and tax on base amount (before margin)
        BigDecimal baseAmount = subtotal.subtract(quotation.getTransportationPrice())
                .subtract(quotation.getInstallationPrice());

        BigDecimal marginAmount = pricingService.calculateMarginAmount(baseAmount, quotation.getMarginPercentage());
        BigDecimal taxAmount = pricingService.calculateTaxAmount(subtotal.add(marginAmount), quotation.getTaxPercentage());

        // Set calculated values
        quotation.setSubtotal(subtotal);
        quotation.setMarginAmount(marginAmount);
        quotation.setTaxAmount(taxAmount);
        quotation.setTotalAmount(subtotal.add(marginAmount).add(taxAmount));
    }

    @Override
    public ApiResponse<String> deleteQuotation(Long id) {
        Quotation quotation = quotationRepository.findById(id).orElse(null);
        if (quotation == null) {
            return ApiResponse.error("Quotation not found");
        }

        if (quotation.getStatus() == Quotation.QuotationStatus.APPROVED) {
            return ApiResponse.error("Cannot delete approved quotation");
        }

        QuotationFolder folder = quotation.getFolder();
        removeQuotation(quotation);
        quotationRepository.flush();
        // Remove the folder when its last version is deleted
        if (folder != null && quotationRepository.countByFolderId(folder.getId()) == 0) {
            folderRepository.delete(folder);
        }
        return ApiResponse.success("Quotation deleted successfully");
    }

    @Override
    public ApiResponse<String> updateQuotationStatus(Long id, Quotation.QuotationStatus newStatus, String updatedBy, Long updatedByUserId) {
        Quotation quotation = quotationRepository.findById(id).orElse(null);
        if (quotation == null) {
            return ApiResponse.error("Quotation not found");
        }

        Long customerId = quotation.getCustomer() == null ? null : quotation.getCustomer().getId();
        // A Confirmed customer is confirmed on their approved quotation: it is not set to anything else
        // while it is their only approval (approve another one, or move the customer out of Confirmed).
        if (quotation.getStatus() == Quotation.QuotationStatus.APPROVED && newStatus != Quotation.QuotationStatus.APPROVED
                && quotation.getCustomer() != null
                && quotation.getCustomer().getStatus() == com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer.CustomerStatus.CONFIRMED
                && !approvals.otherApproved(customerId, id)) {
            return ApiResponse.error("This customer is Confirmed on this quotation. Approve another quotation of theirs, "
                    + "or move the customer out of Confirmed first");
        }
        boolean completedNow = newStatus == Quotation.QuotationStatus.COMPLETE
                && quotation.getStatus() != Quotation.QuotationStatus.COMPLETE;
        boolean fromDraft = quotation.getStatus() == null || quotation.getStatus() == Quotation.QuotationStatus.DRAFT;
        // Completed back to Draft is a reopening, as when a request to edit it is approved.
        boolean reopenedNow = newStatus == Quotation.QuotationStatus.DRAFT
                && quotation.getStatus() == Quotation.QuotationStatus.COMPLETE;
        quotation.setStatus(newStatus);
        if (newStatus == Quotation.QuotationStatus.APPROVED) {
            quotation.setApprovedBy(updatedBy);
            quotation.setApprovedAt(LocalDate.now());
        }

        quotationRepository.save(quotation);
        // A request to reopen it that was still waiting is answered by this.
        editRequests.statusSetByHand(id, newStatus, updatedBy);
        // Completed moves the customer on to Follow Up (see QuotationCompletedEffects). Completed or
        // Approved closes the work reopened for it, Cancelled takes that work off the board; back to
        // Draft reopens it (see QuotationReopenedEffects).
        String moved = completedNow ? completedEffects.completed(quotation, updatedBy) : null;
        if (newStatus == Quotation.QuotationStatus.COMPLETE || newStatus == Quotation.QuotationStatus.APPROVED) {
            reopenedEffects.completedAgain(quotation, updatedByUserId, updatedBy, fromDraft);
        } else if (newStatus == Quotation.QuotationStatus.CANCELLED) {
            reopenedEffects.dropped(quotation);
        }
        String movedBack = reopenedNow ? reopenedEffects.reopened(quotation, updatedByUserId, updatedBy, null) : null;
        // One approval at a time: approving this one takes back an earlier approval of the customer.
        int takenBack = newStatus == Quotation.QuotationStatus.APPROVED ? approvals.takeBackExcept(customerId, id) : 0;
        return ApiResponse.success("Quotation status updated successfully" + QuotationCompletedEffects.moved(moved)
                + QuotationReopenedEffects.movedBack(movedBack) + (reopenedNow ? reopenedEffects.designFirst(quotation) : "")
                + (takenBack == 0 ? "" : takenBack == 1 ? "; the earlier approved quotation is Completed again"
                        : "; " + takenBack + " earlier approved quotations are Completed again"));
    }

    @Override
    public ApiResponse<QuotationDto> duplicateQuotation(Long id, String createdBy, String userRole) {
        Quotation originalQuotation = quotationRepository.findById(id).orElse(null);
        if (originalQuotation == null) {
            return ApiResponse.error("Quotation not found");
        }

        // Create new quotation
        Quotation newQuotation = new Quotation();
        newQuotation.setCustomer(originalQuotation.getCustomer());
        newQuotation.setProjectName(originalQuotation.getProjectName() + " (Copy)");
        newQuotation.setTransportationPrice(originalQuotation.getTransportationPrice());
        newQuotation.setInstallationPrice(originalQuotation.getInstallationPrice());
        newQuotation.setMarginPercentage(originalQuotation.getMarginPercentage());
        newQuotation.setTaxPercentage(originalQuotation.getTaxPercentage());
        newQuotation.setNotes(originalQuotation.getNotes());
        newQuotation.setTermsConditions(originalQuotation.getTermsConditions());
        newQuotation.setWarrantyAndService(originalQuotation.getWarrantyAndService());
        newQuotation.setCreatedBy(createdBy);
        newQuotation.setStatus(Quotation.QuotationStatus.DRAFT);

        // A duplicate is the next version in the original's folder
        QuotationFolder folder = originalQuotation.getFolder();
        if (folder != null) {
            newQuotation.setFolder(folder);
            newQuotation.setVersionNumber(quotationRepository.findMaxVersionNumberInFolder(folder.getId()) + 1);
        }

        Quotation savedQuotation = quotationRepository.save(newQuotation);

        // Duplicate line items
        duplicateLineItems(originalQuotation.getId(), savedQuotation);

        // Calculate totals
        calculateQuotationTotals(savedQuotation);
        quotationRepository.save(savedQuotation);

        return ApiResponse.success("Quotation duplicated successfully", convertToDto(savedQuotation, userRole));
    }

    @Override
    public ApiResponse<Map<String, Object>> getQuotationStatistics() {
        Map<String, Object> stats = new HashMap<>();

        for (Quotation.QuotationStatus status : Quotation.QuotationStatus.values()) {
            Long count = quotationRepository.countByStatus(status);
            stats.put(status.name().toLowerCase(), count);
        }

        stats.put("total", quotationRepository.count());
        BigDecimal totalApproved = quotationRepository.getTotalApprovedAmount();
        stats.put("totalApprovedAmount", totalApproved != null ? totalApproved : BigDecimal.ZERO);

        return ApiResponse.success(stats);
    }

    // FIXED: Item details population methods
    private void populateAccessoryItemDetails(QuotationAccessory quotationAccessory, Long accessoryId) {
        if (accessoryId != null) {
            Accessory accessory = productAccessoryRepository.findById(accessoryId).orElse(null);
            if (accessory != null) {
                quotationAccessory.setAccessory(accessory);
            }
        }
    }

    private void populateCabinetItemDetails(QuotationCabinet quotationCabinet, Long cabinetTypeId) {
        if (cabinetTypeId != null) {
            CabinetType cabinetType = cabinetTypeRepository.findById(cabinetTypeId).orElse(null);
            if (cabinetType != null) {
                quotationCabinet.setCabinetType(cabinetType);
            }
        }
    }

    private void populateDoorItemDetails(QuotationDoor quotationDoor, Long doorTypeId) {
        if (doorTypeId != null) {
            DoorType doorType = doorTypeRepository.findById(doorTypeId).orElse(null);
            if (doorType != null) {
                quotationDoor.setDoorType(doorType);
            }
        }
    }

    private void populateLightingItemDetails(QuotationLighting quotationLighting, String itemType, Long itemId) {
        if ("LIGHT_PROFILE".equals(itemType) && itemId != null) {
            LightProfile lightProfile = lightProfileRepository.findById(itemId).orElse(null);
            if (lightProfile != null) {
                quotationLighting.setItemName("Light Profile - Type " + lightProfile.getProfileType());
                quotationLighting.setProfileType(lightProfile.getProfileType().toString());

                // Set appropriate unit if not already set
                if (quotationLighting.getUnit() == null) {
                    quotationLighting.setUnit("Meter");
                }
            }
        } else if ("DRIVER".equals(itemType) && itemId != null) {
            Driver driver = driverRepository.findById(itemId).orElse(null);
            if (driver != null) {
                quotationLighting.setItemName("Driver - " + driver.getWattage() + "W");
                quotationLighting.setWattage(driver.getWattage());

                // Set appropriate unit if not already set
                if (quotationLighting.getUnit() == null) {
                    quotationLighting.setUnit("Pieces");
                }
            }
        } else if ("CONNECTOR".equals(itemType) && itemId != null) {
            Connector connector = connectorRepository.findById(itemId).orElse(null);
            if (connector != null) {
                quotationLighting.setItemName("Connector - " + connector.getType().toString().replace("_", " "));
                quotationLighting.setConnectorType(connector.getType().toString());

                // Set appropriate unit if not already set
                if (quotationLighting.getUnit() == null) {
                    quotationLighting.setUnit("Pieces");
                }
            }
        } else if ("SENSOR".equals(itemType) && itemId != null) {
            Sensor sensor = sensorRepository.findById(itemId).orElse(null);
            if (sensor != null) {
                quotationLighting.setItemName("Sensor - " + sensor.getType().toString().replace("_", " "));
                quotationLighting.setSensorType(sensor.getType().toString());

                // Set appropriate unit if not already set
                if (quotationLighting.getUnit() == null) {
                    quotationLighting.setUnit("Pieces");
                }
            }
        }
    }

    private void saveLineItems(Quotation quotation, QuotationCreateDto dto, String userRole,
                               StoredLightingRates storedLightingRates) {
        // Save accessories with proper item details
        if (dto.getAccessories() != null) {
            for (QuotationAccessoryDto accessoryDto : dto.getAccessories()) {
                QuotationAccessory accessory = new QuotationAccessory();
                accessory.setQuotation(quotation);
                accessory.setQuantity(accessoryDto.getQuantity());
                accessory.setUnitPrice(resolveAccessoryUnitPrice(accessoryDto, userRole));
                accessory.setDescription(accessoryDto.getDescription());
                accessory.setCustomItem(accessoryDto.getCustomItem());
                accessory.setCustomItemName(accessoryDto.getCustomItemName());

                // Set kitchen association if provided
                if (accessoryDto.getKitchenId() != null) {
                    kitchenRepository.findById(accessoryDto.getKitchenId()).ifPresent(accessory::setKitchen);
                }

                // Set elevation fields
                accessory.setElevationId(accessoryDto.getElevationId());
                accessory.setElevationName(accessoryDto.getElevationName());

                // IMPORTANT: Populate item details for proper name display
                if (accessoryDto.getAccessoryId() != null) {
                    populateAccessoryItemDetails(accessory, accessoryDto.getAccessoryId());
                }

                pricingService.calculateAccessoryLineTotal(accessory, quotation.getAccessoriesMarginPercentage(), quotation.getAccessoriesTaxPercentage());
                accessoryRepository.save(accessory);
            }
        }

        // Save cabinets with proper item details
        if (dto.getCabinets() != null) {
            for (QuotationCabinetDto cabinetDto : dto.getCabinets()) {
                QuotationCabinet cabinet = new QuotationCabinet();
                cabinet.setQuotation(quotation);
                cabinet.setQuantity(cabinetDto.getQuantity());
                cabinet.setWidthMm(cabinetDto.getWidthMm());
                cabinet.setHeightMm(cabinetDto.getHeightMm());
                cabinet.setDepthMm(cabinetDto.getDepthMm());
                cabinet.setUnitPrice(cabinetDto.getUnitPrice());
                cabinet.setCustomDimensions(cabinetDto.getCustomDimensions() != null && cabinetDto.getCustomDimensions()
                        ? "true" : "false");

                // Set material, lighting, and accessories fields
                cabinet.setMaterialId(cabinetDto.getMaterialId());
                cabinet.setMaterialRate(cabinetDto.getMaterialRate());
                cabinet.setMaterialCalculationType(cabinetDto.getMaterialCalculationType());
                cabinet.setLightingCost(cabinetDto.getLightingCost());
                cabinet.setAccessoriesCost(cabinetDto.getAccessoriesCost());
                // Only the choice is taken from the client; the cost is derived in
                // PricingServiceImpl from the cabinet type's rate.
                cabinet.setPowderCoating(Boolean.TRUE.equals(cabinetDto.getPowderCoating()));

                // Set inner panel fields
                cabinet.setInnerPanelTypeId(cabinetDto.getInnerPanelTypeId());
                cabinet.setInnerPanelRate(cabinetDto.getInnerPanelRate());
                cabinet.setInnerPanelMultiplier(cabinetDto.getInnerPanelMultiplier());
                cabinet.setInnerPanelQuantity(cabinetDto.getInnerPanelQuantity());

                // Set elevation fields
                cabinet.setElevationId(cabinetDto.getElevationId());
                cabinet.setElevationName(cabinetDto.getElevationName());

                // Set kitchen association if provided
                if (cabinetDto.getKitchenId() != null) {
                    kitchenRepository.findById(cabinetDto.getKitchenId()).ifPresent(cabinet::setKitchen);
                }

                // IMPORTANT: Populate cabinet type details for proper name display
                if (cabinetDto.getCabinetTypeId() != null) {
                    populateCabinetItemDetails(cabinet, cabinetDto.getCabinetTypeId());
                }

                // Set linked door type if provided
                if (cabinetDto.getLinkedDoorTypeId() != null) {
                    doorTypeRepository.findById(cabinetDto.getLinkedDoorTypeId())
                            .ifPresent(cabinet::setLinkedDoorType);
                }

                pricingService.calculateCabinetLineTotal(cabinet, quotation.getCabinetsMarginPercentage(), quotation.getCabinetsTaxPercentage());
                cabinetRepository.save(cabinet);
            }
        }

        // Save doors with proper item details
        if (dto.getDoors() != null) {
            for (QuotationDoorDto doorDto : dto.getDoors()) {
                QuotationDoor door = new QuotationDoor();
                door.setQuotation(quotation);
                door.setQuantity(doorDto.getQuantity());
                door.setWidthMm(doorDto.getWidthMm());
                door.setHeightMm(doorDto.getHeightMm());
                door.setUnitPrice(doorDto.getUnitPrice());
                door.setDoorFinish(doorDto.getDoorFinish());
                door.setDoorStyle(doorDto.getDoorStyle());
                door.setDescription(doorDto.getDescription());
                door.setCustomDimensions(doorDto.getCustomDimensions() != null ? doorDto.getCustomDimensions().toString() : null);

                // Set elevation fields
                door.setElevationId(doorDto.getElevationId());
                door.setElevationName(doorDto.getElevationName());

                // Set kitchen association if provided
                if (doorDto.getKitchenId() != null) {
                    kitchenRepository.findById(doorDto.getKitchenId()).ifPresent(door::setKitchen);
                }

                // IMPORTANT: Populate door type details
                if (doorDto.getDoorTypeId() != null) {
                    populateDoorItemDetails(door, doorDto.getDoorTypeId());
                }

                pricingService.calculateDoorLineTotal(door, quotation.getDoorsMarginPercentage(), quotation.getDoorsTaxPercentage());
                doorRepository.save(door);
            }
        }

        // FIXED: Save lighting with proper item details AND unit field
        if (dto.getLighting() != null) {
            for (QuotationLightingDto lightingDto : dto.getLighting()) {
                QuotationLighting lighting = new QuotationLighting();
                lighting.setQuotation(quotation);
                lighting.setItemType(QuotationLighting.LightingItemType.valueOf(lightingDto.getItemType()));
                lighting.setItemId(lightingDto.getItemId());
                lighting.setQuantity(lightingDto.getQuantity());
                lighting.setUnitPrice(resolveLightingUnitPrice(lightingDto, userRole, storedLightingRates, null));

                // CRITICAL FIX: Set the unit field based on item type
                lighting.setUnit(determineUnit(lightingDto.getItemType()));

                // Set kitchen association if provided
                if (lightingDto.getKitchenId() != null) {
                    kitchenRepository.findById(lightingDto.getKitchenId()).ifPresent(lighting::setKitchen);
                }

                // IMPORTANT: Populate lighting item details for proper name display
                populateLightingItemDetails(lighting, lightingDto.getItemType(), lightingDto.getItemId());
                applyLightingItemNameFallback(lighting, lightingDto);

                pricingService.calculateLightingLineTotal(lighting, quotation.getLightingMarginPercentage(), quotation.getLightingTaxPercentage());
                lightingRepository.save(lighting);
            }
        }

        // Save other expenses
        if (dto.getOtherExpenses() != null) {
            for (QuotationOtherExpenseDto expenseDto : dto.getOtherExpenses()) {
                QuotationOtherExpense expense = new QuotationOtherExpense();
                expense.setQuotation(quotation);
                expense.setName(expenseDto.getName());
                expense.setAmount(expenseDto.getAmount() != null ? expenseDto.getAmount() : BigDecimal.ZERO);
                expense.setIsDefault(expenseDto.getIsDefault() != null ? expenseDto.getIsDefault() : false);
                otherExpenseRepository.save(expense);
            }
        }
    }

    // ==================== Quotation folders (version grouping) ====================

    /**
     * Orders a folder's versions; the maximum is the folder's latest version: the highest version
     * number (none counts as 0), the quotation saved last (higher id) on a tie. The folder list's
     * "Latest Amount" and the quotation lists' "Latest" tag both use it, so they name the same row.
     */
    private static final java.util.Comparator<Quotation> VERSION_ORDER = java.util.Comparator
            .comparing((Quotation q) -> q.getVersionNumber() != null ? q.getVersionNumber() : 0)
            .thenComparing(Quotation::getId);

    /**
     * Ids of the quotations tagged "Latest": the latest version of each folder that holds two or
     * more versions. Pass every version of the folders concerned; quotations without a folder are
     * never tagged.
     */
    private static java.util.Set<Long> latestOfSeveralVersions(List<Quotation> quotations) {
        Map<Long, List<Quotation>> byFolder = new HashMap<>();
        for (Quotation q : quotations) {
            if (q.getFolder() != null) {
                byFolder.computeIfAbsent(q.getFolder().getId(), k -> new java.util.ArrayList<>()).add(q);
            }
        }
        java.util.Set<Long> ids = new java.util.HashSet<>();
        for (List<Quotation> versions : byFolder.values()) {
            if (versions.size() >= 2) {
                versions.stream().max(VERSION_ORDER).ifPresent(latest -> ids.add(latest.getId()));
            }
        }
        return ids;
    }

    private String buildFolderName(String customerName, String projectName) {
        String base = customerName != null ? customerName : "Quotation";
        if (projectName != null && !projectName.isBlank()) {
            return base + " - " + projectName;
        }
        return base;
    }

    @Override
    public ApiResponse<Page<QuotationFolderSummaryDto>> getQuotationFolders(String customerName, Quotation.QuotationStatus status, Pageable pageable) {
        Page<QuotationFolder> folders = folderRepository.findByFilters(
                customerName != null && !customerName.isBlank() ? customerName : null, status, pageable);

        List<Long> folderIds = folders.getContent().stream().map(QuotationFolder::getId).toList();
        Map<Long, List<Quotation>> byFolder = new HashMap<>();
        if (!folderIds.isEmpty()) {
            for (Quotation q : quotationRepository.findByFolderIdIn(folderIds)) {
                byFolder.computeIfAbsent(q.getFolder().getId(), k -> new java.util.ArrayList<>()).add(q);
            }
        }

        Page<QuotationFolderSummaryDto> dtoPage = folders.map(f -> {
            QuotationFolderSummaryDto dto = new QuotationFolderSummaryDto();
            dto.setId(f.getId());
            dto.setName(f.getName());
            dto.setCustomerId(f.getCustomer().getId());
            dto.setCustomerName(f.getCustomer().getName());
            dto.setCustomerProjectTypes(ProjectTypes.list(f.getCustomer().getProjectTypes()));
            List<Quotation> versions = byFolder.getOrDefault(f.getId(), List.of());
            dto.setVersionCount(versions.size());
            versions.stream()
                    .max(VERSION_ORDER)
                    .ifPresent(latest -> {
                        dto.setLatestQuotationId(latest.getId());
                        dto.setLatestQuotationNumber(latest.getQuotationNumber());
                        dto.setLatestVersionNumber(latest.getVersionNumber());
                        dto.setLatestTotalAmount(latest.getTotalAmount());
                        dto.setLatestStatus(latest.getStatus());
                        dto.setLatestCreatedAt(latest.getCreatedAt());
                    });
            return dto;
        });
        return ApiResponse.success(dtoPage);
    }

    @Override
    public ApiResponse<List<QuotationSummaryDto>> getFolderVersions(Long folderId) {
        if (!folderRepository.existsById(folderId)) {
            return ApiResponse.error("Folder not found");
        }
        List<Quotation> folderVersions = quotationRepository.findByFolderIdOrderByVersionNumberDesc(folderId);
        java.util.Set<Long> latest = latestOfSeveralVersions(folderVersions);
        List<QuotationSummaryDto> versions = folderVersions.stream().map(this::convertToSummaryDto).toList();
        versions.forEach(dto -> dto.setLatestInFolder(latest.contains(dto.getId())));
        return ApiResponse.success(versions);
    }

    @Override
    public ApiResponse<String> renameFolder(Long folderId, String name) {
        QuotationFolder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) {
            return ApiResponse.error("Folder not found");
        }
        if (name == null || name.isBlank()) {
            return ApiResponse.error("Folder name cannot be empty");
        }
        folder.setName(name.trim());
        folderRepository.save(folder);
        return ApiResponse.success("Folder renamed successfully");
    }

    @Override
    public ApiResponse<String> deleteFolder(Long folderId) {
        QuotationFolder folder = folderRepository.findById(folderId).orElse(null);
        if (folder == null) {
            return ApiResponse.error("Folder not found");
        }
        List<Quotation> versions = quotationRepository.findByFolderIdOrderByVersionNumberDesc(folderId);
        boolean hasApproved = versions.stream().anyMatch(q -> q.getStatus() == Quotation.QuotationStatus.APPROVED);
        if (hasApproved) {
            return ApiResponse.error("Cannot delete folder: it contains an approved quotation");
        }
        for (Quotation q : versions) {
            removeQuotation(q);
        }
        quotationRepository.flush();
        folderRepository.delete(folder);
        return ApiResponse.success("Folder and all its versions deleted successfully");
    }

    // item_name is NOT NULL. populateLightingItemDetails only sets it when the master item
    // (light profile / driver / connector / sensor) still exists, so a lighting line whose
    // master was deleted — or a CUSTOM item — would otherwise fail the whole save with a
    // DataIntegrityViolation. Keep the name the client sent instead.
    private void applyLightingItemNameFallback(QuotationLighting lighting, QuotationLightingDto lightingDto) {
        if (lighting.getItemName() == null || lighting.getItemName().isBlank()) {
            String fallback = lightingDto.getItemName();
            if (fallback == null || fallback.isBlank()) fallback = lightingDto.getDescription();
            if (fallback == null || fallback.isBlank()) fallback = "Lighting Item";
            lighting.setItemName(fallback);
        }
    }

    // NEW: Helper method to determine unit based on lighting item type
    private String determineUnit(String itemType) {
        switch (itemType) {
            case "LIGHT_PROFILE":
                return "Meter"; // Light profiles are typically sold per meter
            case "DRIVER":
                return "Pieces"; // Drivers are sold as individual pieces
            case "CONNECTOR":
                return "Pieces"; // Connectors are sold as individual pieces
            case "SENSOR":
                return "Pieces"; // Sensors are sold as individual pieces
            default:
                return "Pieces"; // Default fallback
        }
    }

    private void saveKitchens(Quotation quotation, List<QuotationKitchenCreateDto> kitchenDtos, String userRole,
                              StoredLightingRates storedLightingRates) {
        for (QuotationKitchenCreateDto kitchenDto : kitchenDtos) {
            QuotationKitchen kitchen = new QuotationKitchen();
            kitchen.setQuotation(quotation);
            kitchen.setKitchenName(kitchenDto.getKitchenName());
            kitchen.setKitchenOrder(kitchenDto.getKitchenOrder() != null ? kitchenDto.getKitchenOrder() : 0);
            kitchen.setTransportationPrice(kitchenDto.getTransportationPrice() != null ? kitchenDto.getTransportationPrice() : BigDecimal.ZERO);
            kitchen.setInstallationPrice(kitchenDto.getInstallationPrice() != null ? kitchenDto.getInstallationPrice() : BigDecimal.ZERO);
            
            QuotationKitchen savedKitchen = kitchenRepository.save(kitchen);
            
            // Save scope details
            if (kitchenDto.getScopeDetails() != null) {
                for (QuotationKitchenScopeDetailCreateDto scopeDto : kitchenDto.getScopeDetails()) {
                    QuotationKitchenScopeDetail scopeDetail = new QuotationKitchenScopeDetail();
                    scopeDetail.setKitchen(savedKitchen);
                    scopeDetail.setFieldName(scopeDto.getFieldName());
                    scopeDetail.setFieldValue(scopeDto.getFieldValue());
                    scopeDetail.setFieldOrder(scopeDto.getFieldOrder() != null ? scopeDto.getFieldOrder() : 0);
                    kitchenScopeDetailRepository.save(scopeDetail);
                }
            }
            
            // Save plan images
            if (kitchenDto.getPlanImages() != null) {
                for (QuotationKitchenPlanImageCreateDto planImageDto : kitchenDto.getPlanImages()) {
                    QuotationKitchenPlanImage planImage = new QuotationKitchenPlanImage();
                    planImage.setKitchen(savedKitchen);
                    planImage.setImageName(planImageDto.getImageName());
                    planImage.setImageUrl(planImageDto.getImageUrl());
                    planImage.setImageOrder(planImageDto.getImageOrder() != null ? planImageDto.getImageOrder() : 0);

                    // Set reference to customer plan image or design phase file
                    if (planImageDto.getCustomerPlanImageId() != null) {
                        customerPlanImageRepository.findById(planImageDto.getCustomerPlanImageId()).ifPresent(planImage::setCustomerPlanImage);
                    }
                    if (planImageDto.getDesignPhaseFileId() != null) {
                        designPhaseFileRepository.findById(planImageDto.getDesignPhaseFileId()).ifPresent(planImage::setDesignPhaseFile);
                    }

                    kitchenPlanImageRepository.save(planImage);
                }
            }

            // Save elevations
            if (kitchenDto.getElevations() != null) {
                for (QuotationElevationCreateDto elevationDto : kitchenDto.getElevations()) {
                    QuotationElevation elevation = new QuotationElevation();
                    elevation.setKitchen(savedKitchen);
                    elevation.setName(elevationDto.getName());
                    elevation.setDisplayOrder(elevationDto.getDisplayOrder() != null ? elevationDto.getDisplayOrder() : 0);
                    elevationRepository.save(elevation);
                }
            }

            // Save products for this kitchen
            saveKitchenProducts(savedKitchen, quotation, kitchenDto, userRole, storedLightingRates);
        }
    }
    
    private void saveKitchenProducts(QuotationKitchen kitchen, Quotation quotation, QuotationKitchenCreateDto kitchenDto, String userRole,
                                     StoredLightingRates storedLightingRates) {
        // Save accessories for this kitchen
        if (kitchenDto.getAccessories() != null) {
            for (QuotationAccessoryDto accessoryDto : kitchenDto.getAccessories()) {
                QuotationAccessory accessory = new QuotationAccessory();
                accessory.setQuotation(quotation);
                accessory.setKitchen(kitchen); // CRITICAL: Associate with kitchen
                accessory.setQuantity(accessoryDto.getQuantity());
                accessory.setUnitPrice(resolveAccessoryUnitPrice(accessoryDto, userRole));
                accessory.setDescription(accessoryDto.getDescription());
                accessory.setCustomItem(accessoryDto.getCustomItem());
                accessory.setCustomItemName(accessoryDto.getCustomItemName());

                // Set elevation fields
                accessory.setElevationId(accessoryDto.getElevationId());
                accessory.setElevationName(accessoryDto.getElevationName());

                // Populate item details for proper name display
                if (accessoryDto.getAccessoryId() != null) {
                    populateAccessoryItemDetails(accessory, accessoryDto.getAccessoryId());
                }

                pricingService.calculateAccessoryLineTotal(accessory, quotation.getAccessoriesMarginPercentage(), quotation.getAccessoriesTaxPercentage());
                accessoryRepository.save(accessory);
            }
        }

        // Save cabinets for this kitchen
        if (kitchenDto.getCabinets() != null) {
            for (QuotationCabinetDto cabinetDto : kitchenDto.getCabinets()) {
                QuotationCabinet cabinet = new QuotationCabinet();
                cabinet.setQuotation(quotation);
                cabinet.setKitchen(kitchen); // CRITICAL: Associate with kitchen
                cabinet.setQuantity(cabinetDto.getQuantity());
                cabinet.setWidthMm(cabinetDto.getWidthMm());
                cabinet.setHeightMm(cabinetDto.getHeightMm());
                cabinet.setDepthMm(cabinetDto.getDepthMm());
                cabinet.setUnitPrice(cabinetDto.getUnitPrice());
                cabinet.setCustomDimensions(cabinetDto.getCustomDimensions() != null && cabinetDto.getCustomDimensions()
                        ? "true" : "false");

                // Set material, lighting, and accessories fields
                cabinet.setMaterialId(cabinetDto.getMaterialId());
                cabinet.setMaterialRate(cabinetDto.getMaterialRate());
                cabinet.setMaterialCalculationType(cabinetDto.getMaterialCalculationType());
                cabinet.setLightingCost(cabinetDto.getLightingCost());
                cabinet.setAccessoriesCost(cabinetDto.getAccessoriesCost());
                // Only the choice is taken from the client; the cost is derived in
                // PricingServiceImpl from the cabinet type's rate.
                cabinet.setPowderCoating(Boolean.TRUE.equals(cabinetDto.getPowderCoating()));

                // Set inner panel fields
                cabinet.setInnerPanelTypeId(cabinetDto.getInnerPanelTypeId());
                cabinet.setInnerPanelRate(cabinetDto.getInnerPanelRate());
                cabinet.setInnerPanelMultiplier(cabinetDto.getInnerPanelMultiplier());
                cabinet.setInnerPanelQuantity(cabinetDto.getInnerPanelQuantity());

                // Set elevation fields
                cabinet.setElevationId(cabinetDto.getElevationId());
                cabinet.setElevationName(cabinetDto.getElevationName());

                // Populate cabinet type details for proper name display
                if (cabinetDto.getCabinetTypeId() != null) {
                    populateCabinetItemDetails(cabinet, cabinetDto.getCabinetTypeId());
                }

                // Set linked door type if provided
                if (cabinetDto.getLinkedDoorTypeId() != null) {
                    doorTypeRepository.findById(cabinetDto.getLinkedDoorTypeId())
                            .ifPresent(cabinet::setLinkedDoorType);
                }

                pricingService.calculateCabinetLineTotal(cabinet, quotation.getCabinetsMarginPercentage(), quotation.getCabinetsTaxPercentage());
                cabinetRepository.save(cabinet);
            }
        }

        // Save doors for this kitchen
        if (kitchenDto.getDoors() != null) {
            for (QuotationDoorDto doorDto : kitchenDto.getDoors()) {
                QuotationDoor door = new QuotationDoor();
                door.setQuotation(quotation);
                door.setKitchen(kitchen); // CRITICAL: Associate with kitchen
                door.setQuantity(doorDto.getQuantity());
                door.setWidthMm(doorDto.getWidthMm());
                door.setHeightMm(doorDto.getHeightMm());
                door.setUnitPrice(doorDto.getUnitPrice());
                door.setDoorFinish(doorDto.getDoorFinish());
                door.setDoorStyle(doorDto.getDoorStyle());
                door.setDescription(doorDto.getDescription());
                door.setCustomDimensions(doorDto.getCustomDimensions() != null ? doorDto.getCustomDimensions().toString() : null);

                // Set elevation fields
                door.setElevationId(doorDto.getElevationId());
                door.setElevationName(doorDto.getElevationName());

                // Populate door type details
                if (doorDto.getDoorTypeId() != null) {
                    populateDoorItemDetails(door, doorDto.getDoorTypeId());
                }

                pricingService.calculateDoorLineTotal(door, quotation.getDoorsMarginPercentage(), quotation.getDoorsTaxPercentage());
                doorRepository.save(door);
            }
        }

        // Save lighting for this kitchen
        if (kitchenDto.getLighting() != null) {
            for (QuotationLightingDto lightingDto : kitchenDto.getLighting()) {
                QuotationLighting lighting = new QuotationLighting();
                lighting.setQuotation(quotation);
                lighting.setKitchen(kitchen); // CRITICAL: Associate with kitchen
                lighting.setItemType(QuotationLighting.LightingItemType.valueOf(lightingDto.getItemType()));
                lighting.setItemId(lightingDto.getItemId());
                lighting.setQuantity(lightingDto.getQuantity());
                lighting.setUnitPrice(resolveLightingUnitPrice(lightingDto, userRole, storedLightingRates, kitchen));

                // Set the unit field based on item type
                lighting.setUnit(determineUnit(lightingDto.getItemType()));

                // Populate lighting item details for proper name display
                populateLightingItemDetails(lighting, lightingDto.getItemType(), lightingDto.getItemId());
                applyLightingItemNameFallback(lighting, lightingDto);

                pricingService.calculateLightingLineTotal(lighting, quotation.getLightingMarginPercentage(), quotation.getLightingTaxPercentage());
                lightingRepository.save(lighting);
            }
        }

        // Save other expenses for this kitchen
        if (kitchenDto.getOtherExpenses() != null) {
            for (QuotationOtherExpenseDto expenseDto : kitchenDto.getOtherExpenses()) {
                QuotationOtherExpense expense = new QuotationOtherExpense();
                expense.setQuotation(quotation);
                expense.setKitchen(kitchen);
                expense.setName(expenseDto.getName());
                expense.setAmount(expenseDto.getAmount() != null ? expenseDto.getAmount() : BigDecimal.ZERO);
                expense.setIsDefault(expenseDto.getIsDefault() != null ? expenseDto.getIsDefault() : false);
                otherExpenseRepository.save(expense);
            }
        }
    }

    /**
     * Deletes one quotation with everything that is only its own. Kitchens are removed by hand,
     * the same way an update replaces them, so their plan images, scope details and elevations go
     * with them whatever the foreign keys in a given database say. The work board and the edit
     * requests keep the quotation's id without a foreign key: a finished job forgets it (the board
     * shows the job without a quotation) and the quotation's edit requests are deleted.
     */
    private void removeQuotation(Quotation quotation) {
        Long id = quotation.getId();
        kitchenRepository.deleteByQuotationId(id);
        deleteExistingLineItems(id);
        quotationJobRepository.forgetQuotation(id);
        editRequests.quotationDeleted(id);
        quotationRepository.delete(quotation);
    }

    private void deleteExistingLineItems(Long quotationId) {
        accessoryRepository.deleteByQuotationId(quotationId);
        cabinetRepository.deleteByQuotationId(quotationId);
        doorRepository.deleteByQuotationId(quotationId);
        lightingRepository.deleteByQuotationId(quotationId);
        otherExpenseRepository.deleteByQuotationId(quotationId);
    }

    private void duplicateLineItems(Long originalQuotationId, Quotation newQuotation) {
        // Duplicate accessories
        List<QuotationAccessory> originalAccessories = accessoryRepository.findByQuotationId(originalQuotationId);
        for (QuotationAccessory original : originalAccessories) {
            QuotationAccessory copy = new QuotationAccessory();
            copy.setQuotation(newQuotation);
            copy.setAccessory(original.getAccessory());
            copy.setQuantity(original.getQuantity());
            copy.setUnitPrice(original.getUnitPrice());
            copy.setDescription(original.getDescription());
            copy.setCustomItem(original.getCustomItem());
            copy.setCustomItemName(original.getCustomItemName());
            copy.setTotalPrice(original.getTotalPrice());
            accessoryRepository.save(copy);
        }

        // Duplicate cabinets
        List<QuotationCabinet> originalCabinets = cabinetRepository.findByQuotationId(originalQuotationId);
        for (QuotationCabinet original : originalCabinets) {
            QuotationCabinet copy = new QuotationCabinet();
            copy.setQuotation(newQuotation);
            copy.setCabinetType(original.getCabinetType());
            copy.setQuantity(original.getQuantity());
            copy.setWidthMm(original.getWidthMm());
            copy.setHeightMm(original.getHeightMm());
            copy.setDepthMm(original.getDepthMm());
            copy.setCalculatedSqft(original.getCalculatedSqft());
            copy.setUnitPrice(original.getUnitPrice());
            copy.setTotalPrice(original.getTotalPrice());
            copy.setCustomDimensions(original.getCustomDimensions());
            // Copy material, lighting, and accessories fields
            copy.setMaterialId(original.getMaterialId());
            copy.setMaterialRate(original.getMaterialRate());
            copy.setMaterialCalculationType(original.getMaterialCalculationType());
            copy.setLightingCost(original.getLightingCost());
            copy.setPowderCoating(original.getPowderCoating());
            copy.setPowderCoatingCost(original.getPowderCoatingCost());
            copy.setAccessoriesCost(original.getAccessoriesCost());
            // Copy inner panel fields
            copy.setInnerPanelTypeId(original.getInnerPanelTypeId());
            copy.setInnerPanelRate(original.getInnerPanelRate());
            copy.setInnerPanelMultiplier(original.getInnerPanelMultiplier());
            copy.setInnerPanelQuantity(original.getInnerPanelQuantity());
            copy.setInnerPanelCost(original.getInnerPanelCost());
            cabinetRepository.save(copy);
        }

        // Duplicate doors
        List<QuotationDoor> originalDoors = doorRepository.findByQuotationId(originalQuotationId);
        for (QuotationDoor original : originalDoors) {
            QuotationDoor copy = new QuotationDoor();
            copy.setQuotation(newQuotation);
            copy.setDoorType(original.getDoorType());
            copy.setQuantity(original.getQuantity());
            copy.setWidthMm(original.getWidthMm());
            copy.setHeightMm(original.getHeightMm());
            copy.setCalculatedSqft(original.getCalculatedSqft());
            copy.setUnitPrice(original.getUnitPrice());
            copy.setTotalPrice(original.getTotalPrice());
            copy.setDoorFinish(original.getDoorFinish());
            copy.setDoorStyle(original.getDoorStyle());
            copy.setDescription(original.getDescription());
            copy.setCustomDimensions(original.getCustomDimensions());
            doorRepository.save(copy);
        }

        // Duplicate lighting
        List<QuotationLighting> originalLighting = lightingRepository.findByQuotationId(originalQuotationId);
        for (QuotationLighting original : originalLighting) {
            QuotationLighting copy = new QuotationLighting();
            copy.setQuotation(newQuotation);
            copy.setItemType(original.getItemType());
            copy.setItemId(original.getItemId());
            copy.setItemName(original.getItemName());
            copy.setQuantity(original.getQuantity());
            copy.setUnit(original.getUnit());
            copy.setUnitPrice(original.getUnitPrice());
            copy.setTotalPrice(original.getTotalPrice());
            copy.setSpecifications(original.getSpecifications());
            copy.setDescription(original.getDescription());
            copy.setWattage(original.getWattage());
            copy.setProfileType(original.getProfileType());
            copy.setSensorType(original.getSensorType());
            copy.setConnectorType(original.getConnectorType());
            lightingRepository.save(copy);
        }
    }

//    private void calculateQuotationTotals(Quotation quotation) {
//        BigDecimal subtotal = BigDecimal.ZERO;
//
//        // Calculate line items total
//        List<QuotationAccessory> accessories = accessoryRepository.findByQuotationId(quotation.getId());
//        subtotal = subtotal.add(accessories.stream()
//                .map(QuotationAccessory::getTotalPrice)
//                .reduce(BigDecimal.ZERO, BigDecimal::add));
//
//        List<QuotationCabinet> cabinets = cabinetRepository.findByQuotationId(quotation.getId());
//        subtotal = subtotal.add(cabinets.stream()
//                .map(QuotationCabinet::getTotalPrice)
//                .reduce(BigDecimal.ZERO, BigDecimal::add));
//
//        List<QuotationDoor> doors = doorRepository.findByQuotationId(quotation.getId());
//        subtotal = subtotal.add(doors.stream()
//                .map(QuotationDoor::getTotalPrice)
//                .reduce(BigDecimal.ZERO, BigDecimal::add));
//
//        List<QuotationLighting> lighting = lightingRepository.findByQuotationId(quotation.getId());
//        subtotal = subtotal.add(lighting.stream()
//                .map(QuotationLighting::getTotalPrice)
//                .reduce(BigDecimal.ZERO, BigDecimal::add));
//
//        // Add transportation and installation
//        subtotal = subtotal.add(quotation.getTransportationPrice())
//                .add(quotation.getInstallationPrice());
//
//        // Calculate margin and tax on base amount (before margin)
//        BigDecimal baseAmount = subtotal.subtract(quotation.getTransportationPrice())
//                .subtract(quotation.getInstallationPrice());
//
//        BigDecimal marginAmount = pricingService.calculateMarginAmount(baseAmount, quotation.getMarginPercentage());
//        BigDecimal taxAmount = pricingService.calculateTaxAmount(subtotal.add(marginAmount), quotation.getTaxPercentage());
//
//        // Set calculated values
//        quotation.setSubtotal(subtotal);
//        quotation.setMarginAmount(marginAmount);
//        quotation.setTaxAmount(taxAmount);
//        quotation.setTotalAmount(subtotal.add(marginAmount).add(taxAmount));
//    }

    // Conversion methods
    private QuotationDto convertToDto(Quotation quotation, String userRole) {
        QuotationDto dto = new QuotationDto();

        dto.setId(quotation.getId());
        dto.setCustomerId(quotation.getCustomer().getId());
        dto.setCustomerName(quotation.getCustomer().getName());
        dto.setCustomerAddress(quotation.getCustomer().getAddress());
        dto.setQuotationNumber(quotation.getQuotationNumber());
        if (quotation.getFolder() != null) {
            dto.setFolderId(quotation.getFolder().getId());
            dto.setFolderName(quotation.getFolder().getName());
        }
        dto.setVersionNumber(quotation.getVersionNumber());
        dto.setProjectName(quotation.getProjectName());
        dto.setTransportationPrice(quotation.getTransportationPrice());
        dto.setInstallationPrice(quotation.getInstallationPrice());
        dto.setTaxPercentage(quotation.getTaxPercentage());
        
        // Set category-specific margin and tax percentages (needed for editing)
        dto.setAccessoriesMarginPercentage(quotation.getAccessoriesMarginPercentage());
        dto.setCabinetsMarginPercentage(quotation.getCabinetsMarginPercentage());
        dto.setDoorsMarginPercentage(quotation.getDoorsMarginPercentage());
        dto.setLightingMarginPercentage(quotation.getLightingMarginPercentage());
        dto.setAccessoriesTaxPercentage(quotation.getAccessoriesTaxPercentage());
        dto.setCabinetsTaxPercentage(quotation.getCabinetsTaxPercentage());
        dto.setDoorsTaxPercentage(quotation.getDoorsTaxPercentage());
        dto.setLightingTaxPercentage(quotation.getLightingTaxPercentage());
        dto.setMiscellaneousMarginPercentage(quotation.getMiscellaneousMarginPercentage());
        dto.setMiscellaneousTaxPercentage(quotation.getMiscellaneousTaxPercentage());

        // Per-category MRP (list price) margin & tax percentages (for editing)
        dto.setAccessoriesMrpMarginPercentage(quotation.getAccessoriesMrpMarginPercentage());
        dto.setCabinetsMrpMarginPercentage(quotation.getCabinetsMrpMarginPercentage());
        dto.setDoorsMrpMarginPercentage(quotation.getDoorsMrpMarginPercentage());
        dto.setLightingMrpMarginPercentage(quotation.getLightingMrpMarginPercentage());
        dto.setAccessoriesMrpTaxPercentage(quotation.getAccessoriesMrpTaxPercentage());
        dto.setCabinetsMrpTaxPercentage(quotation.getCabinetsMrpTaxPercentage());
        dto.setDoorsMrpTaxPercentage(quotation.getDoorsMrpTaxPercentage());
        dto.setLightingMrpTaxPercentage(quotation.getLightingMrpTaxPercentage());
        dto.setMiscellaneousMrpMarginPercentage(quotation.getMiscellaneousMrpMarginPercentage());
        dto.setMiscellaneousMrpTaxPercentage(quotation.getMiscellaneousMrpTaxPercentage());

        // Margin codes for whoever is shown margins as codes (the administrator gets them too).
        if (PricingView.seesMarginCodes(userRole)) {
            Map<BigDecimal, String> codes = marginCodes.byPercent();
            dto.setAccessoriesMarginCode(MarginCodeService.codeOf(codes, quotation.getAccessoriesMarginPercentage()));
            dto.setCabinetsMarginCode(MarginCodeService.codeOf(codes, quotation.getCabinetsMarginPercentage()));
            dto.setDoorsMarginCode(MarginCodeService.codeOf(codes, quotation.getDoorsMarginPercentage()));
            dto.setLightingMarginCode(MarginCodeService.codeOf(codes, quotation.getLightingMarginPercentage()));
            dto.setMiscellaneousMarginCode(MarginCodeService.codeOf(codes, quotation.getMiscellaneousMarginPercentage()));
            dto.setAccessoriesMrpMarginCode(MarginCodeService.codeOf(codes, quotation.getAccessoriesMrpMarginPercentage()));
            dto.setCabinetsMrpMarginCode(MarginCodeService.codeOf(codes, quotation.getCabinetsMrpMarginPercentage()));
            dto.setDoorsMrpMarginCode(MarginCodeService.codeOf(codes, quotation.getDoorsMrpMarginPercentage()));
            dto.setLightingMrpMarginCode(MarginCodeService.codeOf(codes, quotation.getLightingMrpMarginPercentage()));
            dto.setMiscellaneousMrpMarginCode(MarginCodeService.codeOf(codes, quotation.getMiscellaneousMrpMarginPercentage()));
        }

        // Margins are for those allowed to see them. These DTO fields carry a default of their own
        // (20), so "not shown" has to be written explicitly — otherwise the default would look
        // like the quotation's real margin.
        if (!PricingView.seesMargins(userRole)) {
            dto.setAccessoriesMarginPercentage(null);
            dto.setCabinetsMarginPercentage(null);
            dto.setDoorsMarginPercentage(null);
            dto.setLightingMarginPercentage(null);
            dto.setMiscellaneousMarginPercentage(null);
            dto.setAccessoriesMrpMarginPercentage(null);
            dto.setCabinetsMrpMarginPercentage(null);
            dto.setDoorsMrpMarginPercentage(null);
            dto.setLightingMrpMarginPercentage(null);
            dto.setMiscellaneousMrpMarginPercentage(null);
        }

        // Subtotal is the pre-margin cost base — internal. Tax and the total the customer pays
        // stay visible to everyone.
        if (PricingView.seesRates(userRole)) {
            dto.setSubtotal(quotation.getSubtotal());
        }
        dto.setTaxAmount(quotation.getTaxAmount());
        dto.setTotalAmount(quotation.getTotalAmount());
        dto.setStatus(quotation.getStatus());
        dto.setValidUntil(quotation.getValidUntil());
        dto.setNotes(quotation.getNotes());
        dto.setTermsConditions(quotation.getTermsConditions());
        dto.setWarrantyAndService(quotation.getWarrantyAndService());
        dto.setCreatedBy(quotation.getCreatedBy());
        dto.setApprovedBy(quotation.getApprovedBy());
        dto.setApprovedAt(quotation.getApprovedAt());
        dto.setCreatedAt(quotation.getCreatedAt());
        dto.setUpdatedAt(quotation.getUpdatedAt());

        // Set signature integration fields
        if (quotation.getSignedDocument() != null) {
            dto.setSignedDocumentId(quotation.getSignedDocument().getId());
            dto.setSignatureStatus(quotation.getSignedDocument().getStatus().name());
            
            // Populate signer information from SignedDocument (if signed)
            if (quotation.getSignedDocument().getStatus() == SignatureStatus.SIGNED) {
                dto.setSignerName(quotation.getSignedDocument().getCustomerName());
                dto.setSignerEmail(quotation.getSignedDocument().getCustomerEmail());
                dto.setSignerPhone(quotation.getSignedDocument().getCustomerPhone());
            }
        }
        dto.setQuotationSignedAt(quotation.getQuotationSignedAt());

        // Important Note & Payment Terms
        dto.setImportantNote(quotation.getImportantNote());
        dto.setPaymentAcceptancePct(quotation.getPaymentAcceptancePct());
        dto.setPaymentDeliveryPct(quotation.getPaymentDeliveryPct());
        dto.setPaymentInstallationPct(quotation.getPaymentInstallationPct());

        // Category-wise totals. The final totals are what the customer pays and stay visible to
        // everyone; the base totals are pre-margin cost, so they go only to those allowed to see
        // rates — a base total sitting next to a final total reveals the markup by subtraction.
        boolean seesRates = PricingView.seesRates(userRole);
        if (quotation.getAccessoriesBaseTotal() != null) {
            if (seesRates) dto.setAccessoriesBaseTotal(quotation.getAccessoriesBaseTotal());
            dto.setAccessoriesFinalTotal(quotation.getAccessoriesFinalTotal());
        }
        if (quotation.getCabinetsBaseTotal() != null) {
            if (seesRates) dto.setCabinetsBaseTotal(quotation.getCabinetsBaseTotal());
            dto.setCabinetsFinalTotal(quotation.getCabinetsFinalTotal());
        }
        if (quotation.getDoorsBaseTotal() != null) {
            if (seesRates) dto.setDoorsBaseTotal(quotation.getDoorsBaseTotal());
            dto.setDoorsFinalTotal(quotation.getDoorsFinalTotal());
        }
        if (quotation.getLightingBaseTotal() != null) {
            if (seesRates) dto.setLightingBaseTotal(quotation.getLightingBaseTotal());
            dto.setLightingFinalTotal(quotation.getLightingFinalTotal());
        }

        // GST per category is customer-facing, like each kitchen's (sent to everyone). Left at its
        // default it read 0 next to a real total for anyone without "See margins".
        if (quotation.getAccessoriesTaxAmount() != null) dto.setAccessoriesTaxAmount(quotation.getAccessoriesTaxAmount());
        if (quotation.getCabinetsTaxAmount() != null) dto.setCabinetsTaxAmount(quotation.getCabinetsTaxAmount());
        if (quotation.getDoorsTaxAmount() != null) dto.setDoorsTaxAmount(quotation.getDoorsTaxAmount());
        if (quotation.getLightingTaxAmount() != null) dto.setLightingTaxAmount(quotation.getLightingTaxAmount());

        // Margin details only for those allowed to see margins
        if (PricingView.seesMargins(userRole)) {
            dto.setMarginPercentage(quotation.getMarginPercentage());
            dto.setMarginAmount(quotation.getMarginAmount());

            // Category-wise margin for admin if they exist
            if (quotation.getAccessoriesMarginAmount() != null) {
                dto.setAccessoriesMarginAmount(quotation.getAccessoriesMarginAmount());
            }
            if (quotation.getCabinetsMarginAmount() != null) {
                dto.setCabinetsMarginAmount(quotation.getCabinetsMarginAmount());
            }
            if (quotation.getDoorsMarginAmount() != null) {
                dto.setDoorsMarginAmount(quotation.getDoorsMarginAmount());
            }
            if (quotation.getLightingMarginAmount() != null) {
                dto.setLightingMarginAmount(quotation.getLightingMarginAmount());
            }
        }

        // Load line items
        dto.setAccessories(loadAccessories(quotation.getId(), userRole));
        dto.setCabinets(loadCabinets(quotation.getId(), userRole));
        dto.setDoors(loadDoors(quotation.getId(), userRole));
        dto.setLighting(loadLighting(quotation.getId(), userRole));
        dto.setOtherExpenses(loadOtherExpenses(quotation.getId()));

        // Load kitchens
        dto.setKitchens(loadKitchens(quotation.getId(), userRole));

        // MRP (list price) — per-category breakdown computed once here with the entity's
        // (always-available) per-category MRP margin/tax so it is correct for every role.
        // totalAmount is the Offer Price; the per-category MRP totals feed the PDF MRP split-up.
        QuotationMrpCalculator.MrpRates mrpRates = QuotationMrpCalculator.MrpRates.from(quotation);
        // The MRP is customer-facing but is worked out from each category's total BEFORE margin,
        // which is not sent to someone without "See rates". Worked out from what they were sent,
        // every category of their PDF read 0, so it is worked out from the full figures here and
        // only the result goes into their answer.
        boolean fullFigures = PricingView.seesRates(userRole);
        List<QuotationKitchenDto> mrpKitchens = fullFigures || dto.getKitchens() == null
                ? dto.getKitchens()
                : mrpInputs(quotation.getId());
        Map<Long, QuotationKitchenDto> mrpKitchenById = new HashMap<>();
        if (mrpKitchens != null) {
            for (QuotationKitchenDto k : mrpKitchens) {
                mrpKitchenById.put(k.getId(), k);
            }
        }
        if (dto.getKitchens() != null) {
            for (QuotationKitchenDto kdto : dto.getKitchens()) {
                QuotationKitchenDto source = mrpKitchenById.getOrDefault(kdto.getId(), kdto);
                QuotationMrpCalculator.MrpBreakdown kb = QuotationMrpCalculator.computeKitchenMrp(source, mrpRates);
                kdto.setAccessoriesMrpTotal(kb.accessories);
                kdto.setCabinetsMrpTotal(kb.cabinets);
                kdto.setDoorsMrpTotal(kb.doors);
                kdto.setLightingMrpTotal(kb.lighting);
                kdto.setMiscMrpTotal(kb.misc);
                kdto.setMrpTotal(kb.total);
            }
        }
        QuotationDto mrpSource = dto;
        if (!fullFigures) {
            mrpSource = new QuotationDto();
            mrpSource.setKitchens(mrpKitchens);
            mrpSource.setTransportationPrice(quotation.getTransportationPrice());
            mrpSource.setInstallationPrice(quotation.getInstallationPrice());
            mrpSource.setOtherExpenses(dto.getOtherExpenses());
            mrpSource.setAccessoriesBaseTotal(quotation.getAccessoriesBaseTotal());
            mrpSource.setCabinetsBaseTotal(quotation.getCabinetsBaseTotal());
            mrpSource.setDoorsBaseTotal(quotation.getDoorsBaseTotal());
            mrpSource.setLightingBaseTotal(quotation.getLightingBaseTotal());
        }
        QuotationMrpCalculator.MrpBreakdown mrp = QuotationMrpCalculator.computeQuotationMrp(mrpSource, mrpRates);
        dto.setAccessoriesMrpTotal(mrp.accessories);
        dto.setCabinetsMrpTotal(mrp.cabinets);
        dto.setDoorsMrpTotal(mrp.doors);
        dto.setLightingMrpTotal(mrp.lighting);
        dto.setMiscMrpTotal(mrp.misc);
        dto.setMrpFinal(mrp.total);

        return dto;
    }

    private QuotationSummaryDto convertToSummaryDto(Quotation quotation) {
        return new QuotationSummaryDto(
                quotation.getId(),
                quotation.getQuotationNumber(),
                quotation.getCustomer().getName(),
                ProjectTypes.list(quotation.getCustomer().getProjectTypes()),
                quotation.getProjectName(),
                quotation.getTotalAmount(),
                quotation.getStatus(),
                quotation.getValidUntil(),
                quotation.getUpdatedAt() != null ? quotation.getUpdatedAt() : quotation.getCreatedAt(),
                quotation.getCreatedBy(),
                quotation.getFolder() != null ? quotation.getFolder().getId() : null,
                quotation.getVersionNumber(),
                false // latestInFolder: set by the caller, which sees the whole folder
        );
    }

    private List<QuotationAccessoryDto> loadAccessories(Long quotationId, String userRole) {
        List<QuotationAccessory> accessories = accessoryRepository.findByQuotationId(quotationId);
        return accessories.stream().map(quotationAccessory -> {
            QuotationAccessoryDto dto = new QuotationAccessoryDto();
            dto.setId(quotationAccessory.getId());
            dto.setQuantity(quotationAccessory.getQuantity());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(quotationAccessory.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, quotationAccessory.getUnitPrice(), BigDecimal.ONE,
                    quantityOf(quotationAccessory.getQuantity()), quotationAccessory.getQuotation() == null ? null : quotationAccessory.getQuotation().getAccessoriesMarginPercentage());
            dto.setTotalPrice(quotationAccessory.getTotalPrice());
            dto.setDescription(quotationAccessory.getDescription());
            dto.setCustomItem(quotationAccessory.getCustomItem());
            dto.setCustomItemName(quotationAccessory.getCustomItemName());

            // CRITICAL: Map accessory entity data for proper name display
            Accessory accessory = quotationAccessory.getAccessory();
            if (accessory != null) {
                dto.setAccessoryId(accessory.getId());
                dto.setAccessoryName(accessory.getName()); // THIS IS KEY FOR PDF NAME DISPLAY
                dto.setImageUrl(accessory.getImageUrl());
                dto.setWidthMm(accessory.getWidthMm());
                dto.setHeightMm(accessory.getHeightMm());
                dto.setDepthMm(accessory.getDepthMm());
                dto.setColor(accessory.getColor());
                dto.setMaterialCode(accessory.getMaterialCode());

                // Brand and category info
                if (accessory.getBrand() != null) {
                    dto.setBrandName(accessory.getBrand().getName());
                }
                if (accessory.getCategory() != null) {
                    dto.setCategoryName(accessory.getCategory().getName());
                }
            } else if (quotationAccessory.getCustomItem() != null && quotationAccessory.getCustomItem()) {
                // For custom items, use the custom name
                dto.setAccessoryName(quotationAccessory.getCustomItemName());
            }

            // Set kitchen ID if associated
            if (quotationAccessory.getKitchen() != null) {
                dto.setKitchenId(quotationAccessory.getKitchen().getId());
            }

            // Set elevation fields
            dto.setElevationId(quotationAccessory.getElevationId());
            dto.setElevationName(quotationAccessory.getElevationName());

            return dto;
        }).toList();
    }

    /**
     * Unit prices are withheld from non-admin responses, so an incoming line item may legitimately
     * carry a null unitPrice when a staff member re-saves a quotation they were shown. Resolving it
     * from the catalog keeps the total correct, and means the price no longer depends on whatever
     * the client sends back.
     *
     * <p>Cabinets and doors do not need this — PricingServiceImpl recomputes their unit price from
     * dimensions and rates on every save.
     */
    /**
     * Unit price for a saved accessory line, falling back to the catalogue when the client did
     * not supply one.
     *
     * <p>Non-positive counts as "not supplied", not as a real price. Staff never receive
     * unitPrice (it is withheld in loadAccessories), and the builder used to send the withheld
     * value back as 0 — which passed a plain null check and silently overwrote the real price
     * with zero. A catalogued accessory is never genuinely free, so resolving from the catalogue
     * is always the better answer; a custom line with no accessoryId can still be zero.
     */
    private BigDecimal resolveAccessoryUnitPrice(QuotationAccessoryDto dto, String userRole) {
        // Staff are never shown unitPrice, so whatever their payload carries is an artefact of the
        // withheld field, not an intention. Ignore it outright and use the catalogue.
        boolean callerSeesPricing = PricingView.setsRates(userRole);
        if (callerSeesPricing && dto.getUnitPrice() != null && dto.getUnitPrice().signum() > 0) {
            return dto.getUnitPrice();
        }
        if (dto.getAccessoryId() == null) {
            // A custom line has no catalogue entry to fall back on, so an admin's figure stands
            // and a staff save keeps whatever was already stored (resolved by the caller).
            return callerSeesPricing && dto.getUnitPrice() != null ? dto.getUnitPrice() : BigDecimal.ZERO;
        }
        return productAccessoryRepository.findById(dto.getAccessoryId())
                .map(a -> {
                    if (a.getCompanyPrice() != null && a.getCompanyPrice().signum() > 0) {
                        return a.getCompanyPrice();
                    }
                    return a.getMrp() != null ? a.getMrp() : BigDecimal.ZERO;
                })
                .orElse(BigDecimal.ZERO);
    }

    /**
     * Unit price for a saved lighting line. See {@link #resolveAccessoryUnitPrice} — same
     * non-positive-means-unsupplied rule, and the administrator's figure always stands.
     *
     * <p>For everyone else the price sent is ignored, with one exception below, and the line is
     * priced in this order:
     * <ol>
     *   <li>A light the quotation already has keeps the rate stored for it. Every save rebuilds
     *       the lines, and before this a staff save re-priced each of them from the catalogue —
     *       which gave 0 for a custom light, and 0 for any light whose catalogue item was gone.</li>
     *   <li>A custom light that is new takes the price typed by the person adding it. It has no
     *       catalogue entry, so nothing is hidden from them and nothing stored is overwritten.</li>
     *   <li>A catalogue light that is new is priced from the catalogue, the same way the
     *       administrator's screen prices it: company price, else MRP, else the base price.</li>
     * </ol>
     *
     * @param kitchen the kitchen the line is saved into; null for a line outside any kitchen
     */
    private BigDecimal resolveLightingUnitPrice(QuotationLightingDto dto, String userRole,
                                                StoredLightingRates storedLightingRates, QuotationKitchen kitchen) {
        boolean callerSeesPricing = PricingView.setsRates(userRole);
        boolean priceSent = dto.getUnitPrice() != null && dto.getUnitPrice().signum() > 0;
        if (callerSeesPricing && priceSent) {
            return dto.getUnitPrice();
        }
        if (dto.getItemType() == null || dto.getItemId() == null) {
            return callerSeesPricing && dto.getUnitPrice() != null ? dto.getUnitPrice() : BigDecimal.ZERO;
        }
        if (!callerSeesPricing) {
            BigDecimal stored = storedLightingRates.find(kitchen, dto.getItemType(), dto.getItemId());
            if (stored != null) {
                return stored;
            }
        }
        BigDecimal price = switch (dto.getItemType()) {
            case "LIGHT_PROFILE" -> lightProfileRepository.findById(dto.getItemId())
                    .map(p -> firstPositive(p.getCompanyPrice(), p.getMrp(), p.getPricePerMeter())).orElse(null);
            case "DRIVER" -> driverRepository.findById(dto.getItemId())
                    .map(d -> firstPositive(d.getCompanyPrice(), d.getMrp(), d.getPrice())).orElse(null);
            case "CONNECTOR" -> connectorRepository.findById(dto.getItemId())
                    .map(c -> firstPositive(c.getCompanyPrice(), c.getMrp(), c.getPricePerPiece())).orElse(null);
            case "SENSOR" -> sensorRepository.findById(dto.getItemId())
                    .map(s -> firstPositive(s.getCompanyPrice(), s.getMrp(), s.getPricePerPiece())).orElse(null);
            case "CUSTOM" -> priceSent ? dto.getUnitPrice() : null;
            default -> null;
        };
        return price != null ? price : BigDecimal.ZERO;
    }

    private static BigDecimal firstPositive(BigDecimal... candidates) {
        for (BigDecimal candidate : candidates) {
            if (candidate != null && candidate.signum() > 0) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * The offer margin a new quotation starts with. Margins are the administrator's: their screen
     * sends the figure they chose. Everyone else is not shown the margin settings, so what their
     * screen sends is its own built-in number rather than a decision — it is ignored, and the
     * quotation takes the margin of the one being copied ("Save as New"), or else the
     * administrator's setting. Before this a quotation started by staff carried different
     * margins, and so different rates, than the same quotation started by the administrator.
     */
    private BigDecimal startingMargin(BigDecimal sent, BigDecimal copiedFrom, String category, boolean callerSetsMargins) {
        if (callerSetsMargins && sent != null) {
            return sent;
        }
        if (!callerSetsMargins && copiedFrom != null) {
            return copiedFrom;
        }
        return systemSettingService.getMarginPercentage(category);
    }

    /**
     * The MRP (list price) margin a new quotation starts with. The administrator's is what the screen
     * sends — there is no setting for it — or, failing that, the offer margin. Anyone else may not
     * set it: what they send is ignored, and the quotation keeps the margin of the one it is made
     * from ("Save as New"), or else starts from the screen's usual 60% (see startingMrpPercent).
     */
    private static BigDecimal startingMrpMargin(BigDecimal sent, BigDecimal copiedFrom, BigDecimal offer, String category,
                                                boolean callerSetsMargins) {
        if (!callerSetsMargins) {
            return copiedFrom != null ? copiedFrom : MarginCodeService.startingMrpPercent(category);
        }
        return sent != null ? sent : offer;
    }

    /** A quotation's margins by the field names margin codes use (none for no quotation). */
    private static Map<String, BigDecimal> marginsOf(Quotation q) {
        Map<String, BigDecimal> m = new java.util.HashMap<>();
        if (q == null) {
            return m;
        }
        m.put("accessories", q.getAccessoriesMarginPercentage());
        m.put("cabinets", q.getCabinetsMarginPercentage());
        m.put("doors", q.getDoorsMarginPercentage());
        m.put("lighting", q.getLightingMarginPercentage());
        m.put("miscellaneous", q.getMiscellaneousMarginPercentage());
        m.put("mrpAccessories", q.getAccessoriesMrpMarginPercentage());
        m.put("mrpCabinets", q.getCabinetsMrpMarginPercentage());
        m.put("mrpDoors", q.getDoorsMrpMarginPercentage());
        m.put("mrpLighting", q.getLightingMrpMarginPercentage());
        m.put("mrpMiscellaneous", q.getMiscellaneousMrpMarginPercentage());
        return m;
    }

    /** The margin codes someone chose, by the field they belong to (blank = not chosen). */
    private static Map<String, String> chosenCodes(String accessories, String cabinets, String doors, String lighting,
                                                   String miscellaneous, String mrpAccessories, String mrpCabinets,
                                                   String mrpDoors, String mrpLighting, String mrpMiscellaneous) {
        Map<String, String> chosen = new java.util.LinkedHashMap<>();
        chosen.put("accessories", accessories);
        chosen.put("cabinets", cabinets);
        chosen.put("doors", doors);
        chosen.put("lighting", lighting);
        chosen.put("miscellaneous", miscellaneous);
        chosen.put("mrpAccessories", mrpAccessories);
        chosen.put("mrpCabinets", mrpCabinets);
        chosen.put("mrpDoors", mrpDoors);
        chosen.put("mrpLighting", mrpLighting);
        chosen.put("mrpMiscellaneous", mrpMiscellaneous);
        return chosen;
    }

    private static BigDecimal quantityOf(Integer quantity) {
        return BigDecimal.valueOf(quantity == null ? 1 : quantity);
    }

    /**
     * A line's rate and amount with its category's margin, before GST: the price the customer is
     * charged for it. Sent to everyone who sees the quotation (staff shown margin codes see these
     * instead of the rates and percentages). Nothing is set when the rate or margin is unknown.
     */
    private static void withMargin(java.util.function.Consumer<BigDecimal> rateOut, java.util.function.Consumer<BigDecimal> amountOut,
                                   BigDecimal unitPrice, BigDecimal per, BigDecimal quantity, BigDecimal marginPct) {
        if (unitPrice == null || marginPct == null) {
            return;
        }
        BigDecimal factor = BigDecimal.ONE.add(marginPct.divide(BigDecimal.valueOf(100), 10, java.math.RoundingMode.HALF_UP));
        BigDecimal rate = unitPrice.multiply(factor);
        BigDecimal amount = rate.multiply(per == null ? BigDecimal.ONE : per).multiply(quantity == null ? BigDecimal.ONE : quantity);
        rateOut.accept(rate.setScale(2, java.math.RoundingMode.HALF_UP));
        amountOut.accept(amount.setScale(2, java.math.RoundingMode.HALF_UP));
    }

    /** Per kitchen, only what the MRP is worked out from: the totals before margin and the expenses. */
    private List<QuotationKitchenDto> mrpInputs(Long quotationId) {
        return kitchenRepository.findByQuotationIdOrderByKitchenOrderAsc(quotationId).stream().map(kitchen -> {
            QuotationKitchenDto k = new QuotationKitchenDto();
            k.setId(kitchen.getId());
            k.setAccessoriesBaseTotal(kitchen.getAccessoriesBaseTotal());
            k.setCabinetsBaseTotal(kitchen.getCabinetsBaseTotal());
            k.setDoorsBaseTotal(kitchen.getDoorsBaseTotal());
            k.setLightingBaseTotal(kitchen.getLightingBaseTotal());
            k.setOtherExpenses(loadOtherExpensesForKitchen(kitchen.getId()));
            return k;
        }).toList();
    }

    /**
     * @param userRole who is asking, as a {@link PricingView}. Base totals go to those allowed to
     *                 see rates and margin amounts to those allowed to see margins; everyone else
     *                 gets only the customer-facing figures.
     */
    private List<QuotationKitchenDto> loadKitchens(Long quotationId, String userRole) {
        boolean seesRates = PricingView.seesRates(userRole);
        boolean seesMargins = PricingView.seesMargins(userRole);
        List<QuotationKitchen> kitchens = kitchenRepository.findByQuotationIdOrderByKitchenOrderAsc(quotationId);
        return kitchens.stream().map(kitchen -> {
            QuotationKitchenDto dto = new QuotationKitchenDto();
            dto.setId(kitchen.getId());
            dto.setQuotationId(kitchen.getQuotation().getId());
            dto.setKitchenName(kitchen.getKitchenName());
            dto.setKitchenOrder(kitchen.getKitchenOrder());
            dto.setTransportationPrice(kitchen.getTransportationPrice());
            dto.setInstallationPrice(kitchen.getInstallationPrice());

            // Category totals. Final totals and tax are customer-facing; base totals and margin
            // amounts are internal and only populated for a super admin.
            dto.setAccessoriesTaxAmount(kitchen.getAccessoriesTaxAmount());
            dto.setAccessoriesFinalTotal(kitchen.getAccessoriesFinalTotal());
            dto.setCabinetsTaxAmount(kitchen.getCabinetsTaxAmount());
            dto.setCabinetsFinalTotal(kitchen.getCabinetsFinalTotal());
            dto.setDoorsTaxAmount(kitchen.getDoorsTaxAmount());
            dto.setDoorsFinalTotal(kitchen.getDoorsFinalTotal());
            dto.setLightingTaxAmount(kitchen.getLightingTaxAmount());
            dto.setLightingFinalTotal(kitchen.getLightingFinalTotal());

            if (seesRates) {
                dto.setAccessoriesBaseTotal(kitchen.getAccessoriesBaseTotal());
                dto.setCabinetsBaseTotal(kitchen.getCabinetsBaseTotal());
                dto.setDoorsBaseTotal(kitchen.getDoorsBaseTotal());
                dto.setLightingBaseTotal(kitchen.getLightingBaseTotal());
            }
            if (seesMargins) {
                dto.setAccessoriesMarginAmount(kitchen.getAccessoriesMarginAmount());
                dto.setCabinetsMarginAmount(kitchen.getCabinetsMarginAmount());
                dto.setDoorsMarginAmount(kitchen.getDoorsMarginAmount());
                dto.setLightingMarginAmount(kitchen.getLightingMarginAmount());
            }

            // Kitchen totals
            dto.setTaxAmount(kitchen.getTaxAmount());
            dto.setTotalAmount(kitchen.getTotalAmount());
            if (seesRates) {
                dto.setSubtotal(kitchen.getSubtotal());
            }
            if (seesMargins) {
                dto.setMarginAmount(kitchen.getMarginAmount());
            }
            
            // Load scope details
            List<QuotationKitchenScopeDetail> scopeDetails = kitchenScopeDetailRepository.findByKitchenIdOrderByFieldOrderAsc(kitchen.getId());
            dto.setScopeDetails(scopeDetails.stream().map(sd -> {
                QuotationKitchenScopeDetailDto sddto = new QuotationKitchenScopeDetailDto();
                sddto.setId(sd.getId());
                sddto.setKitchenId(sd.getKitchen().getId());
                sddto.setFieldName(sd.getFieldName());
                sddto.setFieldValue(sd.getFieldValue());
                sddto.setFieldOrder(sd.getFieldOrder());
                return sddto;
            }).toList());
            
            // Load elevations
            List<QuotationElevation> elevations = elevationRepository.findByKitchenIdOrderByDisplayOrderAsc(kitchen.getId());
            dto.setElevations(elevations.stream().map(el -> {
                QuotationElevationDto eldto = new QuotationElevationDto();
                eldto.setId(el.getId());
                eldto.setName(el.getName());
                eldto.setDisplayOrder(el.getDisplayOrder());
                eldto.setKitchenId(el.getKitchen().getId());
                return eldto;
            }).toList());

            // Load plan images
            List<QuotationKitchenPlanImage> planImages = kitchenPlanImageRepository.findByKitchenIdOrderByImageOrderAsc(kitchen.getId());
            dto.setPlanImages(planImages.stream().map(pi -> {
                QuotationKitchenPlanImageDto pidto = new QuotationKitchenPlanImageDto();
                pidto.setId(pi.getId());
                pidto.setKitchenId(pi.getKitchen().getId());
                if (pi.getCustomerPlanImage() != null) {
                    pidto.setCustomerPlanImageId(pi.getCustomerPlanImage().getId());
                }
                if (pi.getDesignPhaseFile() != null) {
                    pidto.setDesignPhaseFileId(pi.getDesignPhaseFile().getId());
                }
                
                // Use URL from referenced entity if available (ensures correct path)
                String imageUrl = pi.getImageUrl();
                if (pi.getCustomerPlanImage() != null && pi.getCustomerPlanImage().getImageUrl() != null) {
                    imageUrl = pi.getCustomerPlanImage().getImageUrl();
                } else if (pi.getDesignPhaseFile() != null && pi.getDesignPhaseFile().getFileUrl() != null) {
                    // Use URL from DesignPhaseFile (ensures correct /uploads/design-files/ path)
                    imageUrl = pi.getDesignPhaseFile().getFileUrl();
                }
                
                pidto.setImageName(pi.getImageName());
                pidto.setImageUrl(imageUrl);
                pidto.setImageOrder(pi.getImageOrder());
                return pidto;
            }).toList());
            
            // Load products for this kitchen
            List<QuotationAccessoryDto> accessories = loadAccessoriesForKitchen(kitchen.getId(), userRole);
            List<QuotationCabinetDto> cabinets = loadCabinetsForKitchen(kitchen.getId(), userRole);
            List<QuotationDoorDto> doors = loadDoorsForKitchen(kitchen.getId(), userRole);
            List<QuotationLightingDto> lighting = loadLightingForKitchen(kitchen.getId(), userRole);
            
            dto.setAccessories(accessories);
            dto.setCabinets(cabinets);
            dto.setDoors(doors);
            dto.setLighting(lighting);
            dto.setOtherExpenses(loadOtherExpensesForKitchen(kitchen.getId()));

            return dto;
        }).toList();
    }

    private List<QuotationCabinetDto> loadCabinets(Long quotationId, String userRole) {
        List<QuotationCabinet> cabinets = cabinetRepository.findByQuotationId(quotationId);
        return cabinets.stream().map(cabinet -> {
            QuotationCabinetDto dto = new QuotationCabinetDto();
            dto.setId(cabinet.getId());
            dto.setQuantity(cabinet.getQuantity());
            dto.setWidthMm(cabinet.getWidthMm());
            dto.setHeightMm(cabinet.getHeightMm());
            dto.setDepthMm(cabinet.getDepthMm());
            dto.setCalculatedSqft(cabinet.getCalculatedSqft());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(cabinet.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, cabinet.getUnitPrice(), BigDecimal.ONE,
                    quantityOf(cabinet.getQuantity()), cabinet.getQuotation() == null ? null : cabinet.getQuotation().getCabinetsMarginPercentage());
            dto.setTotalPrice(cabinet.getTotalPrice());

            if (cabinet.getCustomDimensions() != null) {
                dto.setCustomDimensions("true".equals(cabinet.getCustomDimensions()));
            }

            // Margin only for those allowed to see margins
            if (PricingView.seesMargins(userRole)) {
                BigDecimal baseAmount;
                if (cabinet.getCalculatedSqft() != null) {
                    baseAmount = cabinet.getUnitPrice().multiply(cabinet.getCalculatedSqft()).multiply(BigDecimal.valueOf(cabinet.getQuantity()));
                } else {
                    baseAmount = cabinet.getUnitPrice().multiply(BigDecimal.valueOf(cabinet.getQuantity()));
                }

                BigDecimal marginAmount = pricingService.calculateMarginAmount(baseAmount, cabinet.getQuotation().getMarginPercentage());
                BigDecimal taxAmount = pricingService.calculateTaxAmount(baseAmount.add(marginAmount), cabinet.getQuotation().getTaxPercentage());

                dto.setMarginAmount(marginAmount);
                dto.setTaxAmount(taxAmount);
            }

            // CRITICAL: Map cabinet type data for proper name display
            CabinetType cabinetType = cabinet.getCabinetType();
            if (cabinetType != null) {
                dto.setCabinetTypeId(cabinetType.getId());
                dto.setCabinetTypeName(cabinetType.getName()); // THIS IS KEY FOR PDF NAME DISPLAY
            }

            // Map linked door type for PDF display
            if (cabinet.getLinkedDoorType() != null) {
                dto.setLinkedDoorTypeId(cabinet.getLinkedDoorType().getId());
                dto.setLinkedDoorTypeName(cabinet.getLinkedDoorType().getName());
            }

            // Set material, lighting, and accessories fields
            dto.setMaterialId(cabinet.getMaterialId());
            dto.setMaterialRate(cabinet.getMaterialRate());
            dto.setMaterialCalculationType(cabinet.getMaterialCalculationType());
            if (cabinet.getMaterialId() != null) {
                materialRepository.findById(cabinet.getMaterialId()).ifPresent(m -> dto.setMaterialName(m.getName()));
            }
            dto.setLightingCost(cabinet.getLightingCost());
            dto.setPowderCoating(cabinet.getPowderCoating());
            dto.setPowderCoatingCost(cabinet.getPowderCoatingCost());
            dto.setPowderCoatingRatePerSqft(cabinet.getCabinetType() != null
                    ? cabinet.getCabinetType().getPowderCoatingRatePerSqft() : null);
            dto.setAccessoriesCost(cabinet.getAccessoriesCost());

            // Set inner panel fields
            dto.setInnerPanelTypeId(cabinet.getInnerPanelTypeId());
            dto.setInnerPanelRate(cabinet.getInnerPanelRate());
            dto.setInnerPanelMultiplier(cabinet.getInnerPanelMultiplier());
            dto.setInnerPanelQuantity(cabinet.getInnerPanelQuantity());
            dto.setInnerPanelCost(cabinet.getInnerPanelCost());
            if (cabinet.getInnerPanelTypeId() != null) {
                innerPanelTypeRepository.findById(cabinet.getInnerPanelTypeId()).ifPresent(ip -> dto.setInnerPanelTypeName(ip.getName()));
            }

            // Set kitchen ID if associated
            if (cabinet.getKitchen() != null) {
                dto.setKitchenId(cabinet.getKitchen().getId());
            }

            // Set elevation fields
            dto.setElevationId(cabinet.getElevationId());
            dto.setElevationName(cabinet.getElevationName());

            return dto;
        }).toList();
    }

    private List<QuotationDoorDto> loadDoors(Long quotationId, String userRole) {
        List<QuotationDoor> doors = doorRepository.findByQuotationId(quotationId);
        return doors.stream().map(door -> {
            QuotationDoorDto dto = new QuotationDoorDto();
            dto.setId(door.getId());
            dto.setQuantity(door.getQuantity());
            dto.setWidthMm(door.getWidthMm());
            dto.setHeightMm(door.getHeightMm());
            dto.setCalculatedSqft(door.getCalculatedSqft());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(door.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, door.getUnitPrice(),
                    door.getCalculatedSqft() != null ? door.getCalculatedSqft() : BigDecimal.ONE,
                    quantityOf(door.getQuantity()), door.getQuotation() == null ? null : door.getQuotation().getDoorsMarginPercentage());
            dto.setTotalPrice(door.getTotalPrice());
            dto.setDoorFinish(door.getDoorFinish());
            dto.setDoorStyle(door.getDoorStyle());
            dto.setDescription(door.getDescription());

            if (door.getCustomDimensions() != null) {
                dto.setCustomDimensions("true".equals(door.getCustomDimensions()));
            }

            // Margin only for those allowed to see margins
            if (PricingView.seesMargins(userRole)) {
                BigDecimal baseAmount;
                if (door.getCalculatedSqft() != null) {
                    baseAmount = door.getUnitPrice().multiply(door.getCalculatedSqft()).multiply(BigDecimal.valueOf(door.getQuantity()));
                } else {
                    baseAmount = door.getUnitPrice().multiply(BigDecimal.valueOf(door.getQuantity()));
                }

                BigDecimal marginAmount = pricingService.calculateMarginAmount(baseAmount, door.getQuotation().getMarginPercentage());
                BigDecimal taxAmount = pricingService.calculateTaxAmount(baseAmount.add(marginAmount), door.getQuotation().getTaxPercentage());

                dto.setMarginAmount(marginAmount);
                dto.setTaxAmount(taxAmount);
            }

            // CRITICAL: Map door type data for proper name display
            DoorType doorType = door.getDoorType();
            if (doorType != null) {
                dto.setDoorTypeId(doorType.getId());
                dto.setDoorTypeName(doorType.getName()); // THIS IS KEY FOR PDF NAME DISPLAY
            }

            // Set kitchen ID if associated
            if (door.getKitchen() != null) {
                dto.setKitchenId(door.getKitchen().getId());
            }

            // Set elevation fields
            dto.setElevationId(door.getElevationId());
            dto.setElevationName(door.getElevationName());

            return dto;
        }).toList();
    }

    private List<QuotationLightingDto> loadLighting(Long quotationId, String userRole) {
        List<QuotationLighting> lightingList = lightingRepository.findByQuotationId(quotationId);
        return lightingList.stream().map(lighting -> {
            QuotationLightingDto dto = new QuotationLightingDto();
            dto.setId(lighting.getId());
            dto.setItemType(lighting.getItemType().name());
            dto.setItemId(lighting.getItemId());
            dto.setItemName(lighting.getItemName()); // THIS IS KEY FOR PDF NAME DISPLAY
            dto.setQuantity(lighting.getQuantity());
            dto.setUnit(lighting.getUnit());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(lighting.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, lighting.getUnitPrice(), BigDecimal.ONE,
                    lighting.getQuantity(), lighting.getQuotation() == null ? null : lighting.getQuotation().getLightingMarginPercentage());
            dto.setTotalPrice(lighting.getTotalPrice());
            dto.setSpecifications(lighting.getSpecifications());
            dto.setDescription(lighting.getDescription());
            dto.setWattage(lighting.getWattage());
            dto.setProfileType(lighting.getProfileType());
            dto.setSensorType(lighting.getSensorType());
            dto.setConnectorType(lighting.getConnectorType());

            // Margin only for those allowed to see margins
            if (PricingView.seesMargins(userRole)) {
                BigDecimal baseAmount = lighting.getUnitPrice().multiply(lighting.getQuantity());
                BigDecimal marginAmount = pricingService.calculateMarginAmount(baseAmount, lighting.getQuotation().getMarginPercentage());
                BigDecimal taxAmount = pricingService.calculateTaxAmount(baseAmount.add(marginAmount), lighting.getQuotation().getTaxPercentage());

                dto.setMarginAmount(marginAmount);
                dto.setTaxAmount(taxAmount);
            }

            // Set kitchen ID if associated
            if (lighting.getKitchen() != null) {
                dto.setKitchenId(lighting.getKitchen().getId());
            }

            return dto;
        }).toList();
    }

    private List<QuotationOtherExpenseDto> loadOtherExpenses(Long quotationId) {
        List<QuotationOtherExpense> expenses = otherExpenseRepository.findByQuotationIdAndKitchenIsNull(quotationId);
        return expenses.stream().map(expense -> {
            QuotationOtherExpenseDto dto = new QuotationOtherExpenseDto();
            dto.setId(expense.getId());
            dto.setName(expense.getName());
            dto.setAmount(expense.getAmount());
            dto.setIsDefault(expense.getIsDefault());
            return dto;
        }).toList();
    }

    private List<QuotationOtherExpenseDto> loadOtherExpensesForKitchen(Long kitchenId) {
        List<QuotationOtherExpense> expenses = otherExpenseRepository.findByKitchenId(kitchenId);
        return expenses.stream().map(expense -> {
            QuotationOtherExpenseDto dto = new QuotationOtherExpenseDto();
            dto.setId(expense.getId());
            dto.setName(expense.getName());
            dto.setAmount(expense.getAmount());
            dto.setIsDefault(expense.getIsDefault());
            return dto;
        }).toList();
    }

    // Helper methods to load products for a specific kitchen
    private List<QuotationAccessoryDto> loadAccessoriesForKitchen(Long kitchenId, String userRole) {
        System.out.println("loadAccessoriesForKitchen called with kitchenId: " + kitchenId);
        List<QuotationAccessory> accessories = accessoryRepository.findByKitchenId(kitchenId);
        System.out.println("Found " + (accessories != null ? accessories.size() : 0) + " accessories in database for kitchenId: " + kitchenId);
        return accessories.stream().map(quotationAccessory -> {
            QuotationAccessoryDto dto = new QuotationAccessoryDto();
            dto.setId(quotationAccessory.getId());
            dto.setQuantity(quotationAccessory.getQuantity());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(quotationAccessory.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, quotationAccessory.getUnitPrice(), BigDecimal.ONE,
                    quantityOf(quotationAccessory.getQuantity()), quotationAccessory.getQuotation() == null ? null : quotationAccessory.getQuotation().getAccessoriesMarginPercentage());
            dto.setTotalPrice(quotationAccessory.getTotalPrice());
            dto.setDescription(quotationAccessory.getDescription());
            dto.setCustomItem(quotationAccessory.getCustomItem());
            dto.setCustomItemName(quotationAccessory.getCustomItemName());
            dto.setKitchenId(kitchenId);

            Accessory accessory = quotationAccessory.getAccessory();
            if (accessory != null) {
                dto.setAccessoryId(accessory.getId());
                dto.setAccessoryName(accessory.getName());

                // Brand and category info
                if (accessory.getBrand() != null) {
                    dto.setBrandName(accessory.getBrand().getName());
                }
                if (accessory.getCategory() != null) {
                    dto.setCategoryName(accessory.getCategory().getName());
                }
            } else if (quotationAccessory.getCustomItem() != null && quotationAccessory.getCustomItem()) {
                dto.setAccessoryName(quotationAccessory.getCustomItemName());
            }

            // Set elevation fields
            dto.setElevationId(quotationAccessory.getElevationId());
            dto.setElevationName(quotationAccessory.getElevationName());

            return dto;
        }).toList();
    }

    private List<QuotationCabinetDto> loadCabinetsForKitchen(Long kitchenId, String userRole) {
        System.out.println("loadCabinetsForKitchen called with kitchenId: " + kitchenId);
        List<QuotationCabinet> cabinets = cabinetRepository.findByKitchenId(kitchenId);
        System.out.println("Found " + (cabinets != null ? cabinets.size() : 0) + " cabinets in database for kitchenId: " + kitchenId);
        return cabinets.stream().map(cabinet -> {
            QuotationCabinetDto dto = new QuotationCabinetDto();
            dto.setId(cabinet.getId());
            dto.setQuantity(cabinet.getQuantity());
            dto.setWidthMm(cabinet.getWidthMm());
            dto.setHeightMm(cabinet.getHeightMm());
            dto.setDepthMm(cabinet.getDepthMm());
            dto.setCalculatedSqft(cabinet.getCalculatedSqft());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(cabinet.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, cabinet.getUnitPrice(), BigDecimal.ONE,
                    quantityOf(cabinet.getQuantity()), cabinet.getQuotation() == null ? null : cabinet.getQuotation().getCabinetsMarginPercentage());
            dto.setTotalPrice(cabinet.getTotalPrice());
            dto.setKitchenId(kitchenId);

            if (cabinet.getCustomDimensions() != null) {
                dto.setCustomDimensions("true".equals(cabinet.getCustomDimensions()));
            }

            CabinetType cabinetType = cabinet.getCabinetType();
            if (cabinetType != null) {
                dto.setCabinetTypeId(cabinetType.getId());
                dto.setCabinetTypeName(cabinetType.getName());
            }

            // Map linked door type for PDF display
            if (cabinet.getLinkedDoorType() != null) {
                dto.setLinkedDoorTypeId(cabinet.getLinkedDoorType().getId());
                dto.setLinkedDoorTypeName(cabinet.getLinkedDoorType().getName());
            }

            // Set material, lighting, and accessories fields
            dto.setMaterialId(cabinet.getMaterialId());
            dto.setMaterialRate(cabinet.getMaterialRate());
            dto.setMaterialCalculationType(cabinet.getMaterialCalculationType());
            if (cabinet.getMaterialId() != null) {
                materialRepository.findById(cabinet.getMaterialId()).ifPresent(m -> dto.setMaterialName(m.getName()));
            }
            dto.setLightingCost(cabinet.getLightingCost());
            dto.setPowderCoating(cabinet.getPowderCoating());
            dto.setPowderCoatingCost(cabinet.getPowderCoatingCost());
            dto.setPowderCoatingRatePerSqft(cabinet.getCabinetType() != null
                    ? cabinet.getCabinetType().getPowderCoatingRatePerSqft() : null);
            dto.setAccessoriesCost(cabinet.getAccessoriesCost());

            // Set inner panel fields
            dto.setInnerPanelTypeId(cabinet.getInnerPanelTypeId());
            dto.setInnerPanelRate(cabinet.getInnerPanelRate());
            dto.setInnerPanelMultiplier(cabinet.getInnerPanelMultiplier());
            dto.setInnerPanelQuantity(cabinet.getInnerPanelQuantity());
            dto.setInnerPanelCost(cabinet.getInnerPanelCost());
            if (cabinet.getInnerPanelTypeId() != null) {
                innerPanelTypeRepository.findById(cabinet.getInnerPanelTypeId()).ifPresent(ip -> dto.setInnerPanelTypeName(ip.getName()));
            }

            // Set elevation fields
            dto.setElevationId(cabinet.getElevationId());
            dto.setElevationName(cabinet.getElevationName());

            return dto;
        }).toList();
    }

    private List<QuotationDoorDto> loadDoorsForKitchen(Long kitchenId, String userRole) {
        System.out.println("loadDoorsForKitchen called with kitchenId: " + kitchenId);
        List<QuotationDoor> doors = doorRepository.findByKitchenId(kitchenId);
        System.out.println("Found " + (doors != null ? doors.size() : 0) + " doors in database for kitchenId: " + kitchenId);
        return doors.stream().map(door -> {
            QuotationDoorDto dto = new QuotationDoorDto();
            dto.setId(door.getId());
            dto.setQuantity(door.getQuantity());
            dto.setWidthMm(door.getWidthMm());
            dto.setHeightMm(door.getHeightMm());
            dto.setCalculatedSqft(door.getCalculatedSqft());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(door.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, door.getUnitPrice(),
                    door.getCalculatedSqft() != null ? door.getCalculatedSqft() : BigDecimal.ONE,
                    quantityOf(door.getQuantity()), door.getQuotation() == null ? null : door.getQuotation().getDoorsMarginPercentage());
            dto.setTotalPrice(door.getTotalPrice());
            dto.setDoorFinish(door.getDoorFinish());
            dto.setDoorStyle(door.getDoorStyle());
            dto.setDescription(door.getDescription());
            dto.setKitchenId(kitchenId);

            if (door.getCustomDimensions() != null) {
                dto.setCustomDimensions("true".equals(door.getCustomDimensions()));
            }

            DoorType doorType = door.getDoorType();
            if (doorType != null) {
                dto.setDoorTypeId(doorType.getId());
                dto.setDoorTypeName(doorType.getName());
            }

            // Set elevation fields
            dto.setElevationId(door.getElevationId());
            dto.setElevationName(door.getElevationName());

            return dto;
        }).toList();
    }

    private List<QuotationLightingDto> loadLightingForKitchen(Long kitchenId, String userRole) {
        System.out.println("loadLightingForKitchen called with kitchenId: " + kitchenId);
        List<QuotationLighting> lightingList = lightingRepository.findByKitchenId(kitchenId);
        System.out.println("Found " + (lightingList != null ? lightingList.size() : 0) + " lighting items in database for kitchenId: " + kitchenId);
        return lightingList.stream().map(lighting -> {
            QuotationLightingDto dto = new QuotationLightingDto();
            dto.setId(lighting.getId());
            dto.setItemType(lighting.getItemType().name());
            dto.setItemId(lighting.getItemId());
            dto.setItemName(lighting.getItemName());
            dto.setQuantity(lighting.getQuantity());
            dto.setUnit(lighting.getUnit());
            if (PricingView.seesRates(userRole)) dto.setUnitPrice(lighting.getUnitPrice());
            withMargin(dto::setRateWithMargin, dto::setAmountWithMargin, lighting.getUnitPrice(), BigDecimal.ONE,
                    lighting.getQuantity(), lighting.getQuotation() == null ? null : lighting.getQuotation().getLightingMarginPercentage());
            dto.setTotalPrice(lighting.getTotalPrice());
            dto.setSpecifications(lighting.getSpecifications());
            dto.setDescription(lighting.getDescription());
            dto.setWattage(lighting.getWattage());
            dto.setProfileType(lighting.getProfileType());
            dto.setSensorType(lighting.getSensorType());
            dto.setConnectorType(lighting.getConnectorType());
            dto.setKitchenId(kitchenId);

            return dto;
        }).toList();
    }

    // Signature Integration Methods
    @Override
    public ApiResponse<String> linkSignedDocument(Long quotationId, SignedDocument signedDocument) {
        Quotation quotation = quotationRepository.findById(quotationId).orElse(null);
        if (quotation == null) {
            return ApiResponse.error("Quotation not found");
        }

        quotation.setSignedDocument(signedDocument);
        quotationRepository.save(quotation);

        return ApiResponse.success("Signed document linked to quotation successfully");
    }

    @Override
    public ApiResponse<String> updateQuotationAfterSignature(Long quotationId, Long signedDocumentId, LocalDateTime signedAt) {
        Quotation quotation = quotationRepository.findById(quotationId).orElse(null);
        if (quotation == null) {
            return ApiResponse.error("Quotation not found");
        }

        // Update quotation with signature information
        quotation.setQuotationSignedAt(signedAt);

        // Automatically approve the quotation when signed
        if (quotation.getStatus() != Quotation.QuotationStatus.APPROVED) {
            quotation.setStatus(Quotation.QuotationStatus.APPROVED);
            quotation.setApprovedAt(LocalDate.now());
            quotation.setApprovedBy("Customer (Digital Signature)");
        }

        quotationRepository.save(quotation);

        return ApiResponse.success("Quotation updated successfully after signature");
    }
}