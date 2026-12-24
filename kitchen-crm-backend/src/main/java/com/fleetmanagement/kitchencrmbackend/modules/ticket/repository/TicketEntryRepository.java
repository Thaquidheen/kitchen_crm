package com.fleetmanagement.kitchencrmbackend.modules.ticket.repository;

import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.TicketEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

import java.util.List;

public interface TicketEntryRepository extends JpaRepository<TicketEntry, Long> {

    List<TicketEntry> findByTicketIdOrderByIdAsc(Long ticketId);

    /** [ticket id, number of entries] for each of these tickets. */
    @Query("SELECT e.ticketId, COUNT(e) FROM TicketEntry e WHERE e.ticketId IN :ids GROUP BY e.ticketId")
    List<Object[]> countByTicket(@Param("ids") Collection<Long> ids);

    /** [ticket id, id of its newest entry written by someone other than this person]. */
    @Query("SELECT e.ticketId, MAX(e.id) FROM TicketEntry e WHERE e.ticketId IN :ids AND e.authorId <> :me "
            + "GROUP BY e.ticketId")
    List<Object[]> newestByOthers(@Param("ids") Collection<Long> ids, @Param("me") Long me);

    /** The newest entry of a ticket, or null when it has none. */
    @Query("SELECT MAX(e.id) FROM TicketEntry e WHERE e.ticketId = :ticketId")
    Long newestId(@Param("ticketId") Long ticketId);

    /** [ticket id, action of its newest entry] for each of these tickets. */
    @Query("SELECT e.ticketId, e.action FROM TicketEntry e WHERE e.id IN "
            + "(SELECT MAX(x.id) FROM TicketEntry x WHERE x.ticketId IN :ids GROUP BY x.ticketId)")
    List<Object[]> lastActions(@Param("ids") Collection<Long> ids);
}
