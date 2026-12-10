package com.fleetmanagement.kitchencrmbackend.modules.attendance;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PaidLeaveLedger;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PaidLeaveLedger.FULL_DAY;
import static com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PaidLeaveLedger.HALF_DAY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Two paid leave days a month: the third is without pay. */
class PaidLeaveLedgerTest {

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    @Test
    void twoDaysAreTheOfficesDefault() {
        PaidLeaveLedger l = new PaidLeaveLedger(d("2"));
        assertTrue(l.take(FULL_DAY));
        assertTrue(l.take(FULL_DAY));
        assertFalse(l.take(FULL_DAY));
        assertFalse(l.take(FULL_DAY));
        assertEquals(0, d("2").compareTo(l.paid()));
        assertEquals(0, d("2").compareTo(l.unpaid()));
        assertEquals(0, BigDecimal.ZERO.compareTo(l.left()));
        assertEquals(0, d("2").compareTo(l.quota()));
    }

    @Test
    void halfDaysTakeHalf() {
        PaidLeaveLedger l = new PaidLeaveLedger(d("2"));
        assertTrue(l.take(HALF_DAY));
        assertTrue(l.take(FULL_DAY));
        assertEquals(0, d("0.5").compareTo(l.left()));
        // A full day no longer fits, but a half day still does.
        assertFalse(l.take(FULL_DAY));
        assertTrue(l.take(HALF_DAY));
        assertEquals(0, BigDecimal.ZERO.compareTo(l.left()));
        assertEquals(0, d("2").compareTo(l.paid()));
        assertEquals(0, d("1").compareTo(l.unpaid()));
    }

    @Test
    void aWholeUnitIsPaidOrNotNeverSplit() {
        // Half a day left: a full day of leave is wholly without pay rather than half and half.
        PaidLeaveLedger l = new PaidLeaveLedger(d("1.5"));
        assertTrue(l.take(FULL_DAY));
        assertFalse(l.take(FULL_DAY));
        assertEquals(0, d("0.5").compareTo(l.left()));
    }

    @Test
    void noPaidLeaveAtAll() {
        PaidLeaveLedger none = new PaidLeaveLedger(BigDecimal.ZERO);
        assertFalse(none.take(HALF_DAY));
        assertEquals(0, BigDecimal.ZERO.compareTo(none.left()));
        // Null or a negative number (edited by hand) counts as none, not as unlimited.
        assertFalse(new PaidLeaveLedger(null).take(FULL_DAY));
        assertFalse(new PaidLeaveLedger(d("-1")).take(HALF_DAY));
        assertEquals(0, BigDecimal.ZERO.compareTo(new PaidLeaveLedger(d("-1")).quota()));
    }

    @Test
    void aGenerousNumberCoversEverything() {
        PaidLeaveLedger l = new PaidLeaveLedger(d("31"));
        for (int i = 0; i < 31; i++) {
            assertTrue(l.take(FULL_DAY));
        }
        assertFalse(l.take(HALF_DAY));
    }
}
