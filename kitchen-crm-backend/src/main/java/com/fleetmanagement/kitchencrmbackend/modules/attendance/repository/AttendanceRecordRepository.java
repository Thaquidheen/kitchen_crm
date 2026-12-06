package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    Optional<AttendanceRecord> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    /** Everyone's days in a range (a month of the register, or today's board). */
    List<AttendanceRecord> findByWorkDateBetween(LocalDate from, LocalDate to);

    List<AttendanceRecord> findByUserIdAndWorkDateBetween(Long userId, LocalDate from, LocalDate to);

    /** The first day anybody has a record: where attendance started while no start date is set. Null when none. */
    @Query("SELECT MIN(r.workDate) FROM AttendanceRecord r")
    LocalDate findFirstWorkDate();
}
