package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * PUT /api/v1/attendance/staff-hours: one staff member's own hours ("HH:mm" on the office clock, both
 * or neither; both empty means the office hours), whether they work remotely, their own days off
 * (null for the office's; an empty list for no fixed day off) and their own paid leave days a month
 * (null for the office's). Everything back to the office's and not remote takes them off the list.
 */
@Getter
@Setter
@NoArgsConstructor
public class StaffHoursRequest {
    private Long userId;
    private String workStart;
    private String workEnd;
    private Boolean remote;
    /** DayOfWeek names, e.g. ["FRIDAY", "SATURDAY"]; null keeps the office's days off. */
    private List<String> weeklyOff;
    /** 0 to 31, in whole or half days; null keeps the office's number. */
    private BigDecimal paidLeaveDays;
}
