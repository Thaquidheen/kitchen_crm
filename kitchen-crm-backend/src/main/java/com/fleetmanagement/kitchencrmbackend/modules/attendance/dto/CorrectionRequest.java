package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * PUT /api/v1/attendance/records: set or clear one person's times on one day. Both times null (or
 * empty) removes the day's record.
 */
@Getter
@Setter
@NoArgsConstructor
public class CorrectionRequest {
    private Long userId;
    /** "2026-12-03"; today or earlier */
    private String date;
    /** "09:30" or null */
    private String checkInAt;
    /** "18:30" or null; needs a check-in and must be after it */
    private String checkOutAt;
    /** required, up to 255 characters */
    private String reason;
}
