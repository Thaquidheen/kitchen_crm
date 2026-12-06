package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** POST /api/v1/attendance/holidays */
@Getter
@Setter
@NoArgsConstructor
public class HolidayRequest {
    /** "2026-12-25" */
    private String date;
    /** up to 120 characters */
    private String name;
}
