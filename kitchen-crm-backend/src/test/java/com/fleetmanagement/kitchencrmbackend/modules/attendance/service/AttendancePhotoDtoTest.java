package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** How a day's photos reach the screens. */
class AttendancePhotoDtoTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 14);

    private static AttendanceRecord record() {
        AttendanceRecord r = new AttendanceRecord();
        r.setWorkDate(DAY);
        r.setCheckInAt(DAY.atTime(9, 40));
        return r;
    }

    @Test
    void aPhotoIsItsIdAndWithoutOneTheReason() {
        AttendanceRecord r = record();
        r.setCheckInPhotoId(12L);
        assertEquals(12L, AttendanceService.checkInPhoto(r).getId());
        assertNull(AttendanceService.checkInPhoto(r).getIssue());
        r.setCheckInPhotoId(null);
        r.setCheckInPhotoIssue("DENIED");
        assertNull(AttendanceService.checkInPhoto(r).getId());
        assertEquals("DENIED", AttendanceService.checkInPhoto(r).getIssue());
    }

    @Test
    void aDayFromBeforePhotosOrSetByHandSaysNothing() {
        assertNull(AttendanceService.checkInPhoto(record()));
        assertNull(AttendanceService.checkInPhoto(null));
        assertNull(AttendanceService.checkOutPhoto(null));
    }

    @Test
    void theCheckOutPhotoOnlyWithACheckOut() {
        AttendanceRecord r = record();
        r.setCheckOutPhotoId(13L);
        assertNull(AttendanceService.checkOutPhoto(r));
        r.setCheckOutAt(DAY.atTime(18, 30));
        assertEquals(13L, AttendanceService.checkOutPhoto(r).getId());
    }
}
