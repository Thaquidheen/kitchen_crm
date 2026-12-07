package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The check-in button's state (GET /me/today, and the answer to check-in and check-out). */
@Getter
@Setter
@NoArgsConstructor
public class MyTodayDto {
    /** Today on the server. */
    private LocalDate date;
    /** False for the administrator, who does not check in; everything else is then empty. */
    private Boolean staff;
    /** A DayStatus name, see AttendanceDayDto; null for the administrator. */
    private String status;
    private Boolean late;
    /** "09:42" or null */
    private String checkInAt;
    /** "18:35" or null */
    private String checkOutAt;
    /** Hours so far while checked in; hours between check-in and check-out after. Two decimals. */
    private BigDecimal hoursWorked;
    /** Where today's check-in and last check-out were done from (see LocationDto). */
    private LocationDto checkInLocation;
    private LocationDto checkOutLocation;
    private Boolean canCheckIn;
    /** True once checked in, also after a check-out: checking out again moves the time. */
    private Boolean canCheckOut;
    private String officeStart;
    private String officeEnd;
}
