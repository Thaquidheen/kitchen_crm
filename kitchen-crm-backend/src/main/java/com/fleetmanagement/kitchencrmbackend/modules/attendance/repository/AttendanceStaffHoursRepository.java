package com.fleetmanagement.kitchencrmbackend.modules.attendance.repository;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceStaffHours;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AttendanceStaffHoursRepository extends JpaRepository<AttendanceStaffHours, Long> {

    Optional<AttendanceStaffHours> findByUserId(Long userId);
}
