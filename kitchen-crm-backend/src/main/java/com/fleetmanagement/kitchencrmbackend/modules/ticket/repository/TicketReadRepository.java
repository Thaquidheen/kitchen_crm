package com.fleetmanagement.kitchencrmbackend.modules.ticket.repository;

import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.TicketRead;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

import java.util.List;
import java.util.Optional;

public interface TicketReadRepository extends JpaRepository<TicketRead, Long> {

    Optional<TicketRead> findByTicketIdAndUserId(Long ticketId, Long userId);

    List<TicketRead> findByUserId(Long userId);

    /**
     * Seen up to this entry. One statement, so two tabs opening the same ticket at once still leave
     * one row; what was seen never moves back.
     */
    @Modifying
    @Query(value = "INSERT INTO ticket_reads (ticket_id, user_id, last_entry_id, seen_at) "
            + "VALUES (:ticketId, :userId, :entryId, :at) "
            + "ON DUPLICATE KEY UPDATE last_entry_id = GREATEST(last_entry_id, :entryId), seen_at = :at",
            nativeQuery = true)
    int markSeen(@Param("ticketId") Long ticketId, @Param("userId") Long userId, @Param("entryId") Long entryId,
                 @Param("at") LocalDateTime at);
}
