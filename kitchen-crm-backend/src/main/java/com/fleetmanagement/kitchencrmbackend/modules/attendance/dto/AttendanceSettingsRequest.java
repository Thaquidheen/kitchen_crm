package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/** PUT /api/v1/attendance/settings. Every field is required but startDate; weeklyOff may be empty. */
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
    /** "2026-12-01", not after today: days before it are not counted. Empty keeps the start as it is. */
    private String startDate;
}
