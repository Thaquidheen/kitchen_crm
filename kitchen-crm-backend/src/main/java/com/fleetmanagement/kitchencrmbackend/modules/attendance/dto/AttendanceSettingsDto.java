package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** The office rules, the attendance start and the holidays (GET /api/v1/attendance/settings). */
@Getter
@Setter
@NoArgsConstructor
public class AttendanceSettingsDto {
    /** "09:30" */
    private String officeStart;
    /** "18:30" */
    private String officeEnd;
    private Integer lateAfterMinutes;
    private Integer halfDayHours;
    /** DayOfWeek names in week order, e.g. ["SUNDAY"]; empty when the office opens every day. */
    private List<String> weeklyOff;
    /** Paid leave days a month for everyone without their own number (whole or half days; 2 unless changed). */
    private BigDecimal paidLeaveDays;
    /** Days before this are not counted for anybody (yyyy-MM-dd). Always set: see startDateSet. */
    private LocalDate startDate;
    /** True when the administrator chose the start date; false when it follows the first check-in. */
    private Boolean startDateSet;
    /** The server's today (yyyy-MM-dd): the screens use it rather than the browser's calendar. */
    private LocalDate today;
    /** The office's position for check-in locations; both null while not set. */
    private Double officeLatitude;
    private Double officeLongitude;
    /** How far from it still counts as the office, metres (200 unless changed). */
    private Integer officeRadiusMeters;
    /** Every holiday, oldest first. */
    private List<HolidayDto> holidays;
}
