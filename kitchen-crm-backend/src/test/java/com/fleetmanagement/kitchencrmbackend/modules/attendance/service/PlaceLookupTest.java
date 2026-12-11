package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.PlaceLookup.Response;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Turning a position into a place in words, and being gentle with the free service that does it. */
class PlaceLookupTest {

    private static final String KOCHI = """
            {"place_id":1,"display_name":"Hoch Kitchen, MG Road, Ernakulam, Kochi, Kerala, 682011, India",
             "address":{"shop":"Hoch Kitchen","road":"MG Road","suburb":"Ernakulam","city":"Kochi",
             "state":"Kerala","postcode":"682011","country":"India","country_code":"in"}}
            """;
    private static final String DUBAI = """
            {"display_name":"Sheikh Zayed Road, Dubai, Dubai, United Arab Emirates",
             "address":{"road":"Sheikh Zayed Road","city":"Dubai","state":"Dubai","country":"United Arab Emirates"}}
            """;

    /** Answers in order, and remembers what was asked. */
    private static final class Script implements PlaceLookup.Fetch {
        final List<URI> asked = new ArrayList<>();
        final List<Object> answers = new ArrayList<>();

        Script(Object... answers) {
            this.answers.addAll(List.of(answers));
        }

        @Override
        public Response get(URI uri) throws IOException {
            asked.add(uri);
            Object next = answers.isEmpty() ? new Response(500, "") : answers.remove(0);
            if (next instanceof IOException e) {
                throw e;
            }
            return (Response) next;
        }
    }

    private static PlaceLookup lookup(Script script) {
        return new PlaceLookup("https://example.test/reverse", script, 0, 60_000);
    }

    private static final BigDecimal LAT = new BigDecimal("9.931200");
    private static final BigDecimal LNG = new BigDecimal("76.267300");

    @Test
    void aPlaceIsTheRoadTheAreaTheTownTheStateAndTheCountry() {
        assertEquals("MG Road, Ernakulam, Kochi, Kerala, India", PlaceLookup.placeFrom(KOCHI));
        // Repeats ("Dubai, Dubai") are said once.
        assertEquals("Sheikh Zayed Road, Dubai, United Arab Emirates", PlaceLookup.placeFrom(DUBAI));
        // Without the parts, the display name.
        assertEquals("Somewhere", PlaceLookup.placeFrom("{\"display_name\":\"Somewhere\"}"));
        // An error answer, nothing, or rubbish is no place.
        assertNull(PlaceLookup.placeFrom("{\"error\":\"Unable to geocode\"}"));
        assertNull(PlaceLookup.placeFrom("{}"));
        assertNull(PlaceLookup.placeFrom("not json"));
        assertNull(PlaceLookup.placeFrom(null));
        // Shop names are not used: the shop next door is not where the person was.
        assertFalse(PlaceLookup.placeFrom(KOCHI).contains("Hoch"));
    }

    @Test
    void aLongNameIsCutToTheColumn() {
        String road = "A".repeat(300);
        String place = PlaceLookup.placeFrom("{\"address\":{\"road\":\"" + road + "\",\"country\":\"India\"}}");
        assertEquals(255, place.length());
        assertTrue(place.endsWith("…"));
    }

    @Test
    void theSameSpotIsAskedOnce() {
        Script script = new Script(new Response(200, KOCHI));
        PlaceLookup lookup = lookup(script);
        assertEquals("MG Road, Ernakulam, Kochi, Kerala, India", lookup.lookup(LAT, LNG));
        // 11 m away rounds to the same key
        assertEquals("MG Road, Ernakulam, Kochi, Kerala, India", lookup.lookup(new BigDecimal("9.931230"), LNG));
        assertEquals(1, script.asked.size());
        String uri = script.asked.get(0).toString();
        assertTrue(uri.startsWith("https://example.test/reverse?format=jsonv2"), uri);
        assertTrue(uri.contains("lat=9.931200") && uri.contains("lon=76.267300"), uri);
    }

    @Test
    void aRefusalOrAFailureLeavesTheServiceAloneForAWhile() {
        Script script = new Script(new Response(429, "slow down"), new Response(200, KOCHI));
        PlaceLookup lookup = lookup(script);
        assertNull(lookup.lookup(LAT, LNG));
        assertTrue(lookup.paused());
        // Paused: the next lookup does not even ask.
        assertNull(lookup.lookup(new BigDecimal("10.0"), new BigDecimal("76.0")));
        assertEquals(1, script.asked.size());

        Script broken = new Script(new IOException("connect timed out"));
        PlaceLookup lookup2 = lookup(broken);
        assertNull(lookup2.lookup(LAT, LNG));
        assertTrue(lookup2.paused());
    }

    @Test
    void aSpotWithNoPlaceIsNotAskedAgainAndDoesNotPause() {
        Script script = new Script(new Response(200, "{\"error\":\"Unable to geocode\"}"));
        PlaceLookup lookup = lookup(script);
        assertNull(lookup.lookup(LAT, LNG));
        assertNull(lookup.lookup(LAT, LNG));
        assertEquals(1, script.asked.size());
        assertFalse(lookup.paused());
    }

    @Test
    void turnedOffItAnswersNothingWithoutAsking() {
        Script script = new Script(new Response(200, KOCHI));
        PlaceLookup off = new PlaceLookup("  ", script, 0, 1000);
        assertFalse(off.enabled());
        assertNull(off.lookup(LAT, LNG));
        assertEquals(0, script.asked.size());
        assertNull(lookup(script).lookup(null, LNG));
        assertEquals(0, script.asked.size());
    }

    @Test
    void anAddressWithItsOwnQueryIsExtended() {
        Script script = new Script(new Response(200, KOCHI));
        PlaceLookup lookup = new PlaceLookup("https://example.test/reverse?key=abc", script, 0, 1000);
        lookup.lookup(LAT, LNG);
        assertTrue(script.asked.get(0).toString().startsWith("https://example.test/reverse?key=abc&format=jsonv2"));
    }
}
