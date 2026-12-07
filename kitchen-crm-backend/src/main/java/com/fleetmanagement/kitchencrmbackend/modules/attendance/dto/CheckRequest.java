package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * POST /api/v1/attendance/check-in and /check-out. The body may be left out. The location is never
 * required: without one, locationIssue says why (see LocationRules); either way the check-in counts.
 */
@Getter
@Setter
@NoArgsConstructor
public class CheckRequest {
    /** optional, up to 255 characters */
    private String note;
    /** The phone's position, degrees; both or neither. */
    private Double latitude;
    private Double longitude;
    /** The phone's accuracy, metres. */
    private Double accuracy;
    /** When there is no position: DENIED, UNAVAILABLE, TIMEOUT or UNSUPPORTED. */
    private String locationIssue;
}
