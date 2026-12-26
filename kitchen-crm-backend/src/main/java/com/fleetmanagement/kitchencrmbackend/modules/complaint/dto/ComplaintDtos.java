package com.fleetmanagement.kitchencrmbackend.modules.complaint.dto;

import java.time.LocalDateTime;
import java.util.List;

/** What the Service screens receive. Plain records: nothing here is written back. */
public final class ComplaintDtos {

    private ComplaintDtos() {
    }

    /** A row of the list, with the customer's name, phone and place so staff can call back from it. */
    public record Row(Long id, Long customerId, String customerName, String customerPhone, String customerPlace,
                      String projectType, String category, String title, String reportedVia, String status,
                      String registeredByName, LocalDateTime createdAt, LocalDateTime lastActivityAt,
                      String lastActivityByName, LocalDateTime resolvedAt, int notes) {
    }

    /** The list, with how many are in each status (of the same customer when the list is one customer's). */
    public record ListPage(List<Row> rows, int open, int inProgress, int resolved, boolean canEdit) {
    }

    public record Attachment(Long id, String kind, String contentType, Integer sizeBytes, Integer seconds) {
    }

    public record Entry(Long id, String action, String fromStatus, String toStatus, String body,
                        Long authorId, String authorName, LocalDateTime createdAt, List<Attachment> attachments) {
    }

    /** One complaint with its whole timeline. {@code actions}: what this person may do now. */
    public record Detail(Long id, Long customerId, String customerName, String customerPhone, String customerPlace,
                         List<String> customerProjectTypes, String projectType, String category, String title,
                         String reportedVia, String status, Long registeredById, String registeredByName,
                         LocalDateTime createdAt, LocalDateTime lastActivityAt, LocalDateTime resolvedAt,
                         String resolvedByName, boolean canEdit, boolean canDelete, List<String> actions,
                         List<Entry> entries) {
    }

    /** A file as it came in, read before anything is written. */
    public record Upload(String kind, String contentType, byte[] data, Integer seconds) {
    }
}
