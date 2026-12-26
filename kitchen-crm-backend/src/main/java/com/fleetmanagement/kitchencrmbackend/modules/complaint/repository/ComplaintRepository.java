package com.fleetmanagement.kitchencrmbackend.modules.complaint.repository;

import com.fleetmanagement.kitchencrmbackend.modules.complaint.entity.Complaint;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {

    List<Complaint> findAllByOrderByLastActivityAtDesc();

    List<Complaint> findByCustomerIdOrderByLastActivityAtDesc(Long customerId);

    /** The complaint, locked until the transaction ends: two steps at once happen one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Complaint c WHERE c.id = :id")
    Optional<Complaint> findForUpdate(@Param("id") Long id);
}
