package com.fleetmanagement.kitchencrmbackend.modules.design.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import com.fleetmanagement.kitchencrmbackend.modules.design.dto.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Design jobs: one per customer (design_phase), assigned to a Designer-type staff member, ordered in
 * that designer's queue by an admin, with a note thread and file uploads. A designer sees only their
 * own jobs; admins see everything.
 *
 * A design moves the customer through the pipeline: approving it sends a customer in Design on to
 * Quotation Stage, and a redesign of an approved design opens its next version and brings the
 * customer back into Design. Quotation Stage needs an approved design — made here, or uploaded as
 * an already existing one.
 */
public interface DesignJobService {

    DesignMeDto me(Long userId, boolean superAdmin);

    /**
     * Staff whose type is Admin staff coordinate designs next to the admins: they see every
     * design, assign designers and attach plan documents. Everything else stays with admins.
     */
    boolean isCoordinator(Long userId);

    ApiResponse<List<DesignJobDto>> list(Long callerId, boolean admin, boolean coordinator, Long designerId,
                                         boolean includeClosed);

    ApiResponse<DesignJobDto> get(Long jobId, Long callerId, boolean admin, boolean coordinator);

    /**
     * The id of the job's customer, for whoever may open the job (the same rule as {@link #get}):
     * the admin, Admin staff who coordinate designs, and the designer it is given to. Anyone else
     * is told "Design job not found", as by get. Used to show the designer the customer's
     * requirement sheet.
     */
    ApiResponse<Long> customerOfJob(Long jobId, Long callerId, boolean admin, boolean coordinator);

    /** Summary of a customer's design job (no notes/files) — readable by any signed-in staff. Their first design (Kitchen first). */
    ApiResponse<DesignJobDto> getForCustomer(Long customerId);

    /** All of a customer's designs, one per project type they have a design for, Kitchen first (no conversation). */
    ApiResponse<List<DesignJobDto>> getAllForCustomer(Long customerId);

    /** What the admin chose for one of the customer's designs when moving them into Design Stage. */
    record DesignChoice(Long designerId, LocalDate dueDate, String priority) {
    }

    ApiResponse<List<Map<String, Object>>> unassignedCustomers();

    /**
     * Called by the customer status change when moving to Design. Validates first and writes only
     * when valid; returns an error message for the caller to surface, or null on success.
     *
     * <p>Choosing the designer is for the admin ({@code canAssign}). For anyone else the designer
     * arguments are ignored: the customer moves without one and waits under "To assign" on the
     * Designs board.
     */
    String ensureAssignedForDesignStage(Customer customer, Long designerId, LocalDate dueDate, String priority,
                                        String brief, Long byUserId, boolean canAssign);

    /**
     * The same for a customer with a design per project type: {@code choices} holds what was chosen
     * per type (KITCHEN / WARDROBE). A type left out keeps the design it has (approved, or with its
     * designer); every design that still needs a designer must get one. Everything is validated
     * before anything is written.
     */
    String ensureAssignedForDesignStage(Customer customer, Map<String, DesignChoice> choices, String brief,
                                        Long byUserId, boolean canAssign);

    /**
     * Called by the customer status change when moving to Quotation Stage: null when the customer
     * has an approved design, otherwise the message telling the user what is missing.
     */
    String requireDesignForQuotationStage(Customer customer);

    /** Who has the customer's open design (being made), or null: no design, approved, cancelled, or nobody on it yet. */
    String openDesignWith(Long customerId);

    /** The customer's design waits for a designer: none yet, cancelled, or open with nobody on it. */
    boolean waitingForDesigner(Long customerId);

    /** The admin moved the customer out of Design Stage while the design was being made: it is cancelled. */
    boolean cancelOpenDesign(Long customerId);

    /**
     * A request to move the customer back to Design Stage was approved: an approved design continues
     * as its next version, with no designer yet, so it waits under To assign for the admin to choose.
     */
    void reopenForRequest(Customer customer, String brief, Long byUserId);

    /** The same for the chosen designs only (KITCHEN / WARDROBE); null or empty reopens every one. */
    void reopenForRequest(Customer customer, String brief, Long byUserId, java.util.Collection<String> types);

    /**
     * Which designs a request back to Design Stage would reopen, or an error: a type the customer does
     * not have, or (for a customer with both) none chosen.
     */
    String checkReopenTypes(Customer customer, java.util.Collection<String> types);

    /**
     * The customer's project types were saved. A type they no longer have: its designs become the
     * remaining type when that is their only one and it has no design yet (a correction, such as
     * Kitchen to Wardrobe); otherwise an open design of it is cancelled (it leaves the designer's
     * queue). Nothing happens when the types did not change.
     */
    void projectTypesChanged(Customer customer, String previousProjectTypes);

    /** The admin corrects which project type a design is for (KITCHEN / WARDROBE). */
    ApiResponse<DesignJobDto> setProjectType(Long jobId, String projectType);

    /** Customers at Quotation Stage or later with their design, or none when it was never uploaded. */
    ApiResponse<List<DesignLibraryRowDto>> library();

    ApiResponse<DesignJobDto> assign(DesignAssignRequest request, Long adminId);

    /** Opens the next version of an approved design and brings the customer back into Design. */
    ApiResponse<DesignJobDto> requestRedesign(Long jobId, DesignRedesignRequest request, Long adminId, String adminName);

    ApiResponse<DesignJobDto> update(Long jobId, DesignJobUpdateRequest request, Long adminId);

    ApiResponse<List<DesignJobDto>> reorder(DesignReorderRequest request);

    ApiResponse<DesignJobDto> start(Long jobId, Long callerId);

    ApiResponse<DesignJobDto> complete(Long jobId, String message, Long callerId, String callerName);

    ApiResponse<DesignJobDto> review(Long jobId, DesignReviewRequest request, Long adminId, String adminName);

    ApiResponse<DesignJobDto> addNote(Long jobId, String message, Long callerId, String callerName, boolean admin);

    ApiResponse<DesignJobDto> markSeen(Long jobId, Long callerId, boolean admin);

    /**
     * A design file for the version in work: from its designer, the admin, or admin staff
     * ({@code coordinator}) while the designer has not handed it in for approval.
     */
    ApiResponse<DesignJobDto> uploadFile(Long jobId, MultipartFile file, String description, Long callerId,
                                         String callerName, boolean admin, boolean coordinator);

    /** Plan documents the admin hands to the designer; kept apart from the design files. */
    ApiResponse<DesignJobDto> uploadPlanDocuments(Long jobId, MultipartFile[] files, String callerName, boolean admin);

    /**
     * Plan documents for a customer's design, whether or not anybody has been given it yet. A
     * customer in Design Stage with no design gets one without a designer to hold them: they stay
     * under "To assign", and the designer who is chosen later finds the documents there.
     */
    ApiResponse<DesignJobDto> uploadCustomerPlanDocuments(Long customerId, MultipartFile[] files, Long callerId,
                                                          String callerName, boolean admin);

    /** The same for one of the customer's designs (KITCHEN / WARDROBE; may be left out when they have one). */
    ApiResponse<DesignJobDto> uploadCustomerPlanDocuments(Long customerId, String projectType, MultipartFile[] files,
                                                          Long callerId, String callerName, boolean admin);

    /**
     * Plan documents: the admin and admin staff. Design files of the version in work: the admin,
     * its designer, and admin staff for a file they uploaded themselves.
     */
    ApiResponse<DesignJobDto> deleteFile(Long jobId, Long fileId, Long callerId, String callerName, boolean admin,
                                         boolean coordinator);

    /**
     * Saves an already existing design — one or more PDFs, images or CAD drawings — as the
     * customer's approved design (a new version when one is already approved) and, when asked,
     * moves the customer to Quotation Stage with the note.
     *
     * <p>A design a designer is working on can be settled this way by the admin, and by admin
     * staff ({@code coordinator}) until the designer has handed it in for approval.
     */
    ApiResponse<DesignJobDto> uploadCustomerDesign(Long customerId, MultipartFile[] files, String note,
                                                   boolean moveToQuotation, Long callerId, String callerName,
                                                   boolean admin, boolean coordinator);

    /**
     * The same for one of the customer's designs (KITCHEN / WARDROBE; may be left out when they have
     * one). A customer with both moves to Quotation Stage only once both designs are approved.
     */
    ApiResponse<DesignJobDto> uploadCustomerDesign(Long customerId, String projectType, MultipartFile[] files,
                                                   String note, boolean moveToQuotation, Long callerId,
                                                   String callerName, boolean admin, boolean coordinator);

    ApiResponse<List<DesignerSummaryDto>> designers();

    ApiResponse<DesignerSummaryDto> setDesignerStatus(Long userId, String status);

    /** Designer bell: {count, jobs[]}. */
    ApiResponse<Map<String, Object>> myFeed(Long designerId);

    /** Admin bell: {count, jobs[]}. */
    ApiResponse<Map<String, Object>> attention();

    ApiResponse<Integer> markAllMineSeen(Long designerId);
}
