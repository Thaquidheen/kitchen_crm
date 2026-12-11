package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceDayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceTotalsDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.LeaveRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatus;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PaidLeaveLedger;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.StaffHours;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceService.MonthData;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceStaff.Person;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A month walked the way the register, a person's own month and the Today board walk it: which
 * leave days are paid and which are loss of pay, and the totals. December 2026 starts on a Tuesday.
 */
class AttendancePaidLeaveTest {

    private static final Person ASHA = new Person(7L, "Asha", "Sales", true, LocalDate.of(2026, 1, 1));
    /** Sunday 20 December 2026, noon: the month is two thirds through. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 20, 12, 0);

    private static MonthData month(StaffHours own) {
        MonthData data = new MonthData(AttendanceRules.DEFAULTS, NOW, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 1), null);
        data.hours.put(ASHA.id(), own);
        return data;
    }

    private static void approved(MonthData data, int fromDay, int toDay, boolean half) {
        LeaveRequest l = new LeaveRequest();
        l.setId((long) fromDay);
        l.setUserId(ASHA.id());
        l.setStartDate(LocalDate.of(2026, 12, fromDay));
        l.setEndDate(LocalDate.of(2026, 12, toDay));
        l.setHalfDay(half);
        l.setStatus(LeaveRequest.APPROVED);
        data.leaves.computeIfAbsent(ASHA.id(), k -> new ArrayList<>()).add(l);
    }

    private static void worked(MonthData data, int day) {
        AttendanceRecord r = new AttendanceRecord();
        r.setUserId(ASHA.id());
        r.setWorkDate(LocalDate.of(2026, 12, day));
        r.setCheckInAt(r.getWorkDate().atTime(9, 30));
        r.setCheckOutAt(r.getWorkDate().atTime(18, 30));
        data.records.computeIfAbsent(ASHA.id(), k -> new HashMap<>()).put(r.getWorkDate(), r);
    }

    /** The whole month as the register reads it: status by day of month. */
    private static List<AttendanceDayDto> walk(MonthData data, AttendanceTotalsDto totals) {
        PaidLeaveLedger ledger = data.ledgerFor(ASHA.id());
        int[] minutes = {0};
        List<AttendanceDayDto> out = new ArrayList<>();
        for (LocalDate d = LocalDate.of(2026, 12, 1); d.getMonthValue() == 12; d = d.plusDays(1)) {
            out.add(AttendanceService.day(ASHA, d, data, totals, minutes, ledger));
        }
        AttendanceService.finish(totals, ledger, minutes[0]);
        return out;
    }

    private static String status(List<AttendanceDayDto> days, int day) {
        return days.get(day - 1).getStatus();
    }

    @Test
    void theThirdLeaveDayOfTheMonthIsWithoutPay() {
        MonthData data = month(StaffHours.OFFICE);
        approved(data, 1, 3, false); // Tue, Wed, Thu
        AttendanceTotalsDto t = new AttendanceTotalsDto();
        List<AttendanceDayDto> days = walk(data, t);
        assertEquals("LEAVE", status(days, 1));
        assertEquals("LEAVE", status(days, 2));
        assertEquals("LEAVE_UNPAID", status(days, 3));
        assertEquals("LOP", days.get(2).getCode());
        assertEquals("ABSENT", status(days, 4));
        assertEquals("WEEKLY_OFF", status(days, 6));
        assertEquals("FUTURE", status(days, 21));
        assertEquals(2, t.getLeave());
        assertEquals(1, t.getUnpaidLeave());
        assertEquals(0, new BigDecimal("2").compareTo(t.getPaidLeaveDays()));
        assertEquals(0, new BigDecimal("2").compareTo(t.getPaidLeaveTaken()));
        assertEquals(0, BigDecimal.ZERO.compareTo(t.getPaidLeaveLeft()));
        // Absent on every other working day up to today (the 20th is a Sunday): 4,5,7,8,9,10,11,12,14,15,16,17,18,19
        assertEquals(14, t.getAbsent());
        assertEquals(0, new BigDecimal("15").compareTo(t.getLossOfPayDays()));
    }

    @Test
    void aSundayInsideTheLeaveIsNotLeaveAndSpendsNothing() {
        MonthData data = month(StaffHours.OFFICE);
        approved(data, 5, 8, false); // Sat, Sun, Mon, Tue
        List<AttendanceDayDto> days = walk(data, new AttendanceTotalsDto());
        assertEquals("LEAVE", status(days, 5));
        assertEquals("WEEKLY_OFF", status(days, 6));
        assertEquals("LEAVE", status(days, 7));
        assertEquals("LEAVE_UNPAID", status(days, 8));
    }

    @Test
    void halfDaysAndWorkingOnALeaveDay() {
        MonthData data = month(StaffHours.OFFICE);
        approved(data, 1, 1, true);  // half day Tue
        approved(data, 2, 3, false); // Wed, Thu
        worked(data, 2);             // but came in on the Wednesday
        approved(data, 4, 4, true);  // half day Fri
        approved(data, 7, 7, true);  // half day Mon
        AttendanceTotalsDto t = new AttendanceTotalsDto();
        List<AttendanceDayDto> days = walk(data, t);
        assertEquals("HALF_LEAVE", status(days, 1));        // 0.5 used
        assertEquals("PRESENT", status(days, 2));           // worked: the leave day is given back
        assertEquals("LEAVE", status(days, 3));             // 1.5 used
        assertEquals("HALF_LEAVE", status(days, 4));        // 2 used
        assertEquals("HALF_LEAVE_UNPAID", status(days, 7)); // nothing left
        assertEquals("½LOP", days.get(6).getCode());
        assertEquals(2, t.getHalfLeave());
        assertEquals(1, t.getLeave());
        assertEquals(1, t.getUnpaidHalfLeave());
        assertEquals(0, t.getUnpaidLeave());
        assertEquals(1, t.getPresent());
        assertEquals(0, BigDecimal.ZERO.compareTo(t.getPaidLeaveLeft()));
        // 12 absent working days (5,8,9,10,11,12,14,15,16,17,18,19) + half a day without pay
        assertEquals(12, t.getAbsent());
        assertEquals(0, new BigDecimal("12.5").compareTo(t.getLossOfPayDays()));
    }

    @Test
    void thePersonsOwnPaidDaysAndDaysOff() {
        // Jumaila: Fridays off, 3 paid days a month, remote.
        MonthData data = month(new StaffHours(null, null, true, EnumSet.of(DayOfWeek.FRIDAY), new BigDecimal("3")));
        approved(data, 3, 7, false); // Thu, Fri(off), Sat, Sun(working for her), Mon
        AttendanceTotalsDto t = new AttendanceTotalsDto();
        List<AttendanceDayDto> days = walk(data, t);
        assertEquals("LEAVE", status(days, 3));
        assertEquals("WEEKLY_OFF", status(days, 4));
        assertEquals("LEAVE", status(days, 5));
        assertEquals("LEAVE", status(days, 6));
        assertEquals("LEAVE_UNPAID", status(days, 7));
        assertEquals(0, new BigDecimal("3").compareTo(t.getPaidLeaveDays()));
        assertEquals(3, t.getLeave());
        assertEquals(1, t.getUnpaidLeave());
    }

    @Test
    void todayIsSettledAgainstTheDaysBeforeIt() {
        // The Today board and the button read one day: the ledger is replayed up to it first.
        MonthData data = month(StaffHours.OFFICE);
        approved(data, 1, 2, false);
        approved(data, 9, 9, false);
        LocalDate ninth = LocalDate.of(2026, 12, 9);
        PaidLeaveLedger before = AttendanceService.ledgerBefore(ASHA, ninth, data);
        assertEquals(0, BigDecimal.ZERO.compareTo(before.left()));
        assertEquals(DayStatus.LEAVE_UNPAID, AttendanceService.settle(AttendanceService.evaluate(ASHA, ninth, data).status(), before));
        // and the same day read through the month walk agrees
        assertEquals("LEAVE_UNPAID", status(walk(data, new AttendanceTotalsDto()), 9));
        // On the 2nd, before any of it was used up, the leave was paid.
        LocalDate second = LocalDate.of(2026, 12, 2);
        assertEquals(DayStatus.LEAVE, AttendanceService.settle(AttendanceService.evaluate(ASHA, second, data).status(),
                AttendanceService.ledgerBefore(ASHA, second, data)));
    }

    @Test
    void anythingButLeaveIsLeftAlone() {
        PaidLeaveLedger empty = new PaidLeaveLedger(BigDecimal.ZERO);
        for (DayStatus s : DayStatus.values()) {
            if (s != DayStatus.LEAVE && s != DayStatus.HALF_LEAVE) {
                assertEquals(s, AttendanceService.settle(s, empty));
            }
        }
        assertEquals(DayStatus.LEAVE_UNPAID, AttendanceService.settle(DayStatus.LEAVE, empty));
        assertEquals(DayStatus.HALF_LEAVE_UNPAID, AttendanceService.settle(DayStatus.HALF_LEAVE, empty));
    }
}
