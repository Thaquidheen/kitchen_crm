package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class HolidayDto {
    private Long id;
    private LocalDate date;
    private String name;
}
