package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * PUT /api/v1/attendance/staff-hours: one staff member's own hours ("HH:mm" on the office clock, both
 * or neither; both empty means the office hours) and whether they work remotely. Office hours and not
 * remote takes them back to the office rules.
 */
@Getter
@Setter
@NoArgsConstructor
public class StaffHoursRequest {
    private Long userId;
    private String workStart;
    private String workEnd;
    private Boolean remote;
}
