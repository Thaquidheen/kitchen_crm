package com.fleetmanagement.kitchencrmbackend.modules.attendance;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.WorkSummaryRules;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkSummaryRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

    @Test
    void todayAndYesterdayCanBeWrittenNothingElse() {
        assertTrue(WorkSummaryRules.canWrite(TODAY, TODAY));
        assertTrue(WorkSummaryRules.canWrite(TODAY.minusDays(1), TODAY));
        assertFalse(WorkSummaryRules.canWrite(TODAY.minusDays(2), TODAY));
        assertFalse(WorkSummaryRules.canWrite(TODAY.plusDays(1), TODAY));
        assertFalse(WorkSummaryRules.canWrite(null, TODAY));
    }

    @Test
    void yesterdayAcrossAMonthAndYearEnd() {
        LocalDate newYear = LocalDate.of(2027, 1, 1);
        assertTrue(WorkSummaryRules.canWrite(LocalDate.of(2026, 12, 31), newYear));
        assertFalse(WorkSummaryRules.canWrite(LocalDate.of(2026, 12, 30), newYear));
    }

    @Test
    void parsesOnlyIsoDays() {
        assertEquals(TODAY, WorkSummaryRules.parseDay("2026-12-18"));
        assertEquals(TODAY, WorkSummaryRules.parseDay(" 2026-12-18 "));
        assertNull(WorkSummaryRules.parseDay("18/12/2026"));
        assertNull(WorkSummaryRules.parseDay("2026-02-30"));
        assertNull(WorkSummaryRules.parseDay(""));
        assertNull(WorkSummaryRules.parseDay(null));
    }

    @Test
    void cleanTrimsAndMakesLineBreaksPlain() {
        assertEquals("Site visit\nFixed hinge", WorkSummaryRules.clean("  Site visit\r\nFixed hinge \n "));
        assertEquals("a\nb", WorkSummaryRules.clean("a\rb"));
        assertEquals("", WorkSummaryRules.clean("   \n  "));
        assertEquals("", WorkSummaryRules.clean(null));
    }

    @Test
    void limitCountsCharactersNotBytes() {
        assertTrue(WorkSummaryRules.fits("x".repeat(WorkSummaryRules.MAX_CHARS)));
        assertFalse(WorkSummaryRules.fits("x".repeat(WorkSummaryRules.MAX_CHARS + 1)));
        // Malayalam and emoji take more than one byte (an emoji two Java chars) but are one each here.
        assertTrue(WorkSummaryRules.fits("\uD83D\uDE00".repeat(WorkSummaryRules.MAX_CHARS)));
        assertTrue(WorkSummaryRules.fits("\u0D15".repeat(WorkSummaryRules.MAX_CHARS)));
    }
}
