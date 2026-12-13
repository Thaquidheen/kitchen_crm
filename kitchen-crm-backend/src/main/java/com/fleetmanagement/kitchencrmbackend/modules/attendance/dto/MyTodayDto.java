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
    /** The photos taken at them (see PhotoDto). */
    private PhotoDto checkInPhoto;
    private PhotoDto checkOutPhoto;
    private Boolean canCheckIn;
    /** True once checked in, also after a check-out: checking out again moves the time. */
    private Boolean canCheckOut;
    /** When this person's day starts and ends ("09:30", "18:30"): their own hours when they have them. */
    private String officeStart;
    private String officeEnd;
    /** True when officeStart and officeEnd are this person's own hours, not the office's. */
    private Boolean ownHours;
    /** Works away from the office: the button does not ask for a location, and places read REMOTE. */
    private Boolean remote;
}
