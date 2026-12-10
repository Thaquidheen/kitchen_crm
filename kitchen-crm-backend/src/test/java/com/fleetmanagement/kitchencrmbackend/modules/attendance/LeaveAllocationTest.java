package com.fleetmanagement.kitchencrmbackend.modules.attendance;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LeaveAllocation;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LeaveAllocation.Leave;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LeaveAllocation.Split;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.StaffHours;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** How much of a leave request is paid, as whoever decides on it sees it. December 2026 starts on a Tuesday. */
class LeaveAllocationTest {

    /** Sunday off, 2 paid days a month. */
    private static final AttendanceRules RULES = AttendanceRules.DEFAULTS;
    private static final Set<LocalDate> NO_HOLIDAYS = Set.of();

    private static Leave leave(long id, int fromDay, int toDay) {
        return new Leave(id, LocalDate.of(2026, 12, fromDay), LocalDate.of(2026, 12, toDay), false);
    }

    private static void assertSplit(String paid, String unpaid, Split split) {
        assertEquals(0, new BigDecimal(paid).compareTo(split.paid()), "paid " + split.paid());
        assertEquals(0, new BigDecimal(unpaid).compareTo(split.unpaid()), "unpaid " + split.unpaid());
    }

    @Test
    void theFirstTwoDaysOfTheMonthArePaidTheThirdIsNot() {
        // Tue 1 to Thu 3 December: 3 working days, 2 paid.
        assertSplit("2", "1", LeaveAllocation.split(leave(1, 1, 3), List.of(), RULES, NO_HOLIDAYS));
    }

    @Test
    void earlierApprovedLeaveComesFirst() {
        // Leave already approved on 1 and 2 December uses the paid days; a new request for the 4th is without pay.
        Leave earlier = leave(1, 1, 2);
        assertSplit("0", "1", LeaveAllocation.split(leave(2, 4, 4), List.of(earlier), RULES, NO_HOLIDAYS));
        // Order is by date, not by who asked first: leave on the 4th is paid when the other starts on the 7th.
        Leave later = leave(3, 7, 8);
        assertSplit("1", "0", LeaveAllocation.split(leave(2, 4, 4), List.of(later), RULES, NO_HOLIDAYS));
        // The request itself among the approved leave (it is approved already) is not counted twice.
        Leave itself = leave(2, 4, 4);
        assertSplit("1", "0", LeaveAllocation.split(itself, List.of(itself, later), RULES, NO_HOLIDAYS));
    }

    @Test
    void daysOffInsideTheLeaveSpendNothing() {
        // Sat 5 to Tue 8 December: Sunday the 6th is off, so 3 working days; a holiday on the 7th makes it 2.
        assertSplit("2", "1", LeaveAllocation.split(leave(1, 5, 8), List.of(), RULES, NO_HOLIDAYS));
        assertSplit("2", "0", LeaveAllocation.split(leave(1, 5, 8), List.of(), RULES, Set.of(LocalDate.of(2026, 12, 7))));
    }

    @Test
    void aHalfDayTakesHalf() {
        Leave half = new Leave(1L, LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 2), true);
        assertSplit("0.5", "0", LeaveAllocation.split(half, List.of(), RULES, NO_HOLIDAYS));
        // With 1.5 days used already, the half day still fits; a full day would not.
        Leave used = new Leave(2L, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1), false);
        Leave usedHalf = new Leave(3L, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 3), true);
        assertSplit("0.5", "0", LeaveAllocation.split(new Leave(4L, LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 4), true),
                List.of(used, usedHalf), RULES, NO_HOLIDAYS));
        assertSplit("0", "1", LeaveAllocation.split(leave(5, 4, 4), List.of(used, usedHalf), RULES, NO_HOLIDAYS));
    }

    @Test
    void everyMonthStartsAfresh() {
        // Wed 30 December to Mon 4 January: 30, 31 in December (2 paid), 1, 2, 4 in January (Sunday the 3rd off): 2 paid, 1 not.
        Leave across = new Leave(1L, LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 4), false);
        assertSplit("4", "1", LeaveAllocation.split(across, List.of(), RULES, NO_HOLIDAYS));
        // December's earlier leave does not touch January's days.
        assertSplit("2", "3", LeaveAllocation.split(across, List.of(leave(2, 1, 2)), RULES, NO_HOLIDAYS));
    }

    @Test
    void daysBeforeThePersonsFirstDayCountNothing() {
        // Attendance (or the person) started on Monday 7 December: leave on the 3rd and 4th spends nothing and
        // is neither paid nor unpaid, exactly as the register shows a dash for those days.
        LocalDate first = LocalDate.of(2026, 12, 7);
        assertSplit("0", "0", LeaveAllocation.split(leave(1, 3, 4), List.of(), RULES, NO_HOLIDAYS, first));
        // Straddling it: only the 7th and 8th count, both paid.
        assertSplit("2", "0", LeaveAllocation.split(leave(1, 3, 8), List.of(), RULES, NO_HOLIDAYS, first));
        // Earlier approved leave before the first day does not use up the month's days either.
        assertSplit("2", "0", LeaveAllocation.split(leave(2, 9, 10), List.of(leave(1, 1, 2)), RULES, NO_HOLIDAYS, first));
        // With no first day known, every day counts (the four-argument form).
        assertSplit("2", "0", LeaveAllocation.split(leave(1, 3, 4), List.of(), RULES, NO_HOLIDAYS, null));
    }

    @Test
    void thePersonsOwnRulesAreUsed() {
        // Someone off on Fridays with 3 paid days: Thu 3 to Mon 7 December is Thu, Sat, Sun, Mon = 4 working days, 3 paid.
        AttendanceRules theirs = RULES.forPerson(new StaffHours(null, null, true, EnumSet.of(DayOfWeek.FRIDAY), new BigDecimal("3")));
        assertSplit("3", "1", LeaveAllocation.split(leave(1, 3, 7), List.of(), theirs, NO_HOLIDAYS));
        // With no paid leave at all, every day is without pay.
        AttendanceRules none = RULES.forPerson(new StaffHours(null, null, false, null, BigDecimal.ZERO));
        assertSplit("0", "3", LeaveAllocation.split(leave(1, 1, 3), List.of(), none, NO_HOLIDAYS));
    }
}
