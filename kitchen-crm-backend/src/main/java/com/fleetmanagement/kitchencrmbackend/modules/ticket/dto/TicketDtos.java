package com.fleetmanagement.kitchencrmbackend.modules.ticket.dto;

import java.time.LocalDateTime;
import java.util.List;

/** What the Tickets screens receive. Plain records: nothing here is written back. */
public final class TicketDtos {

    private TicketDtos() {
    }

    /** A row of the list. {@code unread}: something happened after this person last opened it. */
    public record Row(Long id, String kind, String title, String priority, String status, String closedHow,
                      Long raisedById, String raisedByName, LocalDateTime createdAt,
                      LocalDateTime lastActivityAt, String lastActivityByName, int notes, boolean unread) {
    }

    public record Attachment(Long id, String kind, String contentType, Integer sizeBytes, Integer seconds) {
    }

    public record Entry(Long id, String action, String fromStatus, String toStatus, String body,
                        Long authorId, String authorName, LocalDateTime createdAt, List<Attachment> attachments) {
    }

    /**
     * One ticket with its whole timeline. {@code actions} are what this person may do now (the
     * server decides; the screen only shows them). {@code mine}: they raised it.
     */
    public record Detail(Long id, String kind, String title, String page, String priority, String status,
                         String closedHow, LocalDateTime closedAt, Long raisedById, String raisedByName,
                         LocalDateTime createdAt, LocalDateTime lastActivityAt, boolean mine, boolean admin,
                         List<String> actions, List<Entry> entries) {
    }

    /** The list, with what this person may see. */
    public record ListPage(boolean admin, boolean all, List<Row> rows) {
    }

    /** One line in the bell: a ticket with something new for this person. */
    public record FeedItem(Long id, String kind, String title, String status, String lastAction,
                           String byName, LocalDateTime at, boolean mine) {
    }

    public record Feed(int count, List<FeedItem> items) {
    }

    /** A file as it came in, read before anything is written. */
    public record Upload(String kind, String contentType, byte[] data, Integer seconds) {
    }
}
