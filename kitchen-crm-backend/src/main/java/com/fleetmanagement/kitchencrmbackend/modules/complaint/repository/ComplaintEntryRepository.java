package com.fleetmanagement.kitchencrmbackend.modules.complaint.repository;

import com.fleetmanagement.kitchencrmbackend.modules.complaint.entity.ComplaintEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ComplaintEntryRepository extends JpaRepository<ComplaintEntry, Long> {

    List<ComplaintEntry> findByComplaintIdOrderByIdAsc(Long complaintId);

    /** [complaint id, number of entries] for each of these complaints. */
    @Query("SELECT e.complaintId, COUNT(e) FROM ComplaintEntry e WHERE e.complaintId IN :ids GROUP BY e.complaintId")
    List<Object[]> countByComplaint(@Param("ids") Collection<Long> ids);
}
