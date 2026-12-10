package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * The one place that decides what a day counts as. Pure: everything it needs is passed in, so the
 * rules can be read (and tested) without a database or a clock. First match wins:
 *
 * <ol>
 *   <li>After today: FUTURE.</li>
 *   <li>A check-in that day: the person worked, even on a holiday, a weekly off or approved leave.
 *       Today without a check-out is IN (working now). Otherwise, in this order: HALF_DAY when they
 *       checked out after fewer than the half-day hours, NO_CHECKOUT for a past day nobody checked
 *       out of, LATE when the check-in was after office start + the grace minutes, else PRESENT.
 *       Half day and a missing check-out come before late because they matter more for salary;
 *       lateness is still returned on its own ({@link Day#late()}) so it is never lost.</li>
 *   <li>Before the person counts (their account was created, or attendance started, whichever is
 *       later): BEFORE_START (a dash), never absent. After the last day of someone made inactive:
 *       AFTER_END (a dash too), never absent.</li>
 *   <li>A holiday: HOLIDAY; a weekly off (the office's, or the person's own): WEEKLY_OFF. Approved
 *       leave over such a day is not leave: nobody spends leave on a day off.</li>
 *   <li>Approved leave covering the day: LEAVE, or HALF_LEAVE for a half day. Whether it is paid or
 *       loss of pay (LEAVE_UNPAID, HALF_LEAVE_UNPAID) depends on the month so far, and is settled
 *       after this by {@link PaidLeaveLedger}.</li>
 *   <li>Today before office end: NOT_IN_YET. Any other day (a past working day, or today after
 *       office end): ABSENT.</li>
 * </ol>
 *
 * <p>Times are compared to the minute: someone who checks in at 09:45:40 with a 09:30 start and 15
 * minutes' grace sees 09:45 and is not late. Hours are measured the same way, from the HH:mm shown
 * to the HH:mm shown, so 09:00:50 to 13:00:10 is the 4 hours the screen says, not 3h 59m.
 */
public final class DayStatusRules {

    /** Approved leave covering the day, if any. */
    public enum LeaveCover { NONE, FULL_DAY, HALF_DAY }

    /**
     * @param status  what the day counts as
     * @param late    the check-in was after office start + grace (also on a half day or a day
     *                without check-out, whose status says something else)
     * @param minutes minutes between check-in and check-out; null when there is no check-out
     */
    public record Day(DayStatus status, boolean late, Integer minutes) {

        /** Hours worked with two decimals, or null when there is no check-out. */
        public BigDecimal hours() {
            return hoursOf(minutes);
        }
    }

    private DayStatusRules() {
    }

    /**
     * The first day a person counts on: the later of the day their account was created and the day
     * attendance started, so going live mid-month does not make everyone absent for the days before.
     * Either may be null (unknown); null when both are.
     */
    public static LocalDate startOf(LocalDate accountCreated, LocalDate attendanceStart) {
        if (accountCreated == null) {
            return attendanceStart;
        }
        if (attendanceStart == null) {
            return accountCreated;
        }
        return accountCreated.isAfter(attendanceStart) ? accountCreated : attendanceStart;
    }

    /**
     * @param date         the day being judged
     * @param now          the server's current date and time
     * @param start        the first day the person counts on ({@link #startOf}); null when unknown
     * @param lastDay      for someone made inactive, the last day they count on (their last check-in);
     *                     null while they are active
     * @param checkIn      the first check-in of that day, or null
     * @param checkOut     the last check-out, or null (ignored without a check-in)
     * @param leave        approved leave covering the day
     * @param holiday      the day is an office holiday
     * @param rules        the office rules, with the person's own start and end when they have them
     */
    public static Day evaluate(LocalDate date, LocalDateTime now, LocalDate start, LocalDate lastDay,
                               LocalDateTime checkIn, LocalDateTime checkOut, LeaveCover leave,
                               boolean holiday, AttendanceRules rules) {
        LocalDate today = now.toLocalDate();
        if (date.isAfter(today)) {
            return new Day(DayStatus.FUTURE, false, null);
        }
        if (checkIn != null) {
            // Office hours only bind on a working day: coming in on a holiday or the weekly off is
            // extra work, not a late start.
            boolean late = isLate(checkIn, rules) && !holiday && !rules.isWeeklyOff(date.getDayOfWeek());
            if (checkOut == null) {
                return new Day(date.equals(today) ? DayStatus.IN : DayStatus.NO_CHECKOUT, late, null);
            }
            int minutes = minutesBetween(checkIn, checkOut);
            if (minutes < rules.halfDayHours() * 60) {
                return new Day(DayStatus.HALF_DAY, late, minutes);
            }
            return new Day(late ? DayStatus.LATE : DayStatus.PRESENT, late, minutes);
        }
        if (start != null && date.isBefore(start)) {
            return new Day(DayStatus.BEFORE_START, false, null);
        }
        // Someone who left is not absent on the days after it, nor on leave or off: they are gone.
        if (lastDay != null && date.isAfter(lastDay)) {
            return new Day(DayStatus.AFTER_END, false, null);
        }
        // A day off is a day off, leave or no leave: leave is only spent on working days.
        if (holiday) {
            return new Day(DayStatus.HOLIDAY, false, null);
        }
        if (rules.isWeeklyOff(date.getDayOfWeek())) {
            return new Day(DayStatus.WEEKLY_OFF, false, null);
        }
        if (leave == LeaveCover.FULL_DAY) {
            return new Day(DayStatus.LEAVE, false, null);
        }
        if (leave == LeaveCover.HALF_DAY) {
            return new Day(DayStatus.HALF_LEAVE, false, null);
        }
        if (date.equals(today) && now.toLocalTime().isBefore(rules.officeEnd())) {
            return new Day(DayStatus.NOT_IN_YET, false, null);
        }
        return new Day(DayStatus.ABSENT, false, null);
    }

    /** Checked in after office start + grace, to the minute. */
    public static boolean isLate(LocalDateTime checkIn, AttendanceRules rules) {
        int minuteOfDay = checkIn.getHour() * 60 + checkIn.getMinute();
        return minuteOfDay > rules.lateAfterMinuteOfDay();
    }

    /**
     * Whole minutes from check-in to check-out, both cut to the minute first so the result matches
     * the HH:mm times on screen (and the half-day test with it); never negative.
     */
    public static int minutesBetween(LocalDateTime from, LocalDateTime to) {
        long minutes = Duration.between(from.truncatedTo(ChronoUnit.MINUTES), to.truncatedTo(ChronoUnit.MINUTES))
                .toMinutes();
        return (int) Math.max(0, minutes);
    }

    public static BigDecimal hoursOf(Integer minutes) {
        return minutes == null ? null
                : BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }
}
