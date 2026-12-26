package com.fleetmanagement.kitchencrmbackend.modules.complaint;

import com.fleetmanagement.kitchencrmbackend.modules.complaint.rules.ComplaintRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.fleetmanagement.kitchencrmbackend.modules.complaint.rules.ComplaintRules.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComplaintRulesTest {

    @Test
    void openGoesToInProgressOrStraightToResolved() {
        assertEquals(IN_PROGRESS, target(START, OPEN));
        assertEquals(RESOLVED, target(RESOLVE, OPEN));
        assertEquals(RESOLVED, target(RESOLVE, IN_PROGRESS));
        assertEquals(OPEN, target(REOPEN, RESOLVED));
    }

    @Test
    void stepsThatMakeNoSenseAreRefused() {
        assertNull(target(START, IN_PROGRESS));
        assertNull(target(START, RESOLVED));
        assertNull(target(RESOLVE, RESOLVED));
        assertNull(target(REOPEN, OPEN));
        assertNull(target(REOPEN, IN_PROGRESS));
        assertFalse(may("DELETE", OPEN));
        assertFalse(may(START, "CLOSED"));
    }

    @Test
    void aNoteCanAlwaysBeAdded() {
        for (String s : STATUSES) {
            assertTrue(may(NOTE, s), s);
        }
    }

    @Test
    void theScreenIsOfferedWhatFits() {
        assertEquals(List.of(START, RESOLVE, NOTE), allowed(OPEN));
        assertEquals(List.of(RESOLVE, NOTE), allowed(IN_PROGRESS));
        assertEquals(List.of(REOPEN, NOTE), allowed(RESOLVED));
    }

    @Test
    void reopeningAndNotesNeedSomethingSaid() {
        assertTrue(needsSomething(NOTE));
        assertTrue(needsSomething(REOPEN));
        assertFalse(needsSomething(START));
        assertFalse(needsSomething(RESOLVE));
    }

    @Test
    void wordsFromTheScreen() {
        assertEquals("WARDROBE", word(" wardrobe "));
        assertNull(word("  "));
        assertTrue(ComplaintRules.CATEGORIES.contains("OTHER"));
        assertTrue(ComplaintRules.CHANNELS.contains("PHONE"));
    }
}
