package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/** One staff member on the Today board. */
@Getter
@Setter
@NoArgsConstructor
public class TodayBoardRowDto {
    private Long userId;
    private String name;
    private String staffTypeLabel;
    /** A DayStatus name, see AttendanceDayDto */
    private String status;
    private Boolean late;
    /** "09:42" or null */
    private String checkInAt;
    private String checkOutAt;
    /** Hours so far while IN; hours worked after check-out. Two decimals. */
    private BigDecimal hours;
    private LeaveSummaryDto leave;
    /** Where the check-in was done from; null when there is nothing to say (see LocationDto). */
    private LocationDto checkInLocation;
    private LocationDto checkOutLocation;
    /** The photos taken at them; null when there is nothing to say (see PhotoDto). */
    private PhotoDto checkInPhoto;
    private PhotoDto checkOutPhoto;
    /** Their own hours ("12:00", "21:00"), both null when they keep the office hours. */
    private String workStart;
    private String workEnd;
    /** Works away from the office. */
    private Boolean remote;
    /** Their own days off (DayOfWeek names, may be empty); null when they keep the office's. */
    private List<String> ownWeeklyOff;
    /** Their own paid leave days a month; null when they keep the office's. */
    private BigDecimal ownPaidLeaveDays;
}
