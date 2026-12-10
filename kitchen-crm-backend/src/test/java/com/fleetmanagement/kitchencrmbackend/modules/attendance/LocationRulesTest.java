package com.fleetmanagement.kitchencrmbackend.modules.attendance;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Fix;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Office;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Place;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocationRulesTest {

    /** A point in Kochi; the radius is the default 200 m. */
    private static final Office OFFICE = new Office(9.9312, 76.2673, 200);

    /** About 111 m per 0.001 degree of latitude. */
    private static BigDecimal lat(double northOfOffice) {
        return BigDecimal.valueOf(OFFICE.latitude() + northOfOffice);
    }

    private static final BigDecimal LNG = BigDecimal.valueOf(OFFICE.longitude());

    // ---------------------------------------------------------------- reading what the phone sent

    @Test
    void aLocationIsKeptToSixDecimalsWithWholeMetres() {
        Fix f = LocationRules.read(9.93123456, 76.26734449, 12.6, null);
        assertTrue(f.located());
        assertEquals(new BigDecimal("9.931235"), f.latitude());
        assertEquals(new BigDecimal("76.267344"), f.longitude());
        assertEquals(13, f.accuracyMeters());
        assertNull(f.issue());
    }

    @Test
    void aReasonSentWithALocationIsIgnored() {
        Fix f = LocationRules.read(9.93, 76.26, 20.0, "DENIED");
        assertTrue(f.located());
        assertNull(f.issue());
    }

    @Test
    void accuracyThatIsNotADistanceIsLeftOutAndAHugeOneCapped() {
        assertNull(LocationRules.read(9.93, 76.26, null, null).accuracyMeters());
        assertNull(LocationRules.read(9.93, 76.26, -5.0, null).accuracyMeters());
        assertNull(LocationRules.read(9.93, 76.26, Double.NaN, null).accuracyMeters());
        assertNull(LocationRules.read(9.93, 76.26, Double.POSITIVE_INFINITY, null).accuracyMeters());
        assertEquals(LocationRules.MAX_ACCURACY_M, LocationRules.read(9.93, 76.26, 5e9, null).accuracyMeters());
        assertEquals(0, LocationRules.read(9.93, 76.26, 0.0, null).accuracyMeters());
    }

    @Test
    void withoutALocationTheKnownReasonIsKept() {
        for (String reason : new String[]{"DENIED", "UNAVAILABLE", "TIMEOUT", "UNSUPPORTED"}) {
            Fix f = LocationRules.read(null, null, null, reason);
            assertFalse(f.located());
            assertEquals(reason, f.issue());
        }
        assertEquals("DENIED", LocationRules.read(null, null, null, " denied ").issue());
    }

    @Test
    void withoutALocationOrAReasonItWasNotSent() {
        assertEquals(LocationRules.NOT_SENT, LocationRules.read(null, null, null, null).issue());
        assertEquals(LocationRules.NOT_SENT, LocationRules.read(null, null, 30.0, "  ").issue());
    }

    @Test
    void aReasonTheScreenDoesNotKnowCountsAsUnavailable() {
        assertEquals(LocationRules.UNAVAILABLE, LocationRules.read(null, null, null, "SOMETHING").issue());
        // NOT_SENT and INVALID are the server's own words, not the screen's
        assertEquals(LocationRules.UNAVAILABLE, LocationRules.read(null, null, null, "INVALID").issue());
        assertEquals(LocationRules.UNAVAILABLE, LocationRules.read(null, null, null, "NOT_SENT").issue());
    }

    @Test
    void numbersThatAreNotAPlaceAreInvalidAndNeverRefused() {
        Double[][] bad = {
                {9.93, null}, {null, 76.26}, {91.0, 76.26}, {-90.5, 76.26}, {9.93, 180.5}, {9.93, -181.0},
                {Double.NaN, 76.26}, {9.93, Double.NEGATIVE_INFINITY},
        };
        for (Double[] b : bad) {
            Fix f = LocationRules.read(b[0], b[1], 10.0, null);
            assertFalse(f.located());
            assertNull(f.accuracyMeters());
            assertEquals(LocationRules.INVALID, f.issue());
        }
        assertTrue(LocationRules.read(90.0, 180.0, null, null).located());
        assertTrue(LocationRules.read(-90.0, -180.0, null, null).located());
    }

    // ---------------------------------------------------------------- distance

    @Test
    void distanceIsAboutRight() {
        // 0.001 degree of latitude is about 111 m everywhere
        double d = LocationRules.distanceMeters(9.9312, 76.2673, 9.9322, 76.2673);
        assertEquals(111.2, d, 0.5);
        assertEquals(0.0, LocationRules.distanceMeters(9.9312, 76.2673, 9.9312, 76.2673), 1e-9);
        // Kochi to Thiruvananthapuram, about 200 km in a straight line
        double far = LocationRules.distanceMeters(9.9312, 76.2673, 8.5241, 76.9366);
        assertTrue(far > 165_000 && far < 175_000, "was " + far);
    }

    @Test
    void distanceFromOfficeIsWholeMetresOrNull() {
        assertEquals(111, LocationRules.distanceFromOffice(lat(0.001), LNG, OFFICE));
        assertNull(LocationRules.distanceFromOffice(lat(0.001), LNG, null));
        assertNull(LocationRules.distanceFromOffice(null, LNG, OFFICE));
    }

    // ---------------------------------------------------------------- office or outside

    @Test
    void withinTheRadiusIsTheOffice() {
        assertEquals(Place.OFFICE, LocationRules.place(lat(0), LNG, 10, null, OFFICE));
        assertEquals(Place.OFFICE, LocationRules.place(lat(0.0017), LNG, 0, null, OFFICE)); // ~189 m
    }

    @Test
    void beyondTheRadiusIsOutside() {
        assertEquals(Place.OUTSIDE, LocationRules.place(lat(0.0019), LNG, 0, null, OFFICE)); // ~211 m
        assertEquals(Place.OUTSIDE, LocationRules.place(lat(0.0019), LNG, null, null, OFFICE));
        assertEquals(Place.OUTSIDE, LocationRules.place(lat(0.05), LNG, 30, null, OFFICE)); // ~5.6 km
    }

    @Test
    void aVagueFixGetsTheBenefitOfTheDoubtUpToOneMoreRadius() {
        // ~300 m away, the phone says it may be 150 m off: could be in the office
        assertEquals(Place.OFFICE, LocationRules.place(lat(0.0027), LNG, 150, null, OFFICE));
        // ~300 m away, 50 m off: clearly not
        assertEquals(Place.OUTSIDE, LocationRules.place(lat(0.0027), LNG, 50, null, OFFICE));
        // ~5.6 km away with a 3 km vague fix: still outside, the doubt counts for at most 200 m
        assertEquals(Place.OUTSIDE, LocationRules.place(lat(0.05), LNG, 3000, null, OFFICE));
        // ~390 m away with a hugely vague fix: within radius + radius
        assertEquals(Place.OFFICE, LocationRules.place(lat(0.0035), LNG, 1_000_000, null, OFFICE));
        assertEquals(Place.OUTSIDE, LocationRules.place(lat(0.0037), LNG, 1_000_000, null, OFFICE));
    }

    @Test
    void withoutAnOfficeTheLocationIsKeptButNotJudged() {
        assertEquals(Place.NO_OFFICE, LocationRules.place(lat(0.05), LNG, 10, null, null));
    }

    @Test
    void withoutALocationItIsNoneWhenThereIsAReasonAndNothingOtherwise() {
        assertEquals(Place.NONE, LocationRules.place(null, null, null, "DENIED", OFFICE));
        assertEquals(Place.NONE, LocationRules.place(null, null, null, "NOT_SENT", null));
        // a day from before locations were kept, or set by hand
        assertNull(LocationRules.place(null, null, null, null, OFFICE));
    }

    @Test
    void validChecksBothNumbers() {
        assertTrue(LocationRules.valid(0.0, 0.0));
        assertFalse(LocationRules.valid(null, 0.0));
        assertFalse(LocationRules.valid(0.0, Double.NaN));
    }

    // ---------------------------------------------------------------- remote

    @Test
    void aCheckInMarkedRemoteIsRemoteWhateverElseIsStored() {
        assertEquals(Place.REMOTE, LocationRules.place(null, null, null, LocationRules.REMOTE, OFFICE));
        assertEquals(Place.REMOTE, LocationRules.place(null, null, null, LocationRules.REMOTE, null));
        assertEquals(Place.REMOTE, LocationRules.place(lat(0.05), LNG, 30, LocationRules.REMOTE, OFFICE));
        // Without the mark it is judged as before.
        assertEquals(Place.NONE, LocationRules.place(null, null, null, LocationRules.NOT_SENT, OFFICE));
        assertEquals(Place.OUTSIDE, LocationRules.place(lat(0.05), LNG, 30, null, OFFICE));
    }

    @Test
    void remoteIsKeptWithoutALocation() {
        LocationRules.Fix f = LocationRules.remote();
        assertNull(f.latitude());
        assertNull(f.longitude());
        assertNull(f.accuracyMeters());
        assertEquals(LocationRules.REMOTE, f.issue());
    }

    @Test
    void aScreenCannotSendRemote() {
        // Only the server marks a check-in remote; sent by a screen it is just "unavailable".
        assertEquals(LocationRules.UNAVAILABLE, LocationRules.read(null, null, null, "REMOTE").issue());
        assertEquals(LocationRules.UNAVAILABLE, LocationRules.read(null, null, null, "remote").issue());
    }
}
