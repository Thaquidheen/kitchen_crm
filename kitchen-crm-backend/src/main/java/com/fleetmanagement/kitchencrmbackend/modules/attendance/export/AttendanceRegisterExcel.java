package com.fleetmanagement.kitchencrmbackend.modules.attendance.export;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceDayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceTotalsDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LocationDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.RegisterDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatus;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.common.usermodel.HyperlinkType;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Hyperlink;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The monthly register as an Excel file, for salary. "Register" has one row per staff member, one
 * column per day with the day's short code, and the totals; "Times" has one row per person per day
 * so far, with the times, the hours, where each check-in and check-out was done from and any
 * correction. Built from the same RegisterDto the screen
 * shows, so the file and the page can never disagree.
 */
public final class AttendanceRegisterExcel {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    /** 12-hour times, as on the screens: "9:42 AM". */
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd-MM-yyyy h:mm a", Locale.ENGLISH);
    private static final String[] TOTALS = {"Present", "Half day", "Late", "No check-out", "Absent", "Leave",
            "Half leave", "Holiday", "Weekly off", "Hours", "Outside office", "No location"};
    private static final String[][] LEGEND = {
            {"P", "Present"}, {"L", "Late"}, {"HD", "Half day"}, {"NC", "No check-out"}, {"IN", "Working now"},
            {"A", "Absent"}, {"LV", "Leave"}, {"½LV", "Half day leave"}, {"H", "Holiday"}, {"WO", "Weekly off"},
            {"—", "Not counted: before attendance started or the account existed, or after the person left"},
    };

    private AttendanceRegisterExcel() {
    }

    public static byte[] build(RegisterDto register) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle head = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            head.setFont(bold);
            head.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            head.setBorderBottom(BorderStyle.THIN);
            head.setAlignment(HorizontalAlignment.CENTER);
            CellStyle hours = wb.createCellStyle();
            hours.setDataFormat(wb.createDataFormat().getFormat("0.00"));
            Map<DayStatus, CellStyle> codeStyles = codeStyles(wb);

            // Check-in and check-out as real times (they sort and filter), shown 12-hour.
            CellStyle clock = wb.createCellStyle();
            clock.setDataFormat(wb.createDataFormat().getFormat("h:mm AM/PM"));
            clock.setAlignment(HorizontalAlignment.RIGHT);

            CellStyle link = wb.createCellStyle();
            Font blue = wb.createFont();
            blue.setUnderline(Font.U_SINGLE);
            blue.setColor(IndexedColors.BLUE.getIndex());
            link.setFont(blue);

            register(wb.createSheet("Register"), register, head, hours, codeStyles);
            times(wb.createSheet("Times"), register, head, hours, clock, link);

            wb.setActiveSheet(0);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void register(Sheet sheet, RegisterDto register, CellStyle head, CellStyle hours,
                                 Map<DayStatus, CellStyle> codeStyles) {
        List<LocalDate> days = register.getDays();
        // Two header rows: the day of the month, and under it the day of the week.
        Row top = sheet.createRow(0);
        Row week = sheet.createRow(1);
        text(top, 0, "Staff", head);
        text(top, 1, "Type", head);
        text(week, 0, "", head);
        text(week, 1, "", head);
        for (int i = 0; i < days.size(); i++) {
            LocalDate d = days.get(i);
            text(top, 2 + i, String.valueOf(d.getDayOfMonth()), head);
            text(week, 2 + i, d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH).substring(0, 2), head);
            sheet.setColumnWidth(2 + i, 5 * 256);
        }
        int totalsAt = 2 + days.size();
        for (int i = 0; i < TOTALS.length; i++) {
            text(top, totalsAt + i, TOTALS[i], head);
            text(week, totalsAt + i, "", head);
            sheet.setColumnWidth(totalsAt + i, 12 * 256);
        }
        // Wide enough for the longest name with its own hours ("Jumaila (Own hours 12:00 PM–9:00 PM · Remote)").
        int widest = 24;
        for (RegisterDto.Staff s : register.getStaff()) {
            widest = Math.max(widest, staffLabel(s).length() + 2);
        }
        sheet.setColumnWidth(0, Math.min(widest, 60) * 256);
        sheet.setColumnWidth(1, 14 * 256);

        int r = 2;
        for (RegisterDto.Staff s : register.getStaff()) {
            Row row = sheet.createRow(r++);
            row.createCell(0).setCellValue(staffLabel(s));
            row.createCell(1).setCellValue(s.getStaffTypeLabel() == null ? "" : s.getStaffTypeLabel());
            for (int i = 0; i < s.getDays().size(); i++) {
                AttendanceDayDto day = s.getDays().get(i);
                DayStatus status = DayStatus.valueOf(day.getStatus());
                Cell cell = row.createCell(2 + i);
                cell.setCellValue(status.code());
                CellStyle style = codeStyles.get(status);
                if (style != null) {
                    cell.setCellStyle(style);
                }
            }
            AttendanceTotalsDto t = s.getTotals();
            int[] counts = {t.getPresent(), t.getHalfDay(), t.getLate(), t.getNoCheckout(), t.getAbsent(),
                    t.getLeave(), t.getHalfLeave(), t.getHoliday(), t.getWeeklyOff()};
            for (int i = 0; i < counts.length; i++) {
                row.createCell(totalsAt + i).setCellValue(counts[i]);
            }
            Cell h = row.createCell(totalsAt + counts.length);
            h.setCellValue(t.getHours() == null ? 0 : t.getHours().doubleValue());
            h.setCellStyle(hours);
            row.createCell(totalsAt + counts.length + 1).setCellValue(t.getOutsideOffice());
            row.createCell(totalsAt + counts.length + 2).setCellValue(t.getNoLocation());
        }

        // The codes, under the table, so the printed sheet explains itself.
        r++;
        sheet.createRow(r++).createCell(0).setCellValue("Codes");
        for (String[] entry : LEGEND) {
            Row row = sheet.createRow(r++);
            row.createCell(0).setCellValue(entry[0]);
            row.createCell(1).setCellValue(entry[1]);
        }
        sheet.createRow(r).createCell(0).setCellValue(
                "Present counts every full day worked, late days and days without check-out included; "
                        + "Late and No check-out say how many of the days worked were so. "
                        + "Outside office and No location count check-ins (see the Times sheet for where); "
                        + "a remote check-in is neither. Times are on the office clock (India time).");
        sheet.createFreezePane(2, 2);
    }

    private static void times(Sheet sheet, RegisterDto register, CellStyle head, CellStyle hours, CellStyle clock,
                              CellStyle link) {
        String[] columns = {"Staff", "Date", "Day", "Check in", "Check out", "Hours", "Status", "Late",
                "Check-in note", "Check-out note", "Corrected by", "Corrected on", "Correction reason",
                "Check-in place", "Check-in map", "Check-out place", "Check-out map"};
        Row top = sheet.createRow(0);
        for (int c = 0; c < columns.length; c++) {
            text(top, c, columns[c], head);
            sheet.setColumnWidth(c, (c == 0 || c >= 8 ? 24 : 12) * 256);
        }
        int r = 1;
        for (RegisterDto.Staff s : register.getStaff()) {
            for (AttendanceDayDto day : s.getDays()) {
                DayStatus status = DayStatus.valueOf(day.getStatus());
                // Only days that have happened for this person.
                if (status == DayStatus.FUTURE || status == DayStatus.BEFORE_START || status == DayStatus.AFTER_END) {
                    continue;
                }
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(s.getName() == null ? "" : s.getName());
                row.createCell(1).setCellValue(day.getDate().format(DATE));
                row.createCell(2).setCellValue(day.getDate().getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
                time(row, 3, day.getCheckInAt(), clock);
                time(row, 4, day.getCheckOutAt(), clock);
                BigDecimal h = day.getHours();
                if (h != null) {
                    Cell cell = row.createCell(5);
                    cell.setCellValue(h.doubleValue());
                    cell.setCellStyle(hours);
                }
                row.createCell(6).setCellValue(label(status, day));
                row.createCell(7).setCellValue(Boolean.TRUE.equals(day.getLate()) ? "Yes" : "");
                row.createCell(8).setCellValue(orEmpty(day.getCheckInNote()));
                row.createCell(9).setCellValue(orEmpty(day.getCheckOutNote()));
                row.createCell(10).setCellValue(orEmpty(day.getCorrectedByName()));
                row.createCell(11).setCellValue(day.getCorrectedAt() == null ? ""
                        : day.getCorrectedAt().format(DATE_TIME));
                row.createCell(12).setCellValue(orEmpty(day.getCorrectionReason()));
                place(row, 13, day.getCheckInLocation(), link);
                place(row, 15, day.getCheckOutLocation(), link);
            }
        }
        sheet.createFreezePane(1, 1);
    }

    /** Where a check-in or check-out was done from, in words, and a link to it on a map. */
    private static void place(Row row, int column, LocationDto location, CellStyle link) {
        if (location == null) {
            return;
        }
        row.createCell(column).setCellValue(placeText(location));
        if (location.getLatitude() == null || location.getLongitude() == null) {
            return;
        }
        String at = String.format(Locale.ROOT, "%.6f,%.6f", location.getLatitude(), location.getLongitude());
        Cell cell = row.createCell(column + 1);
        cell.setCellValue(location.getAccuracyMeters() == null ? at : at + " (±" + location.getAccuracyMeters() + " m)");
        Hyperlink hyperlink = row.getSheet().getWorkbook().getCreationHelper().createHyperlink(HyperlinkType.URL);
        hyperlink.setAddress("https://www.google.com/maps?q=" + at);
        cell.setHyperlink(hyperlink);
        cell.setCellStyle(link);
    }

    static String placeText(LocationDto location) {
        String place = location.getPlace() == null ? "" : location.getPlace();
        return switch (place) {
            case "OFFICE" -> "Office";
            case "OUTSIDE" -> "Outside office" + (location.getDistanceMeters() == null ? ""
                    : " (" + distanceText(location.getDistanceMeters()) + " away)");
            case "NO_OFFICE" -> "Location kept (no office location set)";
            case "NONE" -> "No location: " + issueText(location.getIssue());
            case "REMOTE" -> "Remote";
            default -> "";
        };
    }

    /**
     * "21:50" (the screens' wire format) as an Excel time shown "9:50 PM", so the column sorts and
     * filters by time; nothing for none; text it cannot read is written as it is.
     */
    static void time(Row row, int column, String hhmm, CellStyle style) {
        if (hhmm == null || hhmm.isBlank()) {
            return;
        }
        Cell cell = row.createCell(column);
        try {
            cell.setCellValue(java.time.LocalTime.parse(hhmm.trim()).toSecondOfDay() / 86_400d);
            cell.setCellStyle(style);
        } catch (java.time.format.DateTimeParseException e) {
            cell.setCellValue(hhmm);
        }
    }

    /** "21:50" (the screens' wire format) as "9:50 PM"; '' for none, the text as it is otherwise. */
    static String clock(String hhmm) {
        if (hhmm == null || hhmm.isBlank()) {
            return "";
        }
        try {
            return java.time.LocalTime.parse(hhmm.trim()).format(CLOCK);
        } catch (java.time.format.DateTimeParseException e) {
            return hhmm;
        }
    }

    /** The name, "(inactive)" when they left, and their own hours / Remote when not on the office hours. */
    static String staffLabel(RegisterDto.Staff s) {
        String name = s.getName() == null ? "" : s.getName();
        String ownHours = hoursText(s.getWorkStart(), s.getWorkEnd(), s.getRemote());
        String label = Boolean.FALSE.equals(s.getActive()) ? name + " (inactive)" : name;
        return ownHours.isEmpty() ? label : label + " (" + ownHours + ")";
    }

    /** "Own hours 12:00 PM–9:00 PM · Remote" for someone not on the office hours; '' otherwise. */
    static String hoursText(String workStart, String workEnd, Boolean remote) {
        String own = workStart != null && workEnd != null ? "Own hours " + clock(workStart) + "–" + clock(workEnd) : "";
        String away = Boolean.TRUE.equals(remote) ? "Remote" : "";
        return own.isEmpty() ? away : away.isEmpty() ? own : own + " · " + away;
    }

    static String distanceText(int metres) {
        return metres < 1000 ? metres + " m" : String.format(Locale.ROOT, "%.1f km", metres / 1000d);
    }

    private static String issueText(String issue) {
        if (issue == null) {
            return "not given";
        }
        return switch (issue) {
            case "DENIED" -> "location blocked on the phone";
            case "UNAVAILABLE" -> "GPS off or no signal";
            case "TIMEOUT" -> "the phone took too long";
            case "UNSUPPORTED" -> "the browser has no location";
            case "NOT_SENT" -> "an older screen, not asked";
            case "INVALID" -> "the phone sent a wrong position";
            default -> issue;
        };
    }

    /** The status in words, with the holiday's name when there is one. */
    private static String label(DayStatus status, AttendanceDayDto day) {
        String text = switch (status) {
            case IN -> "Working now";
            case PRESENT -> "Present";
            case LATE -> "Late";
            case HALF_DAY -> "Half day";
            case NO_CHECKOUT -> "No check-out";
            case LEAVE -> "Leave";
            case HALF_LEAVE -> "Half day leave";
            case HOLIDAY -> "Holiday";
            case WEEKLY_OFF -> "Weekly off";
            case NOT_IN_YET -> "Not in yet";
            case ABSENT -> "Absent";
            default -> "";
        };
        return status == DayStatus.HOLIDAY && day.getHolidayName() != null ? text + " (" + day.getHolidayName() + ")" : text;
    }

    /** A fill colour per code, matching the screen's legend in spirit (Excel has a fixed palette). */
    private static Map<DayStatus, CellStyle> codeStyles(XSSFWorkbook wb) {
        Map<DayStatus, IndexedColors> colours = new EnumMap<>(DayStatus.class);
        colours.put(DayStatus.PRESENT, IndexedColors.LIGHT_GREEN);
        colours.put(DayStatus.IN, IndexedColors.LIGHT_GREEN);
        colours.put(DayStatus.LATE, IndexedColors.LIGHT_ORANGE);
        colours.put(DayStatus.HALF_DAY, IndexedColors.GOLD);
        colours.put(DayStatus.NO_CHECKOUT, IndexedColors.LIGHT_YELLOW);
        colours.put(DayStatus.ABSENT, IndexedColors.ROSE);
        colours.put(DayStatus.LEAVE, IndexedColors.LIGHT_CORNFLOWER_BLUE);
        colours.put(DayStatus.HALF_LEAVE, IndexedColors.PALE_BLUE);
        colours.put(DayStatus.HOLIDAY, IndexedColors.LAVENDER);
        colours.put(DayStatus.WEEKLY_OFF, IndexedColors.GREY_25_PERCENT);
        Map<DayStatus, CellStyle> styles = new EnumMap<>(DayStatus.class);
        for (DayStatus status : DayStatus.values()) {
            CellStyle style = wb.createCellStyle();
            style.setAlignment(HorizontalAlignment.CENTER);
            IndexedColors colour = colours.get(status);
            if (colour != null) {
                style.setFillForegroundColor(colour.getIndex());
                style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            styles.put(status, style);
        }
        return styles;
    }

    private static void text(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
