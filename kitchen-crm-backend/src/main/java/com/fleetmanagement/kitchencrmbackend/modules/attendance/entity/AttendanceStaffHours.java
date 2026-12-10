package com.fleetmanagement.kitchencrmbackend.modules.attendance.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * A staff member's own working hours and/or remote work (V169), own days off and paid leave days
 * (V170). No row: the office rules and the office location. The start and end are set together or
 * not at all; days off and paid leave null mean the office's.
 */
@Entity
@Table(name = "attendance_staff_hours")
@Getter
@Setter
@NoArgsConstructor
public class AttendanceStaffHours {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(name = "work_start")
    private LocalTime workStart;

    @Column(name = "work_end")
    private LocalTime workEnd;

    @Column(name = "remote", nullable = false)
    private Boolean remote = false;

    /** Own paid leave days a month (whole or half); null for the office rule (V170). */
    @Column(name = "paid_leave_days", precision = 4, scale = 1)
    private BigDecimal paidLeaveDays;

    /** Own days off as day names, "FRIDAY,SATURDAY" ("" for none); null for the office rule (V170). */
    @Column(name = "weekly_off", length = 80)
    private String weeklyOff;

    @Column(name = "updated_by_user_id")
    private Long updatedByUserId;

    @Column(name = "updated_by_name")
    private String updatedByName;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
