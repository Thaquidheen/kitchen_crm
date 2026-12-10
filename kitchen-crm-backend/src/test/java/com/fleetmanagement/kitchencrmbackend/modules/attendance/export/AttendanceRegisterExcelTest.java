package com.fleetmanagement.kitchencrmbackend.modules.attendance.export;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LocationDto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** How times and places read in the exported register. */
class AttendanceRegisterExcelTest {

    @Test
    void timesAreTwelveHour() {
        assertEquals("9:42 AM", AttendanceRegisterExcel.clock("09:42"));
        assertEquals("9:50 PM", AttendanceRegisterExcel.clock("21:50"));
        assertEquals("12:00 PM", AttendanceRegisterExcel.clock("12:00"));
        assertEquals("12:15 AM", AttendanceRegisterExcel.clock("00:15"));
        assertEquals("", AttendanceRegisterExcel.clock(null));
        assertEquals("", AttendanceRegisterExcel.clock(" "));
        assertEquals("odd", AttendanceRegisterExcel.clock("odd"));
    }

    @Test
    void ownHoursAndRemoteNextToTheName() {
        assertEquals("Own hours 12:00 PM–9:00 PM", AttendanceRegisterExcel.hoursText("12:00", "21:00", false));
        assertEquals("Own hours 12:00 PM–9:00 PM · Remote", AttendanceRegisterExcel.hoursText("12:00", "21:00", true));
        assertEquals("Remote", AttendanceRegisterExcel.hoursText(null, null, true));
        assertEquals("", AttendanceRegisterExcel.hoursText(null, null, null));
    }

    @Test
    void aRemotePlaceReadsRemote() {
        LocationDto l = new LocationDto();
        l.setPlace("REMOTE");
        assertEquals("Remote", AttendanceRegisterExcel.placeText(l));
    }
}
