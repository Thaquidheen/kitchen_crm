package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** POST /api/v1/attendance/leave */
@Getter
@Setter
@NoArgsConstructor
public class LeaveAskRequest {
    /** "2026-12-10" */
    private String startDate;
    /** "2026-12-12"; the same as startDate for one day */
    private String endDate;
    /** only for a one-day request */
    private Boolean halfDay;
    /** optional, up to 500 characters */
    private String reason;
}
