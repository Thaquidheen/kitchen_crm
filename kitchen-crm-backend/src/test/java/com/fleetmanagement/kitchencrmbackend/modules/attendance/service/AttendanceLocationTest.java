package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceTotalsDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LocationDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Office;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** How a stored check-in or check-out location reaches the screens and the month's totals. */
class AttendanceLocationTest {

    private static final Office OFFICE = new Office(9.9312, 76.2673, 200);
    private static final LocalDate DAY = LocalDate.of(2026, 12, 9);

    private static AttendanceRecord record() {
        AttendanceRecord r = new AttendanceRecord();
        r.setWorkDate(DAY);
        r.setCheckInAt(DAY.atTime(9, 40));
        return r;
    }

    @Test
    void aCheckInAtTheOffice() {
        AttendanceRecord r = record();
        r.setCheckInLat(new BigDecimal("9.931300"));
        r.setCheckInLng(new BigDecimal("76.267300"));
        r.setCheckInAccuracyM(15);
        LocationDto l = AttendanceService.checkInLocation(r, OFFICE);
        assertEquals("OFFICE", l.getPlace());
        assertEquals(9.9313, l.getLatitude());
        assertEquals(76.2673, l.getLongitude());
        assertEquals(15, l.getAccuracyMeters());
        assertEquals(11, l.getDistanceMeters());
        assertNull(l.getIssue());
    }

    @Test
    void aCheckInFarAway() {
        AttendanceRecord r = record();
        r.setCheckInLat(new BigDecimal("9.981200"));
        r.setCheckInLng(new BigDecimal("76.267300"));
        LocationDto l = AttendanceService.checkInLocation(r, OFFICE);
        assertEquals("OUTSIDE", l.getPlace());
        assertEquals(5560.0, l.getDistanceMeters().doubleValue(), 20.0);
    }

    @Test
    void withoutAnOfficeThereIsNoDistance() {
        AttendanceRecord r = record();
        r.setCheckInLat(new BigDecimal("9.981200"));
        r.setCheckInLng(new BigDecimal("76.267300"));
        LocationDto l = AttendanceService.checkInLocation(r, null);
        assertEquals("NO_OFFICE", l.getPlace());
        assertNull(l.getDistanceMeters());
        assertEquals(9.9812, l.getLatitude());
    }

    @Test
    void aCheckInWithoutALocationSaysWhy() {
        AttendanceRecord r = record();
        r.setCheckInLocationIssue("DENIED");
        LocationDto l = AttendanceService.checkInLocation(r, OFFICE);
        assertEquals("NONE", l.getPlace());
        assertEquals("DENIED", l.getIssue());
        assertNull(l.getLatitude());
        assertNull(l.getDistanceMeters());
    }

    @Test
    void aDayFromBeforeLocationsOrSetByHandShowsNone() {
        assertNull(AttendanceService.checkInLocation(record(), OFFICE));
        assertNull(AttendanceService.checkInLocation(null, OFFICE));
    }

    @Test
    void theCheckOutLocationOnlyWithACheckOut() {
        AttendanceRecord r = record();
        r.setCheckOutLocationIssue("TIMEOUT");
        assertNull(AttendanceService.checkOutLocation(r, OFFICE));
        r.setCheckOutAt(DAY.atTime(18, 40));
        assertEquals("TIMEOUT", AttendanceService.checkOutLocation(r, OFFICE).getIssue());
        // a record without a check-in has no check-out either
        r.setCheckInAt(null);
        assertNull(AttendanceService.checkOutLocation(r, OFFICE));
    }

    @Test
    void theMonthCountsCheckInsOutsideAndWithoutALocation() {
        AttendanceTotalsDto t = new AttendanceTotalsDto();
        LocationDto outside = new LocationDto();
        outside.setPlace("OUTSIDE");
        LocationDto none = new LocationDto();
        none.setPlace("NONE");
        LocationDto office = new LocationDto();
        office.setPlace("OFFICE");
        LocationDto noOffice = new LocationDto();
        noOffice.setPlace("NO_OFFICE");
        for (LocationDto l : new LocationDto[]{outside, outside, none, office, noOffice, null}) {
            AttendanceService.countPlace(t, l);
        }
        assertEquals(2, t.getOutsideOffice());
        assertEquals(1, t.getNoLocation());
    }

    // ---------------------------------------------------------------- remote

    @Test
    void aRemoteCheckInFarAwayIsRemoteWithoutADistanceAndIsNotCounted() {
        AttendanceRecord r = record();
        r.setCheckInLat(new BigDecimal("24.453900"));
        r.setCheckInLng(new BigDecimal("54.377300"));
        r.setCheckInAccuracyM(20);
        LocationDto l = AttendanceService.checkInLocation(r, OFFICE, true);
        assertEquals("REMOTE", l.getPlace());
        assertEquals(24.4539, l.getLatitude());
        assertNull(l.getDistanceMeters());
        AttendanceTotalsDto t = new AttendanceTotalsDto();
        AttendanceService.countPlace(t, l);
        assertEquals(0, t.getOutsideOffice());
        assertEquals(0, t.getNoLocation());
    }

    @Test
    void aRemoteCheckInWithoutALocationIsRemoteNotNoLocation() {
        AttendanceRecord r = record();
        r.setCheckInLocationIssue("NOT_SENT");
        LocationDto l = AttendanceService.checkInLocation(r, OFFICE, true);
        assertEquals("REMOTE", l.getPlace());
        assertNull(l.getLatitude());
        AttendanceTotalsDto t = new AttendanceTotalsDto();
        AttendanceService.countPlace(t, l);
        assertEquals(0, t.getNoLocation());
        // The same check-in of someone not remote is "no location".
        assertEquals("NONE", AttendanceService.checkInLocation(r, OFFICE, false).getPlace());
    }
}
