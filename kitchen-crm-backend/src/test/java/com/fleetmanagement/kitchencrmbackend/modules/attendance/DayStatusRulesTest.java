package com.fleetmanagement.kitchencrmbackend.modules.attendance;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatus;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatusRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatusRules.Day;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatusRules.LeaveCover;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.StaffHours;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayStatusRulesTest {

    /** Defaults: 09:30 to 18:30, late after 15 minutes, half day under 4 hours, Sunday off. */
    private static final AttendanceRules RULES = AttendanceRules.DEFAULTS;
    /** Wednesday 9 December 2026, 11:00. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 11, 0);
    private static final LocalDate TODAY = NOW.toLocalDate();
    /** Tuesday. */
    private static final LocalDate YESTERDAY = LocalDate.of(2026, 12, 8);
    /** Sunday. */
    private static final LocalDate SUNDAY = LocalDate.of(2026, 12, 6);
    private static final LocalDate JOINED = LocalDate.of(2026, 1, 1);

    private static LocalDateTime at(LocalDate date, int hour, int minute) {
        return date.atTime(hour, minute);
    }

    private static Day worked(LocalDate date, LocalDateTime in, LocalDateTime out) {
        return DayStatusRules.evaluate(date, NOW, JOINED, null, in, out, LeaveCover.NONE, false, RULES);
    }

    private static Day notWorked(LocalDate date, LeaveCover leave, boolean holiday) {
        return DayStatusRules.evaluate(date, NOW, JOINED, null, null, null, leave, holiday, RULES);
    }

    @Test
    void aDayAfterTodayShowsNothing() {
        assertEquals(DayStatus.FUTURE, notWorked(TODAY.plusDays(1), LeaveCover.FULL_DAY, false).status());
    }

    @Test
    void checkedInTodayAndNotOutIsWorkingNow() {
        Day d = worked(TODAY, at(TODAY, 9, 20), null);
        assertEquals(DayStatus.IN, d.status());
        assertFalse(d.late());
        assertNull(d.hours());
        assertTrue(worked(TODAY, at(TODAY, 10, 5), null).late());
    }

    @Test
    void aFullDayOnTimeIsPresent() {
        Day d = worked(YESTERDAY, at(YESTERDAY, 9, 30), at(YESTERDAY, 18, 30));
        assertEquals(DayStatus.PRESENT, d.status());
        assertEquals(new BigDecimal("9.00"), d.hours());
        assertEquals("P", d.status().code());
    }

    @Test
    void lateIsJudgedToTheMinuteAfterTheGrace() {
        assertEquals(DayStatus.PRESENT, worked(YESTERDAY, YESTERDAY.atTime(9, 45, 59), at(YESTERDAY, 18, 30)).status());
        Day late = worked(YESTERDAY, at(YESTERDAY, 9, 46), at(YESTERDAY, 18, 30));
        assertEquals(DayStatus.LATE, late.status());
        assertTrue(late.late());
    }

    @Test
    void fewerThanTheHalfDayHoursIsAHalfDayEvenWhenLate() {
        assertEquals(DayStatus.HALF_DAY, worked(YESTERDAY, at(YESTERDAY, 9, 30), at(YESTERDAY, 13, 29)).status());
        Day lateHalf = worked(YESTERDAY, at(YESTERDAY, 11, 0), at(YESTERDAY, 13, 0));
        assertEquals(DayStatus.HALF_DAY, lateHalf.status());
        assertTrue(lateHalf.late());
        // exactly the half-day hours is not a half day
        assertEquals(DayStatus.PRESENT, worked(YESTERDAY, at(YESTERDAY, 9, 30), at(YESTERDAY, 13, 30)).status());
    }

    @Test
    void aPastDayWithoutCheckOutIsFlagged() {
        Day d = worked(YESTERDAY, at(YESTERDAY, 10, 0), null);
        assertEquals(DayStatus.NO_CHECKOUT, d.status());
        assertTrue(d.late());
        assertTrue(d.status().worked());
    }

    @Test
    void workingOnAHolidayASundayOrLeaveStillCountsAsWorked() {
        assertEquals(DayStatus.PRESENT, DayStatusRules.evaluate(YESTERDAY, NOW, JOINED, null, at(YESTERDAY, 9, 0),
                at(YESTERDAY, 18, 0), LeaveCover.FULL_DAY, true, RULES).status());
        assertEquals(DayStatus.PRESENT, worked(SUNDAY, at(SUNDAY, 9, 0), at(SUNDAY, 18, 0)).status());
    }

    @Test
    void comingInLateOnAHolidayOrTheWeeklyOffIsNotLate() {
        Day sunday = worked(SUNDAY, at(SUNDAY, 13, 5), at(SUNDAY, 18, 0));
        assertEquals(DayStatus.PRESENT, sunday.status());
        assertEquals(false, sunday.late());
        Day holiday = DayStatusRules.evaluate(YESTERDAY, NOW, JOINED, null, at(YESTERDAY, 13, 5),
                at(YESTERDAY, 18, 0), LeaveCover.NONE, true, RULES);
        assertEquals(DayStatus.PRESENT, holiday.status());
        assertEquals(false, holiday.late());
        // The same times on a working day are late.
        assertEquals(DayStatus.LATE, worked(YESTERDAY, at(YESTERDAY, 13, 5), at(YESTERDAY, 18, 0)).status());
    }

    @Test
    void approvedLeaveOnAWorkingDay() {
        assertEquals(DayStatus.LEAVE, notWorked(YESTERDAY, LeaveCover.FULL_DAY, false).status());
        assertEquals(DayStatus.HALF_LEAVE, notWorked(YESTERDAY, LeaveCover.HALF_DAY, false).status());
        assertEquals("LV", DayStatus.LEAVE.code());
        assertEquals("LOP", DayStatus.LEAVE.unpaid().code());
        assertEquals(DayStatus.HALF_LEAVE_UNPAID, DayStatus.HALF_LEAVE.unpaid());
        assertEquals(DayStatus.ABSENT, DayStatus.ABSENT.unpaid());
        assertTrue(DayStatus.LEAVE_UNPAID.leave());
        assertFalse(DayStatus.ABSENT.leave());
    }

    @Test
    void aDayOffIsADayOffEvenInsideApprovedLeave() {
        // A Sunday or a holiday inside a week of leave is not a leave day: it spends none of the
        // month's paid leave, so a Monday-to-Monday leave costs six days, not eight.
        assertEquals(DayStatus.WEEKLY_OFF, notWorked(SUNDAY, LeaveCover.FULL_DAY, false).status());
        assertEquals(DayStatus.HOLIDAY, notWorked(SUNDAY, LeaveCover.FULL_DAY, true).status());
        assertEquals(DayStatus.HOLIDAY, notWorked(YESTERDAY, LeaveCover.HALF_DAY, true).status());
    }

    @Test
    void ownDaysOffReplaceTheOfficesForThatPerson() {
        // Someone abroad whose week ends on Friday: Friday off, Sunday a working day.
        StaffHours abroad = new StaffHours(null, null, true, java.util.EnumSet.of(java.time.DayOfWeek.FRIDAY), null);
        AttendanceRules theirs = RULES.forPerson(abroad);
        LocalDate friday = LocalDate.of(2026, 12, 4);
        assertEquals(DayStatus.WEEKLY_OFF, DayStatusRules.evaluate(friday, NOW, JOINED, null, null, null,
                LeaveCover.NONE, false, theirs).status());
        assertEquals(DayStatus.ABSENT, DayStatusRules.evaluate(SUNDAY, NOW, JOINED, null, null, null,
                LeaveCover.NONE, false, theirs).status());
        // Leave over their Friday spends nothing; over the office's Sunday it is leave for them.
        assertEquals(DayStatus.WEEKLY_OFF, DayStatusRules.evaluate(friday, NOW, JOINED, null, null, null,
                LeaveCover.FULL_DAY, false, theirs).status());
        assertEquals(DayStatus.LEAVE, DayStatusRules.evaluate(SUNDAY, NOW, JOINED, null, null, null,
                LeaveCover.FULL_DAY, false, theirs).status());
        // The office is unchanged, and so is everyone without days off of their own.
        assertEquals(DayStatus.WEEKLY_OFF, notWorked(SUNDAY, LeaveCover.NONE, false).status());
        assertEquals(RULES, RULES.forPerson(new StaffHours(null, null, true)));
        // No day off at all (an empty set of their own) is allowed: every day is a working day.
        AttendanceRules always = RULES.forPerson(new StaffHours(null, null, false,
                java.util.EnumSet.noneOf(java.time.DayOfWeek.class), null));
        assertEquals(DayStatus.ABSENT, DayStatusRules.evaluate(SUNDAY, NOW, JOINED, null, null, null,
                LeaveCover.NONE, false, always).status());
    }

    @Test
    void holidaysAndTheWeeklyOff() {
        assertEquals(DayStatus.HOLIDAY, notWorked(YESTERDAY, LeaveCover.NONE, true).status());
        assertEquals(DayStatus.WEEKLY_OFF, notWorked(SUNDAY, LeaveCover.NONE, false).status());
        assertEquals(DayStatus.HOLIDAY, notWorked(SUNDAY, LeaveCover.NONE, true).status());
    }

    @Test
    void notInYetUntilOfficeEndThenAbsent() {
        assertEquals(DayStatus.NOT_IN_YET, notWorked(TODAY, LeaveCover.NONE, false).status());
        LocalDateTime evening = TODAY.atTime(18, 30);
        assertEquals(DayStatus.ABSENT, DayStatusRules.evaluate(TODAY, evening, JOINED, null, null, null,
                LeaveCover.NONE, false, RULES).status());
        assertEquals(DayStatus.ABSENT, notWorked(YESTERDAY, LeaveCover.NONE, false).status());
    }

    @Test
    void daysBeforeTheAccountExistedAreADashUnlessWorked() {
        LocalDate joined = TODAY;
        assertEquals(DayStatus.BEFORE_START, DayStatusRules.evaluate(YESTERDAY, NOW, joined, null, null, null,
                LeaveCover.NONE, false, RULES).status());
        assertEquals(DayStatus.PRESENT, DayStatusRules.evaluate(YESTERDAY, NOW, joined, null, at(YESTERDAY, 9, 30),
                at(YESTERDAY, 18, 30), LeaveCover.NONE, false, RULES).status());
        // the day the account was created is judged normally
        assertEquals(DayStatus.NOT_IN_YET, DayStatusRules.evaluate(TODAY, NOW, joined, null, null, null,
                LeaveCover.NONE, false, RULES).status());
    }

    @Test
    void theLaterOfAccountCreationAndAttendanceStartIsWhereAPersonStarts() {
        LocalDate wentLive = LocalDate.of(2026, 12, 7);
        assertEquals(wentLive, DayStatusRules.startOf(JOINED, wentLive));
        assertEquals(TODAY, DayStatusRules.startOf(TODAY, wentLive));
        assertEquals(wentLive, DayStatusRules.startOf(null, wentLive));
        assertEquals(JOINED, DayStatusRules.startOf(JOINED, null));
        assertNull(DayStatusRules.startOf(null, null));
    }

    @Test
    void daysBeforeAttendanceStartedAreADashForSomeoneWhoJoinedLongBefore() {
        // Went live on Monday 7 December: Tuesday 1st to Saturday 5th are not absent.
        LocalDate start = DayStatusRules.startOf(JOINED, LocalDate.of(2026, 12, 7));
        Day before = DayStatusRules.evaluate(LocalDate.of(2026, 12, 1), NOW, start, null, null, null,
                LeaveCover.NONE, false, RULES);
        assertEquals(DayStatus.BEFORE_START, before.status());
        assertEquals("—", before.status().code());
        assertEquals(DayStatus.ABSENT, DayStatusRules.evaluate(YESTERDAY, NOW, start, null, null, null,
                LeaveCover.NONE, false, RULES).status());
    }

    @Test
    void someoneMadeInactiveIsADashAfterTheirLastCheckIn() {
        LocalDate last = LocalDate.of(2026, 12, 4);
        Day after = DayStatusRules.evaluate(YESTERDAY, NOW, JOINED, last, null, null, LeaveCover.NONE, false, RULES);
        assertEquals(DayStatus.AFTER_END, after.status());
        assertEquals("—", after.status().code());
        assertFalse(after.status().worked());
        // not on leave, a holiday or a weekly off either: they are gone
        assertEquals(DayStatus.AFTER_END, DayStatusRules.evaluate(SUNDAY, NOW, JOINED, last, null, null,
                LeaveCover.FULL_DAY, true, RULES).status());
        // up to the last check-in the days read as usual, absences included
        assertEquals(DayStatus.ABSENT, DayStatusRules.evaluate(LocalDate.of(2026, 12, 3), NOW, JOINED, last, null, null,
                LeaveCover.NONE, false, RULES).status());
        assertEquals(DayStatus.PRESENT, DayStatusRules.evaluate(last, NOW, JOINED, last, at(last, 9, 30),
                at(last, 18, 30), LeaveCover.NONE, false, RULES).status());
        // still active: absent as before
        assertEquals(DayStatus.ABSENT, notWorked(YESTERDAY, LeaveCover.NONE, false).status());
    }

    @Test
    void hoursAndTheHalfDayAreMeasuredBetweenTheMinutesShown() {
        // 09:00:50 to 13:00:10 shows 09:00 to 13:00: four hours, not a half day.
        Day d = worked(YESTERDAY, YESTERDAY.atTime(9, 0, 50), YESTERDAY.atTime(13, 0, 10));
        assertEquals(DayStatus.PRESENT, d.status());
        assertEquals(240, d.minutes());
        assertEquals(new BigDecimal("4.00"), d.hours());
        // 09:00:10 to 12:59:50 shows 09:00 to 12:59: a half day.
        Day half = worked(YESTERDAY, YESTERDAY.atTime(9, 0, 10), YESTERDAY.atTime(12, 59, 50));
        assertEquals(DayStatus.HALF_DAY, half.status());
        assertEquals(239, half.minutes());
        assertEquals(240, DayStatusRules.minutesBetween(YESTERDAY.atTime(9, 0, 59), YESTERDAY.atTime(13, 0, 0)));
    }

    // ---------------------------------------------------------------- a person's own hours

    /** Own hours 12:00 to 21:00 (someone working from abroad); everything else the office's. */
    private static final AttendanceRules OWN = RULES.forPerson(new StaffHours(LocalTime.of(12, 0), LocalTime.of(21, 0), false));

    private static Day ownWorked(LocalDate date, LocalDateTime in, LocalDateTime out, LocalDateTime now) {
        return DayStatusRules.evaluate(date, now, JOINED, null, in, out, LeaveCover.NONE, false, OWN);
    }

    @Test
    void ownHoursKeepTheOfficeGraceHalfDayAndWeeklyOff() {
        assertEquals(LocalTime.of(12, 0), OWN.officeStart());
        assertEquals(LocalTime.of(21, 0), OWN.officeEnd());
        assertEquals(RULES.lateAfterMinutes(), OWN.lateAfterMinutes());
        assertEquals(RULES.halfDayHours(), OWN.halfDayHours());
        assertEquals(RULES.weeklyOff(), OWN.weeklyOff());
        assertTrue(RULES.forPerson(StaffHours.OFFICE) == RULES);
        assertTrue(RULES.forPerson(null) == RULES);
        // Remote alone does not change the hours.
        assertTrue(RULES.forPerson(new StaffHours(null, null, true)) == RULES);
    }

    @Test
    void lateIsJudgedAgainstTheirOwnStart() {
        // 12:10 is within the 15 minutes after 12:00; 12:16 is late. Office time would call both late.
        assertEquals(DayStatus.PRESENT, ownWorked(YESTERDAY, at(YESTERDAY, 12, 10), at(YESTERDAY, 21, 0), NOW).status());
        assertEquals(DayStatus.LATE, ownWorked(YESTERDAY, at(YESTERDAY, 12, 16), at(YESTERDAY, 21, 0), NOW).status());
        assertEquals(DayStatus.LATE, worked(YESTERDAY, at(YESTERDAY, 12, 10), at(YESTERDAY, 21, 0)).status());
    }

    @Test
    void notInYetUntilTheirOwnEnd() {
        LocalDateTime evening = TODAY.atTime(19, 0);
        // At 19:00 the office day is over (absent), theirs is not (not in yet).
        assertEquals(DayStatus.NOT_IN_YET, DayStatusRules.evaluate(TODAY, evening, JOINED, null, null, null,
                LeaveCover.NONE, false, OWN).status());
        assertEquals(DayStatus.ABSENT, DayStatusRules.evaluate(TODAY, evening, JOINED, null, null, null,
                LeaveCover.NONE, false, RULES).status());
    }

    @Test
    void anUnorderedRangeIsNoOwnHours() {
        assertFalse(new StaffHours(LocalTime.of(21, 0), LocalTime.of(12, 0), false).hasOwnHours());
        assertFalse(new StaffHours(LocalTime.of(12, 0), null, false).hasOwnHours());
        assertTrue(RULES.forPerson(new StaffHours(LocalTime.of(21, 0), LocalTime.of(12, 0), false)) == RULES);
    }
}
