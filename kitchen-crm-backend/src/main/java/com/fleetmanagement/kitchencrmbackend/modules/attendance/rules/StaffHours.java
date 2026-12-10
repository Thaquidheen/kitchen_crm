package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.time.LocalTime;

/**
 * What is particular to one staff member's attendance (attendance_staff_hours, V169): their own
 * start and end of the day on the office clock, set together or not at all, and whether they work
 * away from the office (their check-ins show as Remote and are never judged against the office
 * location). Everything else follows the office rules.
 *
 * @param start  own start of the day, or null for the office's
 * @param end    own end of the day, or null for the office's
 * @param remote works away from the office
 */
public record StaffHours(LocalTime start, LocalTime end, boolean remote) {

    /** Office hours and the office location: how everyone without a row is judged. */
    public static final StaffHours OFFICE = new StaffHours(null, null, false);

    public boolean hasOwnHours() {
        return start != null && end != null && start.isBefore(end);
    }
}
