package com.fleetmanagement.kitchencrmbackend.modules.ticket;

import com.fleetmanagement.kitchencrmbackend.modules.ticket.rules.TicketRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.fleetmanagement.kitchencrmbackend.modules.ticket.rules.TicketRules.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketRulesTest {

    @Test
    void theAdministratorWorksOnTickets() {
        assertEquals(List.of(START, SEND_TO_VERIFY, CLOSE, NOTE), allowed(NEW, true, false));
        assertEquals(List.of(SEND_TO_VERIFY, CLOSE, NOTE), allowed(IN_PROGRESS, true, false));
        // Waiting for the person who raised it: the administrator can still take it back or close it.
        assertEquals(List.of(REOPEN, CLOSE, NOTE), allowed(TO_VERIFY, true, false));
        assertEquals(List.of(START, SEND_TO_VERIFY, CLOSE, NOTE), allowed(REOPENED, true, false));
        assertEquals(List.of(REOPEN, NOTE), allowed(CLOSED, true, false));
    }

    @Test
    void whoRaisedItConfirmsTheFix() {
        assertEquals(List.of(NOTE), allowed(NEW, false, true));
        assertEquals(List.of(NOTE), allowed(IN_PROGRESS, false, true));
        assertEquals(List.of(VERIFY, REOPEN, NOTE), allowed(TO_VERIFY, false, true));
        assertEquals(List.of(NOTE), allowed(REOPENED, false, true));
        assertEquals(List.of(REOPEN, NOTE), allowed(CLOSED, false, true));
    }

    @Test
    void anyoneElseOnlyReads() {
        for (String s : STATUSES) {
            assertEquals(List.of(), allowed(s, false, false), s);
        }
    }

    @Test
    void theAdministratorsOwnTicket() {
        // The administrator may raise one too: then they may also confirm it themselves.
        assertEquals(List.of(VERIFY, REOPEN, CLOSE, NOTE), allowed(TO_VERIFY, true, true));
    }

    @Test
    void whereEachStepLeads() {
        assertEquals(IN_PROGRESS, target(START, NEW));
        assertEquals(IN_PROGRESS, target(START, REOPENED));
        assertNull(target(START, IN_PROGRESS));
        assertEquals(TO_VERIFY, target(SEND_TO_VERIFY, IN_PROGRESS));
        assertNull(target(SEND_TO_VERIFY, TO_VERIFY));
        assertEquals(CLOSED, target(VERIFY, TO_VERIFY));
        assertNull(target(VERIFY, IN_PROGRESS));
        assertEquals(REOPENED, target(REOPEN, TO_VERIFY));
        assertEquals(REOPENED, target(REOPEN, CLOSED));
        assertNull(target(REOPEN, NEW));
        assertEquals(CLOSED, target(CLOSE, NEW));
        assertNull(target(CLOSE, CLOSED));
        assertNull(target(NOTE, NEW));
        assertNull(target("DELETE", NEW));
        assertFalse(may(START, "SOMETHING", true, true));
        assertFalse(may(null, NEW, true, true));
    }

    @Test
    void notesAndReopeningNeedSomething() {
        assertTrue(needsSomething(NOTE));
        assertTrue(needsSomething(REOPEN));
        assertFalse(needsSomething(VERIFY));
        assertFalse(needsSomething(SEND_TO_VERIFY));
    }

    @Test
    void textIsCleanedAndCountedAsSeen() {
        assertEquals("a\nb", clean("  a\r\nb \n"));
        assertNull(clean(null));
        assertTrue(fits("x".repeat(TITLE_MAX), TITLE_MAX));
        assertFalse(fits("x".repeat(TITLE_MAX + 1), TITLE_MAX));
        // An emoji is two Java chars but one character to a person.
        assertTrue(fits("\uD83D\uDE00".repeat(TITLE_MAX), TITLE_MAX));
        assertTrue(fits(null, 1));
    }

    private static byte[] head(int... b) {
        byte[] out = new byte[16];
        for (int i = 0; i < b.length; i++) {
            out[i] = (byte) b[i];
        }
        return out;
    }

    @Test
    void picturesAreKnownByTheirBytes() {
        assertEquals("image/jpeg", imageType(head(0xFF, 0xD8, 0xFF, 0xE0)));
        assertEquals("image/png", imageType(head(0x89, 'P', 'N', 'G')));
        assertEquals("image/webp", imageType(head('R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P')));
        assertNull(imageType(head('<', 's', 'v', 'g')));
        assertNull(imageType(head('G', 'I', 'F', '8')));
        assertNull(imageType(new byte[3]));
        assertNull(imageType(null));
    }

    @Test
    void voiceMessagesAreKnownByTheirBytes() {
        assertEquals("audio/webm", audioType(head(0x1A, 0x45, 0xDF, 0xA3)));
        assertEquals("audio/ogg", audioType(head('O', 'g', 'g', 'S')));
        assertEquals("audio/mp4", audioType(head(0, 0, 0, 0x20, 'f', 't', 'y', 'p')));
        assertEquals("audio/mpeg", audioType(head('I', 'D', '3')));
        assertNull(audioType(head(0xFF, 0xD8, 0xFF, 0xE0)));
        assertNull(audioType(head('<', 'h', 't', 'm', 'l')));
        assertNull(audioType(null));
    }

    @Test
    void aVoiceMessagesLengthStaysSensible() {
        assertNull(TicketRules.seconds(null));
        assertNull(TicketRules.seconds(-3));
        assertEquals(42, TicketRules.seconds(42));
        assertEquals(AUDIO_MAX_SECONDS, TicketRules.seconds(100000));
    }
}
