package com.fleetmanagement.kitchencrmbackend.modules.customer.entity;

import com.fleetmanagement.kitchencrmbackend.modules.quotation.entity.Quotation;
import com.fleetmanagement.kitchencrmbackend.modules.auth.entity.User;
import com.fleetmanagement.kitchencrmbackend.shared.audit.Auditable;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "design_phase")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DesignPhase extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quotation_id")
    private Quotation quotation;

    @Column(name = "plan", columnDefinition = "TEXT")
    private String plan;

    @Column(name = "design", columnDefinition = "TEXT")
    private String design;

    @Column(name = "design_requirements", columnDefinition = "TEXT")
    private String designRequirements;

    @Column(name = "submitted_to_client")
    private Boolean submittedToClient = false;

    @Column(name = "submission_date")
    private LocalDateTime submissionDate;

    @Column(name = "client_feedback", columnDefinition = "TEXT")
    private String clientFeedback;

    @Column(name = "feedback_date")
    private LocalDateTime feedbackDate;

    @Column(name = "meeting_scheduled")
    private LocalDateTime meetingScheduled;

    @Column(name = "meeting_completed")
    private Boolean meetingCompleted = false;

    @Column(name = "meeting_notes", columnDefinition = "TEXT")
    private String meetingNotes;

    @Column(name = "design_amount_frozen")
    private Boolean designAmountFrozen = false;

    @Column(name = "frozen_amount", precision = 12, scale = 2)
    private BigDecimal frozenAmount;

    @Column(name = "client_group_created")
    private Boolean clientGroupCreated = false;

    @Column(name = "whatsapp_group_link")
    private String whatsappGroupLink;

    @Enumerated(EnumType.STRING)
    @Column(name = "design_status")
    private DesignStatus designStatus = DesignStatus.PLANNING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_assigned_id")
    private User staffAssigned;

    @Column(name = "design_completion_percentage")
    private Integer designCompletionPercentage = 0;

    @Column(name = "revision_count")
    private Integer revisionCount = 0;

    @Column(name = "client_approval_date")
    private LocalDateTime clientApprovalDate;

    @Column(name = "design_files_path")
    private String designFilesPath;

    // ---- Design job scheduling + notification stamps (V153) ----

    /** Order in the designer's queue; 1 = do first. */
    @Column(name = "queue_position")
    private Integer queuePosition;

    @Column(name = "due_date")
    private LocalDate dueDate;

    /** LOW | MEDIUM | HIGH | URGENT (null = MEDIUM). */
    @Column(name = "priority", length = 20)
    private String priority;

    @Column(name = "assigned_at")
    private LocalDateTime assignedAt;

    @Column(name = "assigned_by_user_id")
    private Long assignedByUserId;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    /** When the designer marked the design complete. */
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** Admin has seen the completion; null on a completed job = news in the admin bell. */
    @Column(name = "completion_seen_at")
    private LocalDateTime completionSeenAt;

    /** Designer has seen the assignment / latest admin change; null = news in the designer bell. */
    @Column(name = "designer_seen_at")
    private LocalDateTime designerSeenAt;

    /** When the admin last read the designer's notes. */
    @Column(name = "admin_notes_seen_at")
    private LocalDateTime adminNotesSeenAt;

    /** When the designer last read the admin's notes. */
    @Column(name = "designer_notes_seen_at")
    private LocalDateTime designerNotesSeenAt;

    /** Version in work, or the last one approved (V155). Null on designs older than that = 1. */
    @Column(name = "current_version")
    private Integer currentVersion;

    /**
     * KITCHEN or WARDROBE (V175): a customer with both has a design for each. Null only on a design
     * the previous jar created during a rollback; it then counts as the customer's first type.
     */
    @Column(name = "project_type", length = 16)
    private String projectType;

    public enum DesignStatus {
        PLANNING,                    // Initial planning phase
        IN_PROGRESS,                 // Design work in progress
        PENDING_SUPERADMIN_APPROVAL,  // Staff submitted for superadmin approval
        APPROVED_BY_ADMIN,           // Superadmin approved the design
        SUBMITTED,                   // Submitted to client for review
        FEEDBACK_RECEIVED,           // Client feedback received
        REVISION_REQUIRED,           // Revisions needed
        APPROVED,                    // Client approved design
        FROZEN,                      // Design frozen, ready for production
        CANCELLED                    // Design cancelled
    }

    // Helper method to check if design can be frozen
    @Transient
    public boolean canFreezeDesign() {
        return designStatus == DesignStatus.APPROVED &&
                clientApprovalDate != null &&
                !designAmountFrozen;
    }

    // Helper method to calculate overall progress
    @Transient
    public Integer getOverallProgress() {
        int progress = 0;

        if (plan != null && !plan.trim().isEmpty()) progress += 15;
        if (design != null && !design.trim().isEmpty()) progress += 20;
        if (submittedToClient != null && submittedToClient) progress += 20;
        if (clientFeedback != null && !clientFeedback.trim().isEmpty()) progress += 15;
        if (designStatus == DesignStatus.APPROVED) progress += 20;
        if (designAmountFrozen != null && designAmountFrozen) progress += 10;

        return Math.min(progress, 100);
    }
}