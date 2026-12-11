package com.fleetmanagement.kitchencrmbackend.modules.attendance.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Totals of one person's month, up to today. present + halfDay is every day worked; late and
 * noCheckout count among those days (a late day is in present, or in halfDay when it was short).
 */
@Getter
@Setter
@NoArgsConstructor
public class AttendanceTotalsDto {
    /** Full days worked: PRESENT, LATE, NO_CHECKOUT and today's IN. */
    private int present;
    /** Days checked in late, of the days worked. */
    private int late;
    private int halfDay;
    /** Working days without a check-in or approved leave: loss of pay. */
    private int absent;
    /** Full days of approved leave that are paid (within the month's paid leave days). */
    private int leave;
    /** Half days of approved leave that are paid. */
    private int halfLeave;
    /** Full days of approved leave without pay: the month's paid leave days were used up. */
    private int unpaidLeave;
    /** Half days of approved leave without pay. */
    private int unpaidHalfLeave;
    private int holiday;
    private int weeklyOff;
    /** Past days with a check-in and no check-out, of the full days worked. */
    private int noCheckout;
    /** Hours of the days with a check-out, two decimals. */
    private BigDecimal hours = BigDecimal.ZERO;
    /** Check-ins of the month done away from the office (an office location has to be set). */
    private int outsideOffice;
    /** Check-ins of the month done without a location. */
    private int noLocation;
    /** The month's paid leave days under the person's rules (the office's, or their own). */
    private BigDecimal paidLeaveDays = BigDecimal.ZERO;
    /** Paid leave taken in the month, in days: leave + half of halfLeave. */
    private BigDecimal paidLeaveTaken = BigDecimal.ZERO;
    /** Paid leave still left in the month, in days. */
    private BigDecimal paidLeaveLeft = BigDecimal.ZERO;
    /** Days without pay: absent + unpaidLeave + half of unpaidHalfLeave. */
    private BigDecimal lossOfPayDays = BigDecimal.ZERO;
}
