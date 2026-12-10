package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One active staff member on the Settings tab's "Staff hours" list (GET /api/v1/attendance/staff-hours):
 * their own hours, or both empty when they keep the office hours, and whether they work remotely.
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
}
