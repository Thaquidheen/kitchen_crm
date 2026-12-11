package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * One active staff member on the Settings tab's "Staff rules" list (GET /api/v1/attendance/staff-hours):
 * their own hours (both empty when they keep the office hours), whether they work remotely, their own
 * days off and their own paid leave days a month (each null when they follow the office rule).
 */
@Getter
@Setter
@NoArgsConstructor
public class StaffHoursDto {
    private Long userId;
    private String name;
    private String staffTypeLabel;
    /** "12:00" on the office clock, or null for the office hours. */
    private String workStart;
    /** "21:00", or null for the office hours. */
    private String workEnd;
    private Boolean remote;
    /** Own days off, DayOfWeek names in week order (may be empty: none); null for the office's. */
    private List<String> weeklyOff;
    /** Own paid leave days a month (whole or half); null for the office's. */
    private BigDecimal paidLeaveDays;
}
