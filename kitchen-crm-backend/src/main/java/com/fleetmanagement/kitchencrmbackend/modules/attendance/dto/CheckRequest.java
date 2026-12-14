package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * POST /api/v1/attendance/check-in and /check-out. The body may be left out. The location and
 * the photo are never required: without one, locationIssue or photoIssue says why (see LocationRules
 * and PhotoRules); either way the check-in counts.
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
    /** The photo taken with the phone's camera: a JPEG in base64 (see PhotoRules). Not required either. */
    private String photo;
    /** When there is no photo: DENIED, UNAVAILABLE, TIMEOUT or UNSUPPORTED. */
    private String photoIssue;
}
