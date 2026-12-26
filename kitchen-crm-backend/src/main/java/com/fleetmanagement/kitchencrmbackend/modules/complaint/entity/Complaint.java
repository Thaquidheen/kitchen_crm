package com.fleetmanagement.kitchencrmbackend.modules.complaint.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** A customer complaint after sales, registered by a staff member when the customer calls (V178). */
@Entity
@Table(name = "service_complaints")
@Getter
@Setter
@NoArgsConstructor
public class Complaint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "project_type", length = 16)
    private String projectType;

    @Column(name = "category", nullable = false, length = 24)
    private String category;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "reported_via", nullable = false, length = 16)
    private String reportedVia;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "registered_by", nullable = false)
    private Long registeredBy;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "last_activity_at", nullable = false)
    private LocalDateTime lastActivityAt;

    @Column(name = "last_activity_by", nullable = false)
    private Long lastActivityBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
