package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/** PUT /api/v1/attendance/settings. Every field is required but startDate and paidLeaveDays; weeklyOff may be empty. */
@Getter
@Setter
@NoArgsConstructor
public class AttendanceSettingsRequest {
    /** "09:30" (9:30 is accepted too) */
    private String officeStart;
    private String officeEnd;
    /** 0 to 240 */
    private Integer lateAfterMinutes;
    /** 1 to 12 */
    private Integer halfDayHours;
    /** DayOfWeek names, e.g. ["SATURDAY", "SUNDAY"]; not all seven */
    private List<String> weeklyOff;
    /** Paid leave days a month, 0 to 31 in whole or half days. Left out keeps the number as it is. */
    private BigDecimal paidLeaveDays;
    /** "2026-12-01", not after today: days before it are not counted. Empty keeps the start as it is. */
    private String startDate;
}
