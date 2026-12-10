package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** POST /api/v1/attendance/leave (one's own) and POST /api/v1/attendance/leave/record (for a staff member). */
@Getter
@Setter
@NoArgsConstructor
public class LeaveAskRequest {
    /** Only for /leave/record: the staff member the leave is for. Ignored by /leave. */
    private Long userId;
    /** "2026-12-10" */
    private String startDate;
    /** "2026-12-12"; the same as startDate for one day */
    private String endDate;
    /** only for a one-day request */
    private Boolean halfDay;
    /** optional, up to 500 characters */
    private String reason;
}
