package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/** The approved leave a day falls in, shown with that day. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LeaveSummaryDto {
    private Long id;
    private LocalDate startDate;
    private LocalDate endDate;
    private Boolean halfDay;
    private String reason;
}
