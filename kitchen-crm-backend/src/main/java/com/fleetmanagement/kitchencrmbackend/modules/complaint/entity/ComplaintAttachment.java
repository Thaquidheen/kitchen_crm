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

/** A screenshot or a voice message on one timeline entry. Lists read it through
 * {@code ComplaintAttachmentRepository.Meta}, without the bytes. */
@Entity
@Table(name = "service_complaint_attachments")
@Getter
@Setter
@NoArgsConstructor
public class ComplaintAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "complaint_id", nullable = false)
    private Long complaintId;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @Column(name = "kind", nullable = false, length = 8)
    private String kind;

    @Column(name = "content_type", nullable = false, length = 40)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private Integer sizeBytes;

    @Column(name = "seconds")
    private Integer seconds;

    @Column(name = "data", nullable = false, columnDefinition = "MEDIUMBLOB")
    private byte[] data;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
