package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** POST /api/v1/attendance/check-in and /check-out. The body may be left out. */
@Getter
@Setter
@NoArgsConstructor
public class CheckRequest {
    /** optional, up to 255 characters */
    private String note;
}
