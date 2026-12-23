package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Everyone's work summary for one day: those who wrote one first, then the rest, by name. */
@Getter
@Setter
@NoArgsConstructor
public class DailyWorkDto {
    private LocalDate date;
    private LocalDate today;
    private Integer written;
    private List<DailyWorkRowDto> rows = new ArrayList<>();
}
