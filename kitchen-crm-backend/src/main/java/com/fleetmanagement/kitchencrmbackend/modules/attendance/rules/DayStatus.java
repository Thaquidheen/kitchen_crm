package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

/**
 * What one day counts as for one staff member. Worked out when read (DayStatusRules, then
 * PaidLeaveLedger for whether leave is paid), never stored. The code is what the register and its
 * Excel export show in a day's cell.
 */
public enum DayStatus {
    /** After today: nothing to show yet. */
    FUTURE("", false),
    /**
     * Before the person counts: before their account was created or before attendance started
     * (the Settings tab's start date). Shown as a dash, never as absent.
     */
    BEFORE_START("—", false),
    /** After the last day of someone made inactive (their last check-in): a dash, never absent. */
    AFTER_END("—", false),
    /** Today, checked in and not out yet: working now. */
    IN("IN", true),
    PRESENT("P", true),
    /** Checked in after office start + the grace minutes. */
    LATE("L", true),
    /** Checked out after fewer than the half-day hours. */
    HALF_DAY("HD", true),
    /** A past day with a check-in but no check-out: counts as present, flagged so it can be corrected. */
    NO_CHECKOUT("NC", true),
    /** Approved leave, paid: within the month's paid leave days. */
    LEAVE("LV", false),
    HALF_LEAVE("½LV", false),
    /** Approved leave once the month's paid leave days are used up: loss of pay. */
    LEAVE_UNPAID("LOP", false),
    HALF_LEAVE_UNPAID("½LOP", false),
    HOLIDAY("H", false),
    WEEKLY_OFF("WO", false),
    /** Today, before office end, and not checked in yet. */
    NOT_IN_YET("", false),
    ABSENT("A", false);

    private final String code;
    private final boolean worked;

    DayStatus(String code, boolean worked) {
        this.code = code;
        this.worked = worked;
    }

    /** The short code for the register: P, L, HD, A, LV, ½LV, LOP, ½LOP, H, WO, NC, IN; blank or a dash otherwise. */
    public String code() {
        return code;
    }

    /** True when the person was at work that day (there is a check-in). */
    public boolean worked() {
        return worked;
    }

    /** Approved leave, paid or not, a full or a half day. */
    public boolean leave() {
        return this == LEAVE || this == HALF_LEAVE || this == LEAVE_UNPAID || this == HALF_LEAVE_UNPAID;
    }

    /** Leave as loss of pay: LEAVE becomes LEAVE_UNPAID, HALF_LEAVE becomes HALF_LEAVE_UNPAID; anything else itself. */
    public DayStatus unpaid() {
        return this == LEAVE ? LEAVE_UNPAID : this == HALF_LEAVE ? HALF_LEAVE_UNPAID : this;
    }
}
