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

    @Test
    void theNameCarriesOwnDaysOffAndPaidLeave() {
        RegisterDto.Staff s = new RegisterDto.Staff();
        s.setName("Jumaila");
        s.setRemote(true);
        s.setOwnWeeklyOff(java.util.List.of("FRIDAY", "SATURDAY"));
        s.setOwnPaidLeaveDays(new java.math.BigDecimal("3.0"));
        assertEquals("Jumaila (Remote · Off Fri, Sat · 3 paid leave days a month)", AttendanceRegisterExcel.staffLabel(s));
        s.setRemote(false);
        s.setOwnWeeklyOff(java.util.List.of());
        s.setOwnPaidLeaveDays(new java.math.BigDecimal("1"));
        assertEquals("Jumaila (No weekly off · 1 paid leave day a month)", AttendanceRegisterExcel.staffLabel(s));
        s.setOwnWeeklyOff(null);
        s.setOwnPaidLeaveDays(new java.math.BigDecimal("1.5"));
        assertEquals("Jumaila (1.5 paid leave days a month)", AttendanceRegisterExcel.staffLabel(s));
    }

    @Test
    void theWholeFileCarriesLeaveWithoutPayAndAddresses() throws Exception {
        RegisterDto register = new RegisterDto();
        register.setMonth("2026-12");
        register.setToday(java.time.LocalDate.of(2026, 12, 10));
        for (java.time.LocalDate d = java.time.LocalDate.of(2026, 12, 1); d.getMonthValue() == 12; d = d.plusDays(1)) {
            register.getDays().add(d);
        }
        RegisterDto.Staff s = new RegisterDto.Staff();
        s.setName("Asha");
        s.setActive(true);
        com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceTotalsDto t =
                new com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceTotalsDto();
        t.setLeave(2);
        t.setUnpaidLeave(1);
        t.setAbsent(1);
        t.setPaidLeaveDays(new java.math.BigDecimal("2"));
        t.setPaidLeaveLeft(java.math.BigDecimal.ZERO);
        t.setLossOfPayDays(new java.math.BigDecimal("2"));
        s.setTotals(t);
        for (java.time.LocalDate d : register.getDays()) {
            com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceDayDto day =
                    new com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceDayDto();
            day.setDate(d);
            String status = d.getDayOfMonth() == 3 ? "LEAVE_UNPAID" : d.getDayOfMonth() == 4 ? "PRESENT"
                    : d.isAfter(register.getToday()) ? "FUTURE" : "LEAVE";
            day.setStatus(status);
            day.setCode(com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatus.valueOf(status).code());
            if (d.getDayOfMonth() == 4) {
                day.setCheckInAt("09:40");
                LocationDto in = new LocationDto();
                in.setPlace("OUTSIDE");
                in.setLatitude(9.9312);
                in.setLongitude(76.2673);
                in.setDistanceMeters(2400);
                in.setAddress("MG Road, Ernakulam, Kochi, Kerala, India");
                day.setCheckInLocation(in);
            }
            s.getDays().add(day);
        }
        register.getStaff().add(s);
        byte[] file = AttendanceRegisterExcel.build(register);
        try (XSSFWorkbook wb = new XSSFWorkbook(new java.io.ByteArrayInputStream(file))) {
            org.apache.poi.ss.usermodel.Sheet reg = wb.getSheet("Register");
            // the 3rd of the month is the 3rd day column after Staff and Type
            assertEquals("LOP", reg.getRow(2).getCell(2 + 2).getStringCellValue());
            assertEquals("LV", reg.getRow(2).getCell(2 + 0).getStringCellValue());
            // the totals: Present, Half day, Late, No check-out, Absent, Paid leave, Paid half leave, LOP, ...
            int totalsAt = 2 + register.getDays().size();
            assertEquals("Leave without pay", reg.getRow(0).getCell(totalsAt + 7).getStringCellValue());
            assertEquals(1, (int) reg.getRow(2).getCell(totalsAt + 7).getNumericCellValue());
            assertEquals("Loss of pay days", reg.getRow(0).getCell(totalsAt + 16).getStringCellValue());
            assertEquals(2.0, reg.getRow(2).getCell(totalsAt + 16).getNumericCellValue(), 1e-9);
            // Whole days read "2", not "2." (Excel shows a decimal point whenever the format has one).
            assertEquals("General", reg.getRow(2).getCell(totalsAt + 16).getCellStyle().getDataFormatString());
            String legend = "";
            for (Row row : reg) {
                if (row.getCell(0) != null && row.getCell(0).getCellType() == CellType.STRING) {
                    legend += row.getCell(0).getStringCellValue() + "|";
                }
            }
            assertEquals(true, legend.contains("LOP|") && legend.contains("½LOP|"));
            org.apache.poi.ss.usermodel.Sheet times = wb.getSheet("Times");
            assertEquals("Check-in address", times.getRow(0).getCell(14).getStringCellValue());
            Row fourth = null;
            for (Row row : times) {
                if (row.getCell(1) != null && "04-12-2026".equals(row.getCell(1).getStringCellValue())) {
                    fourth = row;
                }
            }
            assertEquals("Outside office (2.4 km away)", fourth.getCell(13).getStringCellValue());
            assertEquals("MG Road, Ernakulam, Kochi, Kerala, India", fourth.getCell(14).getStringCellValue());
            assertEquals("https://www.google.com/maps?q=9.931200,76.267300", fourth.getCell(15).getHyperlink().getAddress());
        }
    }
}
