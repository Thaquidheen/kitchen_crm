package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * How much of one leave request would be paid and how much not, for whoever decides on it (and for
 * the person who asked): the same arithmetic the register does, done ahead. Month by month, every
 * approved leave of the person on working days takes from the month's paid leave days in date
 * order ({@link PaidLeaveLedger}); this request's share of what fits is paid, the rest is loss of
 * pay. Days off (holidays, the person's weekly off) spend nothing. The register itself also gives a
 * leave day back when the person turns out to have worked it; a preview cannot know that.
 */
public final class LeaveAllocation {

    /** The dates one request covers, and whether it is a half day (then start equals end). */
    public record Leave(Long id, LocalDate start, LocalDate end, boolean halfDay) {
    }

    /** Days of the request that are paid, and days that are not; working days only. */
    public record Split(BigDecimal paid, BigDecimal unpaid) {
    }

    private record Unit(LocalDate date, BigDecimal days, boolean mine) {
    }

    private LeaveAllocation() {
    }

    /** As {@link #split(Leave, Collection, AttendanceRules, Set, LocalDate)} with every day counting. */
    public static Split split(Leave request, Collection<Leave> approved, AttendanceRules rules, Set<LocalDate> holidays) {
        return split(request, approved, rules, holidays, null);
    }

    /**
     * @param request  the request being asked about, as if approved
     * @param approved the person's approved leave (the request itself, if among them, is skipped)
     * @param rules    the rules the person is judged by (their own days off and paid days when they have them)
     * @param holidays every office holiday
     * @param firstDay the first day the person counts on (the later of their account's creation and the
     *                 attendance start date, see DayStatusRules.startOf); days before it are nobody's
     *                 and spend nothing, as in the register. Null when unknown.
     */
    public static Split split(Leave request, Collection<Leave> approved, AttendanceRules rules, Set<LocalDate> holidays,
                              LocalDate firstDay) {
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal unpaid = BigDecimal.ZERO;
        YearMonth last = YearMonth.from(request.end());
        for (YearMonth month = YearMonth.from(request.start()); !month.isAfter(last); month = month.plusMonths(1)) {
            List<Unit> units = new ArrayList<>();
            for (Leave other : approved) {
                if (other.id() == null || request.id() == null || !other.id().equals(request.id())) {
                    units.addAll(units(other, month, false, rules, holidays, firstDay));
                }
            }
            units.addAll(units(request, month, true, rules, holidays, firstDay));
            // Date order; on the same day (which approved leave never shares) the others come first.
            units.sort(Comparator.comparing(Unit::date).thenComparing(Unit::mine));
            PaidLeaveLedger ledger = new PaidLeaveLedger(rules.paidLeaveDays());
            for (Unit u : units) {
                boolean isPaid = ledger.take(u.days());
                if (u.mine()) {
                    if (isPaid) {
                        paid = paid.add(u.days());
                    } else {
                        unpaid = unpaid.add(u.days());
                    }
                }
            }
        }
        return new Split(paid, unpaid);
    }

    /** The working days of one leave that fall in the month and count, each a day or half a day. */
    private static List<Unit> units(Leave leave, YearMonth month, boolean mine, AttendanceRules rules,
                                    Set<LocalDate> holidays, LocalDate firstDay) {
        List<Unit> out = new ArrayList<>();
        LocalDate from = leave.start().isBefore(month.atDay(1)) ? month.atDay(1) : leave.start();
        LocalDate to = leave.end().isAfter(month.atEndOfMonth()) ? month.atEndOfMonth() : leave.end();
        BigDecimal days = leave.halfDay() ? PaidLeaveLedger.HALF_DAY : PaidLeaveLedger.FULL_DAY;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (counts(d, rules, holidays, firstDay)) {
                out.add(new Unit(d, days, mine));
            }
        }
        return out;
    }

    /** A working day of the person's that is theirs to count: not off, not a holiday, not before their first day. */
    public static boolean counts(LocalDate d, AttendanceRules rules, Set<LocalDate> holidays, LocalDate firstDay) {
        return (firstDay == null || !d.isBefore(firstDay)) && !holidays.contains(d) && !rules.isWeeklyOff(d.getDayOfWeek());
    }
}
