package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * The office rules attendance is judged by, as the administrator set them on the Settings tab
 * (system_settings, attendance.*). Unset values fall back to {@link #DEFAULTS}.
 *
 * @param officeStart      when the working day starts, e.g. 09:30
 * @param officeEnd        when it ends; until then someone who has not come is "not in yet", after
 *                         it they are absent
 * @param lateAfterMinutes grace after officeStart: a check-in later than start + grace is late
 * @param halfDayHours     a day with fewer hours than this between check-in and check-out is a half day
 * @param weeklyOff        the days of the week the office is closed
 * @param paidLeaveDays    days of approved leave a month that are paid (whole or half days); leave
 *                         beyond them in a month is without pay. Unused days lapse with the month.
 */
public record AttendanceRules(LocalTime officeStart, LocalTime officeEnd, int lateAfterMinutes,
                              int halfDayHours, Set<DayOfWeek> weeklyOff, BigDecimal paidLeaveDays) {

    /** Paid leave days a month while the administrator has not chosen a number. */
    public static final BigDecimal DEFAULT_PAID_LEAVE_DAYS = new BigDecimal("2");

    public static final AttendanceRules DEFAULTS = new AttendanceRules(LocalTime.of(9, 30), LocalTime.of(18, 30),
            15, 4, EnumSet.of(DayOfWeek.SUNDAY), DEFAULT_PAID_LEAVE_DAYS);

    public AttendanceRules {
        // A copy nobody can change afterwards; an EnumSet keeps the days in week order.
        weeklyOff = weeklyOff == null || weeklyOff.isEmpty()
                ? Set.of() : java.util.Collections.unmodifiableSet(EnumSet.copyOf(weeklyOff));
        paidLeaveDays = paidLeaveDays == null ? DEFAULT_PAID_LEAVE_DAYS : paidLeaveDays;
    }

    /** The rules with the default paid leave (2 days a month). */
    public AttendanceRules(LocalTime officeStart, LocalTime officeEnd, int lateAfterMinutes, int halfDayHours,
                           Set<DayOfWeek> weeklyOff) {
        this(officeStart, officeEnd, lateAfterMinutes, halfDayHours, weeklyOff, DEFAULT_PAID_LEAVE_DAYS);
    }

    /** Minute of the day after which a check-in is late (may pass midnight only on absurd settings). */
    public int lateAfterMinuteOfDay() {
        return officeStart.getHour() * 60 + officeStart.getMinute() + lateAfterMinutes;
    }

    public boolean isWeeklyOff(DayOfWeek day) {
        return weeklyOff.contains(day);
    }

    /**
     * These rules with what a staff member has of their own (see StaffHours): their start and end of
     * the day, their days off, their paid leave days a month. The late minutes, the half-day hours
     * and the holidays stay the office's. With nothing of their own, these rules.
     */
    public AttendanceRules forPerson(StaffHours own) {
        if (own == null || (!own.hasOwnHours() && !own.hasOwnWeeklyOff() && !own.hasOwnPaidLeave())) {
            return this;
        }
        return new AttendanceRules(own.hasOwnHours() ? own.start() : officeStart,
                own.hasOwnHours() ? own.end() : officeEnd, lateAfterMinutes, halfDayHours,
                own.hasOwnWeeklyOff() ? own.weeklyOff() : weeklyOff,
                own.hasOwnPaidLeave() ? own.paidLeaveDays() : paidLeaveDays);
    }
}
