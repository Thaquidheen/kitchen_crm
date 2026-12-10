package com.fleetmanagement.kitchencrmbackend.modules.attendance;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.StaffHours;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The office rules, and what one person may have of their own instead. */
class AttendanceRulesTest {

    private static final AttendanceRules OFFICE = AttendanceRules.DEFAULTS;

    @Test
    void theDefaultsGiveTwoPaidLeaveDaysAMonth() {
        assertEquals(0, new BigDecimal("2").compareTo(OFFICE.paidLeaveDays()));
        // The older five-argument form (tests, older call sites) keeps the default too.
        AttendanceRules five = new AttendanceRules(LocalTime.of(9, 0), LocalTime.of(18, 0), 10, 4, Set.of(DayOfWeek.SUNDAY));
        assertEquals(0, new BigDecimal("2").compareTo(five.paidLeaveDays()));
        // And a null number falls back to it rather than breaking the month.
        AttendanceRules nothing = new AttendanceRules(LocalTime.of(9, 0), LocalTime.of(18, 0), 10, 4, Set.of(DayOfWeek.SUNDAY), null);
        assertEquals(0, new BigDecimal("2").compareTo(nothing.paidLeaveDays()));
    }

    @Test
    void someoneWithNothingOfTheirOwnKeepsTheOfficeRules() {
        assertSame(OFFICE, OFFICE.forPerson(null));
        assertSame(OFFICE, OFFICE.forPerson(StaffHours.OFFICE));
        // Remote alone changes nothing about how the day is judged.
        assertSame(OFFICE, OFFICE.forPerson(new StaffHours(null, null, true)));
        assertTrue(StaffHours.OFFICE.isOffice());
        assertFalse(new StaffHours(null, null, true).isOffice());
    }

    @Test
    void ownHoursKeepTheOfficesDaysOffAndPaidLeave() {
        AttendanceRules r = OFFICE.forPerson(new StaffHours(LocalTime.of(12, 0), LocalTime.of(21, 0), false));
        assertEquals(LocalTime.of(12, 0), r.officeStart());
        assertEquals(LocalTime.of(21, 0), r.officeEnd());
        assertEquals(OFFICE.weeklyOff(), r.weeklyOff());
        assertEquals(OFFICE.paidLeaveDays(), r.paidLeaveDays());
        assertEquals(OFFICE.lateAfterMinutes(), r.lateAfterMinutes());
    }

    @Test
    void ownDaysOffAndPaidLeaveKeepTheOfficeHours() {
        StaffHours own = new StaffHours(null, null, true, EnumSet.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY), new BigDecimal("3"));
        assertTrue(own.hasOwnWeeklyOff());
        assertTrue(own.hasOwnPaidLeave());
        assertFalse(own.hasOwnHours());
        AttendanceRules r = OFFICE.forPerson(own);
        assertEquals(OFFICE.officeStart(), r.officeStart());
        assertEquals(OFFICE.officeEnd(), r.officeEnd());
        assertTrue(r.isWeeklyOff(DayOfWeek.FRIDAY));
        assertTrue(r.isWeeklyOff(DayOfWeek.SATURDAY));
        assertFalse(r.isWeeklyOff(DayOfWeek.SUNDAY));
        assertEquals(0, new BigDecimal("3").compareTo(r.paidLeaveDays()));
    }

    @Test
    void anEmptySetOfDaysOffIsOwnDaysOffTooAndNullIsNot() {
        StaffHours none = new StaffHours(null, null, false, EnumSet.noneOf(DayOfWeek.class), null);
        assertTrue(none.hasOwnWeeklyOff());
        assertFalse(none.isOffice());
        assertFalse(OFFICE.forPerson(none).isWeeklyOff(DayOfWeek.SUNDAY));
        StaffHours office = new StaffHours(null, null, false, null, null);
        assertFalse(office.hasOwnWeeklyOff());
        assertNull(office.weeklyOff());
        assertTrue(office.isOffice());
    }

    @Test
    void onlyAnOrderedRangeCountsAsOwnHours() {
        assertFalse(new StaffHours(LocalTime.of(21, 0), LocalTime.of(12, 0), false).hasOwnHours());
        assertFalse(new StaffHours(LocalTime.of(9, 0), null, false).hasOwnHours());
        assertTrue(new StaffHours(LocalTime.of(9, 0), LocalTime.of(17, 0), false).hasOwnHours());
    }
}
