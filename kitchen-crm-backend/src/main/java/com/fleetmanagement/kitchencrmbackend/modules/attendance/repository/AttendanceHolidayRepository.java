package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceHoliday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceHolidayRepository extends JpaRepository<AttendanceHoliday, Long> {

    Optional<AttendanceHoliday> findByHolidayDate(LocalDate holidayDate);

    List<AttendanceHoliday> findByHolidayDateBetween(LocalDate from, LocalDate to);

    List<AttendanceHoliday> findAllByOrderByHolidayDateAsc();
}
