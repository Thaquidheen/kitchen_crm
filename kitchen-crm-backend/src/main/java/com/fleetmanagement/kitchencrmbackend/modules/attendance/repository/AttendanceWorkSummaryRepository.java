package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceWorkSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceWorkSummaryRepository extends JpaRepository<AttendanceWorkSummary, Long> {

    Optional<AttendanceWorkSummary> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    List<AttendanceWorkSummary> findByWorkDate(LocalDate workDate);
}
