package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** PUT /api/v1/attendance/leave/{id}/decide */
@Getter
@Setter
@NoArgsConstructor
public class LeaveDecisionRequest {
    /** true approves, false refuses; required */
    private Boolean approve;
    /** optional, up to 255 characters */
    private String note;
}
