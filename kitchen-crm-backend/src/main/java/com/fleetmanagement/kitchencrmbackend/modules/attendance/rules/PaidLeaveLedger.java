package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.math.BigDecimal;

/**
 * One person's paid leave for one month. The month starts with the paid days the rules give them
 * (the office's, or their own); every day of approved leave on a working day takes a day (1) or half
 * a day (0.5) from it, in date order. A leave day is paid while it fits in what is left and unpaid
 * (loss of pay) once it does not: with 2 paid days, two full days are paid and a third is not; a
 * half day fits as long as half a day is left. Unused days lapse with the month; nothing carries
 * over. Never stored: worked out whenever a month is read, so a changed rule changes the month.
 */
public final class PaidLeaveLedger {

    public static final BigDecimal FULL_DAY = BigDecimal.ONE;
    public static final BigDecimal HALF_DAY = new BigDecimal("0.5");

    private final BigDecimal quota;
    private BigDecimal paid = BigDecimal.ZERO;
    private BigDecimal unpaid = BigDecimal.ZERO;

    /** @param quota the month's paid leave days; null or negative counts as none */
    public PaidLeaveLedger(BigDecimal quota) {
        this.quota = quota == null || quota.signum() < 0 ? BigDecimal.ZERO : quota;
    }

    /**
     * Takes a day or half a day of leave. True when it is paid (it fits in what is left of the paid
     * days), false when it is unpaid; either way it is counted.
     */
    public boolean take(BigDecimal unit) {
        if (paid.add(unit).compareTo(quota) <= 0) {
            paid = paid.add(unit);
            return true;
        }
        unpaid = unpaid.add(unit);
        return false;
    }

    /** The month's paid leave days under the rules. */
    public BigDecimal quota() {
        return quota;
    }

    /** Paid leave days taken so far. */
    public BigDecimal paid() {
        return paid;
    }

    /** Leave days taken so far that were not paid (loss of pay). */
    public BigDecimal unpaid() {
        return unpaid;
    }

    /** Paid leave days still left in the month. */
    public BigDecimal left() {
        return quota.subtract(paid).max(BigDecimal.ZERO);
    }
}
