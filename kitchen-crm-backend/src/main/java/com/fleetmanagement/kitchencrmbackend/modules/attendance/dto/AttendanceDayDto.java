package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One person's day, in their own month and in the register. */
@Getter
@Setter
@NoArgsConstructor
public class AttendanceDayDto {
    private LocalDate date;
    /** A DayStatus name: FUTURE, BEFORE_START, AFTER_END, IN, PRESENT, LATE, HALF_DAY, NO_CHECKOUT, LEAVE, HALF_LEAVE, LEAVE_UNPAID, HALF_LEAVE_UNPAID, HOLIDAY, WEEKLY_OFF, NOT_IN_YET, ABSENT */
    private String status;
    /** The register's short code: P, L, HD, NC, IN, A, LV, ½LV, LOP, ½LOP, H, WO, a dash before the person counts (BEFORE_START) or after they left (AFTER_END), blank otherwise. */
    private String code;
    /** Checked in after office start + grace, whatever the status says (a late half day is HALF_DAY). */
    private Boolean late;
    /** "09:42", server time on this date; null when not checked in */
    private String checkInAt;
    /** "18:35"; null when not checked out */
    private String checkOutAt;
    /** Hours between check-in and check-out, two decimals; null without a check-out. */
    private BigDecimal hours;
    /** Where the check-in was done from; null when there is nothing to say (see LocationDto). */
    private LocationDto checkInLocation;
    /** Where the last check-out was done from. */
    private LocationDto checkOutLocation;
    /** The photos taken at the check-in and the last check-out; null when there is nothing to say (see PhotoDto). */
    private PhotoDto checkInPhoto;
    private PhotoDto checkOutPhoto;
    private String checkInNote;
    private String checkOutNote;
    /** The times were set by hand. */
    private Boolean corrected;
    private String correctedByName;
    private LocalDateTime correctedAt;
    private String correctionReason;
    /** The holiday's name when the date is an office holiday (whatever the status). */
    private String holidayName;
    /** The approved leave covering the date, if any (whatever the status). */
    private LeaveSummaryDto leave;
}
