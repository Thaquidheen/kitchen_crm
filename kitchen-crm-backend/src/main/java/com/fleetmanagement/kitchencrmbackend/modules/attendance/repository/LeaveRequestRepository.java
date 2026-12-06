package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.LeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    List<LeaveRequest> findByUserIdOrderByStartDateDesc(Long userId);

    List<LeaveRequest> findByStatusOrderByStartDateAsc(String status);

    List<LeaveRequest> findAllByOrderByStartDateDesc();

    /** Requests in the given states that share at least one day with [from, to]. */
    @Query("SELECT l FROM LeaveRequest l WHERE l.status IN :statuses "
            + "AND l.startDate <= :to AND l.endDate >= :from")
    List<LeaveRequest> findOverlapping(@Param("statuses") Collection<String> statuses,
                                       @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** One person's requests in the given states that share at least one day with [from, to]. */
    @Query("SELECT l FROM LeaveRequest l WHERE l.userId = :userId AND l.status IN :statuses "
            + "AND l.startDate <= :to AND l.endDate >= :from")
    List<LeaveRequest> findOverlappingForUser(@Param("userId") Long userId,
                                              @Param("statuses") Collection<String> statuses,
                                              @Param("from") LocalDate from, @Param("to") LocalDate to);
}
