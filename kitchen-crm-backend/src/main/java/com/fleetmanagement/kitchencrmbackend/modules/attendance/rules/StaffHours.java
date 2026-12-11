package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * What is particular to one staff member's attendance (attendance_staff_hours, V169 and V170):
 * their own start and end of the day on the office clock, set together or not at all; whether they
 * work away from the office (their check-ins show as Remote and are never judged against the office
 * location); their own days off in the week; and their own paid leave days a month. Whatever is left
 * null follows the office rules.
 *
 * @param start         own start of the day, or null for the office's
 * @param end           own end of the day, or null for the office's
 * @param remote        works away from the office
 * @param weeklyOff     own days off in the week (may be empty: no fixed day off), or null for the office's
 * @param paidLeaveDays own paid leave days a month, whole or half days, or null for the office's
 */
public record StaffHours(LocalTime start, LocalTime end, boolean remote, Set<DayOfWeek> weeklyOff,
                         BigDecimal paidLeaveDays) {

    /** The office rules and the office location: how everyone without a row is judged. */
    public static final StaffHours OFFICE = new StaffHours(null, null, false, null, null);

    public StaffHours {
        if (weeklyOff != null) {
            // A copy nobody can change afterwards; an EnumSet keeps the days in week order.
            weeklyOff = weeklyOff.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(weeklyOff));
        }
    }

    /** Own hours and/or remote; the days off and the paid leave the office's. */
    public StaffHours(LocalTime start, LocalTime end, boolean remote) {
        this(start, end, remote, null, null);
    }

    public boolean hasOwnHours() {
        return start != null && end != null && start.isBefore(end);
    }

    public boolean hasOwnWeeklyOff() {
        return weeklyOff != null;
    }

    public boolean hasOwnPaidLeave() {
        return paidLeaveDays != null;
    }

    /** Nothing of their own: judged like everyone else, and no row is kept for them. */
    public boolean isOffice() {
        return !hasOwnHours() && !remote && !hasOwnWeeklyOff() && !hasOwnPaidLeave();
    }
}
