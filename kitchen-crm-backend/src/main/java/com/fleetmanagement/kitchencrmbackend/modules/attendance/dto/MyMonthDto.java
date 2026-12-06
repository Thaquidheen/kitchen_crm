package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** GET /me/month: one person's month. */
@Getter
@Setter
@NoArgsConstructor
public class MyMonthDto {
    /** "2026-12" */
    private String month;
    /** False for the administrator: no days and no totals. */
    private Boolean staff;
    private List<AttendanceDayDto> days = new ArrayList<>();
    private AttendanceTotalsDto totals;
}
