package com.fleetmanagement.kitchencrmbackend.modules.attendance.export;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LocationDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.RegisterDto;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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

    @Test
    void checkInTimesAreRealTimesShownTwelveHour() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            CellStyle clock = wb.createCellStyle();
            clock.setDataFormat(wb.createDataFormat().getFormat("h:mm AM/PM"));
            Row row = wb.createSheet().createRow(0);
            AttendanceRegisterExcel.time(row, 0, "21:50", clock);
            AttendanceRegisterExcel.time(row, 1, "09:05", clock);
            AttendanceRegisterExcel.time(row, 2, null, clock);
            AttendanceRegisterExcel.time(row, 3, "odd", clock);
            assertEquals(CellType.NUMERIC, row.getCell(0).getCellType());
            assertEquals((21 * 60 + 50) / 1440d, row.getCell(0).getNumericCellValue(), 1e-9);
            DataFormatter f = new DataFormatter(java.util.Locale.ENGLISH);
            assertEquals("9:50 PM", f.formatCellValue(row.getCell(0)));
            assertEquals("9:05 AM", f.formatCellValue(row.getCell(1)));
            // 9:05 AM sorts before 9:50 PM as numbers, unlike the texts "9:50 PM" and "10:05 AM".
            assertEquals(true, row.getCell(1).getNumericCellValue() < row.getCell(0).getNumericCellValue());
            assertNull(row.getCell(2));
            assertEquals("odd", row.getCell(3).getStringCellValue());
        }
    }

    @Test
    void theNameCarriesInactiveAndOwnHours() {
        RegisterDto.Staff s = new RegisterDto.Staff();
        s.setName("Jumaila");
        assertEquals("Jumaila", AttendanceRegisterExcel.staffLabel(s));
        s.setWorkStart("12:00");
        s.setWorkEnd("21:00");
        s.setRemote(true);
        assertEquals("Jumaila (Own hours 12:00 PM–9:00 PM · Remote)", AttendanceRegisterExcel.staffLabel(s));
        s.setActive(false);
        assertEquals("Jumaila (inactive) (Own hours 12:00 PM–9:00 PM · Remote)", AttendanceRegisterExcel.staffLabel(s));
    }
}
