package com.fleetmanagement.kitchencrmbackend.modules.ticket.entity;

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

/** The newest timeline entry a person has seen on a ticket: entries by others after it are new to them. */
@Entity
@Table(name = "ticket_reads")
@Getter
@Setter
@NoArgsConstructor
public class TicketRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "last_entry_id", nullable = false)
    private Long lastEntryId;

    @Column(name = "seen_at", nullable = false)
    private LocalDateTime seenAt;
}
