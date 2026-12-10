package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** An active staff member to pick from (GET /api/v1/attendance/leave/staff: who leave can be recorded for). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StaffPickDto {
    private Long userId;
    private String name;
    private String staffTypeLabel;
}
