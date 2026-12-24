package com.fleetmanagement.kitchencrmbackend.modules.ticket.repository;

import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findAllByOrderByLastActivityAtDesc();

    List<Ticket> findByRaisedByOrderByLastActivityAtDesc(Long raisedBy);

    /** The ticket, locked until the change is written: two status changes at once happen one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Ticket t WHERE t.id = :id")
    Optional<Ticket> findForUpdate(@Param("id") Long id);
}
