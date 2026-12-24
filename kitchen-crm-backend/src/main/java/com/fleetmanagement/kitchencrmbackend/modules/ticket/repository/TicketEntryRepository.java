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

    /** [ticket id, action of its newest entry] for each of these tickets. */
    @Query("SELECT e.ticketId, e.action FROM TicketEntry e WHERE e.id IN "
            + "(SELECT MAX(x.id) FROM TicketEntry x WHERE x.ticketId IN :ids GROUP BY x.ticketId)")
    List<Object[]> lastActions(@Param("ids") Collection<Long> ids);
}
