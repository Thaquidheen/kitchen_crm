package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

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
 */
public record AttendanceRules(LocalTime officeStart, LocalTime officeEnd, int lateAfterMinutes,
                              int halfDayHours, Set<DayOfWeek> weeklyOff) {

    public static final AttendanceRules DEFAULTS = new AttendanceRules(LocalTime.of(9, 30), LocalTime.of(18, 30),
            15, 4, EnumSet.of(DayOfWeek.SUNDAY));

    public AttendanceRules {
        // A copy nobody can change afterwards; an EnumSet keeps the days in week order.
        weeklyOff = weeklyOff == null || weeklyOff.isEmpty()
                ? Set.of() : java.util.Collections.unmodifiableSet(EnumSet.copyOf(weeklyOff));
    }

    /** Minute of the day after which a check-in is late (may pass midnight only on absurd settings). */
    public int lateAfterMinuteOfDay() {
        return officeStart.getHour() * 60 + officeStart.getMinute() + lateAfterMinutes;
    }

    public boolean isWeeklyOff(DayOfWeek day) {
        return weeklyOff.contains(day);
    }

    /**
     * These rules with a staff member's own start and end of the day (see StaffHours); the late
     * minutes, half-day hours and weekly off stay the office's. Without own hours, these rules.
     */
    public AttendanceRules forPerson(StaffHours own) {
        if (own == null || !own.hasOwnHours()) {
            return this;
        }
        return new AttendanceRules(own.start(), own.end(), lateAfterMinutes, halfDayHours, weeklyOff);
    }
}
