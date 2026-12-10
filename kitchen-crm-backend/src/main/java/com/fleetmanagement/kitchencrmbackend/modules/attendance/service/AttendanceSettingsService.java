package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceSettingsDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceSettingsRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.HolidayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.HolidayRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.OfficeLocationRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceHoliday;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceHolidayRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceRecordRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Office;
import com.fleetmanagement.kitchencrmbackend.modules.settings.entity.SystemSetting;
import com.fleetmanagement.kitchencrmbackend.modules.settings.repository.SystemSettingRepository;
import com.fleetmanagement.kitchencrmbackend.modules.settings.service.SystemSettingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The office rules for attendance and the holiday list: the administrator's Settings tab. The rules
 * are kept in system_settings under attendance.* like the other settings of the application, and read
 * with their defaults while unset, so nothing has to be seeded. The same goes for the day attendance
 * started: unset, it is the first day anybody checked in.
 */
@Service
public class AttendanceSettingsService {

    static final String OFFICE_START = "attendance.office_start";
    static final String OFFICE_END = "attendance.office_end";
    static final String LATE_AFTER_MINUTES = "attendance.late_after_minutes";
    static final String HALF_DAY_HOURS = "attendance.half_day_hours";
    static final String WEEKLY_OFF = "attendance.weekly_off";
    static final String START_DATE = "attendance.start_date";
    static final String OFFICE_LAT = "attendance.office_lat";
    static final String OFFICE_LNG = "attendance.office_lng";
    static final String OFFICE_RADIUS = "attendance.office_radius_m";
    static final String PAID_LEAVE_DAYS = "attendance.paid_leave_days";

    /** Accepts 9:30 as well as 09:30; always written back as 09:30. */
    static final DateTimeFormatter TIME_IN = DateTimeFormatter.ofPattern("H:mm");
    static final DateTimeFormatter TIME_OUT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY_TEXT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    @Autowired
    private SystemSettingService systemSettingService;
    @Autowired
    private SystemSettingRepository systemSettingRepository;
    @Autowired
    private AttendanceHolidayRepository holidayRepository;
    @Autowired
    private AttendanceRecordRepository recordRepository;

    // ------------------------------------------------------------------ reading

    /**
     * The rules in force. A stored value that cannot be read (edited by hand in the database) falls
     * back to its default rather than breaking every attendance screen.
     */
    @Transactional(readOnly = true)
    public AttendanceRules rules() {
        AttendanceRules d = AttendanceRules.DEFAULTS;
        LocalTime start = time(systemSettingService.getSettingValue(OFFICE_START, null), d.officeStart());
        LocalTime end = time(systemSettingService.getSettingValue(OFFICE_END, null), d.officeEnd());
        if (!start.isBefore(end)) {
            start = d.officeStart();
            end = d.officeEnd();
        }
        int late = number(systemSettingService.getSettingValue(LATE_AFTER_MINUTES, null), d.lateAfterMinutes(), 0, 240);
        int half = number(systemSettingService.getSettingValue(HALF_DAY_HOURS, null), d.halfDayHours(), 1, 12);
        String offText = systemSettingService.getSettingValue(WEEKLY_OFF, null);
        Set<DayOfWeek> off = offText == null ? d.weeklyOff() : days(offText);
        BigDecimal paidLeave = paidLeave(systemSettingService.getSettingValue(PAID_LEAVE_DAYS, null), d.paidLeaveDays());
        return new AttendanceRules(start, end, late, half, off, paidLeave);
    }

    /**
     * The day attendance started: days before it are not counted for anybody, so going live in the
     * middle of a month does not make every earlier day of it absent. The administrator's date when
     * set; otherwise the first day anybody has a record, or today while nobody has checked in yet (so
     * the day the first person checks in becomes the start by itself).
     */
    @Transactional(readOnly = true)
    public LocalDate startDate() {
        LocalDate chosen = storedStartDate();
        if (chosen != null) {
            return chosen;
        }
        LocalDate first = recordRepository.findFirstWorkDate();
        return first != null ? first : LocalDate.now();
    }

    /** The administrator's start date, or null while unset (or not a date: edited by hand). */
    private LocalDate storedStartDate() {
        return parseDate(systemSettingService.getSettingValue(START_DATE, null));
    }

    /**
     * The office check-in locations are compared with, or null while none is set (or what is stored
     * is not a place: edited by hand). The radius falls back to its default the same way.
     */
    @Transactional(readOnly = true)
    public Office officeLocation() {
        Double lat = decimal(systemSettingService.getSettingValue(OFFICE_LAT, null));
        Double lng = decimal(systemSettingService.getSettingValue(OFFICE_LNG, null));
        if (!LocationRules.valid(lat, lng)) {
            return null;
        }
        int radius = number(systemSettingService.getSettingValue(OFFICE_RADIUS, null), LocationRules.DEFAULT_RADIUS_M,
                LocationRules.MIN_RADIUS_M, LocationRules.MAX_RADIUS_M);
        return new Office(lat, lng, radius);
    }

    /** The radius in force, also while no office location is set (the form shows it). */
    private int officeRadius() {
        return number(systemSettingService.getSettingValue(OFFICE_RADIUS, null), LocationRules.DEFAULT_RADIUS_M,
                LocationRules.MIN_RADIUS_M, LocationRules.MAX_RADIUS_M);
    }

    @Transactional(readOnly = true)
    public AttendanceSettingsDto settings() {
        AttendanceRules r = rules();
        AttendanceSettingsDto dto = new AttendanceSettingsDto();
        // The server's today, so the screens never go by a browser whose clock or timezone is off.
        dto.setToday(LocalDate.now());
        dto.setStartDate(startDate());
        dto.setStartDateSet(storedStartDate() != null);
        dto.setOfficeStart(r.officeStart().format(TIME_OUT));
        dto.setOfficeEnd(r.officeEnd().format(TIME_OUT));
        dto.setLateAfterMinutes(r.lateAfterMinutes());
        dto.setHalfDayHours(r.halfDayHours());
        dto.setWeeklyOff(r.weeklyOff().stream().map(DayOfWeek::name).collect(Collectors.toList()));
        dto.setPaidLeaveDays(r.paidLeaveDays());
        Office office = officeLocation();
        if (office != null) {
            dto.setOfficeLatitude(office.latitude());
            dto.setOfficeLongitude(office.longitude());
        }
        dto.setOfficeRadiusMeters(officeRadius());
        List<HolidayDto> holidays = new ArrayList<>();
        for (AttendanceHoliday h : holidayRepository.findAllByOrderByHolidayDateAsc()) {
            holidays.add(new HolidayDto(h.getId(), h.getHolidayDate(), h.getName()));
        }
        dto.setHolidays(holidays);
        return dto;
    }

    // ------------------------------------------------------------------ the administrator's changes

    @Transactional
    public ApiResponse<AttendanceSettingsDto> saveRules(AttendanceSettingsRequest body) {
        if (body == null) {
            return ApiResponse.error("Nothing to save");
        }
        LocalTime start = parseTime(body.getOfficeStart());
        LocalTime end = parseTime(body.getOfficeEnd());
        if (start == null || end == null) {
            return ApiResponse.error("Give the office hours as times, like 9:30 AM and 6:30 PM");
        }
        if (!start.isBefore(end)) {
            return ApiResponse.error("The office has to start before it ends");
        }
        Integer late = body.getLateAfterMinutes();
        if (late == null || late < 0 || late > 240) {
            return ApiResponse.error("Late after is between 0 and 240 minutes");
        }
        // Late is judged within the day: start + grace has to stay before midnight.
        if (start.getHour() * 60 + start.getMinute() + late >= 24 * 60) {
            return ApiResponse.error("Office start plus the late minutes has to stay within the day");
        }
        Integer half = body.getHalfDayHours();
        if (half == null || half < 1 || half > 12) {
            return ApiResponse.error("Half-day hours are between 1 and 12");
        }
        Set<DayOfWeek> off = EnumSet.noneOf(DayOfWeek.class);
        if (body.getWeeklyOff() != null) {
            for (String day : body.getWeeklyOff()) {
                DayOfWeek d = dayOfWeek(day);
                if (d == null) {
                    return ApiResponse.error("Not a day of the week: " + day);
                }
                off.add(d);
            }
        }
        if (off.size() == 7) {
            return ApiResponse.error("At least one day of the week has to be a working day");
        }
        // Left out keeps the paid leave days as they are (an older screen).
        BigDecimal paidLeave = body.getPaidLeaveDays();
        if (paidLeave != null && paidLeaveProblem(paidLeave) != null) {
            return ApiResponse.error(paidLeaveProblem(paidLeave));
        }
        // Empty keeps the start as it is; a date has to be one that has come.
        LocalDate attendanceStart = null;
        String startText = body.getStartDate();
        if (startText != null && !startText.isBlank()) {
            attendanceStart = parseDate(startText);
            if (attendanceStart == null) {
                return ApiResponse.error("The attendance start date looks like 2026-12-01");
            }
            if (attendanceStart.isAfter(LocalDate.now())) {
                return ApiResponse.error("Attendance cannot start on a day that has not come yet");
            }
        }
        put(OFFICE_START, start.format(TIME_OUT), "Attendance: when the working day starts (HH:mm)");
        put(OFFICE_END, end.format(TIME_OUT), "Attendance: when the working day ends (HH:mm)");
        put(LATE_AFTER_MINUTES, String.valueOf(late), "Attendance: minutes after office start before a check-in is late");
        put(HALF_DAY_HOURS, String.valueOf(half), "Attendance: a day with fewer hours than this is a half day");
        // Empty means "no weekly off" and is stored as such, so it does not fall back to Sunday.
        put(WEEKLY_OFF, off.stream().map(DayOfWeek::name).collect(Collectors.joining(",")),
                "Attendance: days the office is closed every week (comma list)");
        if (paidLeave != null) {
            put(PAID_LEAVE_DAYS, plain(paidLeave),
                    "Attendance: paid leave days a month for everyone without their own number (whole or half days)");
        }
        // The form always sends the date it shows. While none was chosen that is the automatic one
        // (the first check-in, or today): stored as it stands it would stop following the first
        // check-in, so only a date the administrator actually changed, or one already chosen, is kept.
        if (attendanceStart != null && (storedStartDate() != null || !attendanceStart.equals(startDate()))) {
            put(START_DATE, attendanceStart.toString(), "Attendance: days before this date are not counted (yyyy-MM-dd)");
        }
        return ApiResponse.success("Attendance rules saved", settings());
    }

    /**
     * Sets the office's position and radius, or clears the position (latitude and longitude both
     * empty). Check-ins are compared with it when they are shown, so setting it also sorts the
     * check-ins made before it into office and outside.
     */
    @Transactional
    public ApiResponse<AttendanceSettingsDto> saveOfficeLocation(OfficeLocationRequest body) {
        if (body == null) {
            return ApiResponse.error("Nothing to save");
        }
        Double lat = body.getLatitude();
        Double lng = body.getLongitude();
        if (lat == null && lng == null) {
            put(OFFICE_LAT, "", "Attendance: the office's latitude, for check-in locations");
            put(OFFICE_LNG, "", "Attendance: the office's longitude, for check-in locations");
            return ApiResponse.success("Office location removed", settings());
        }
        if (!LocationRules.valid(lat, lng)) {
            return ApiResponse.error("Give the office's latitude (-90 to 90) and longitude (-180 to 180)");
        }
        Integer radius = body.getRadiusMeters();
        if (radius == null) {
            radius = LocationRules.DEFAULT_RADIUS_M;
        }
        if (radius < LocationRules.MIN_RADIUS_M || radius > LocationRules.MAX_RADIUS_M) {
            return ApiResponse.error("The office radius is between " + LocationRules.MIN_RADIUS_M + " and "
                    + LocationRules.MAX_RADIUS_M + " metres");
        }
        put(OFFICE_LAT, String.valueOf(round6(lat)), "Attendance: the office's latitude, for check-in locations");
        put(OFFICE_LNG, String.valueOf(round6(lng)), "Attendance: the office's longitude, for check-in locations");
        put(OFFICE_RADIUS, String.valueOf(radius), "Attendance: metres from the office that still count as the office");
        return ApiResponse.success("Office location saved", settings());
    }

    private static double round6(double degrees) {
        return Math.round(degrees * 1_000_000d) / 1_000_000d;
    }

    @Transactional
    public ApiResponse<AttendanceSettingsDto> addHoliday(HolidayRequest body) {
        LocalDate date = body == null ? null : parseDate(body.getDate());
        if (date == null) {
            return ApiResponse.error("Choose the holiday's date");
        }
        String name = body.getName() == null ? "" : body.getName().trim();
        if (name.isEmpty()) {
            return ApiResponse.error("Give the holiday a name");
        }
        if (name.length() > 120) {
            return ApiResponse.error("A holiday's name is at most 120 characters");
        }
        AttendanceHoliday existing = holidayRepository.findByHolidayDate(date).orElse(null);
        if (existing != null) {
            return ApiResponse.error(date.format(DAY_TEXT) + " is already a holiday (" + existing.getName() + ")");
        }
        AttendanceHoliday h = new AttendanceHoliday();
        h.setHolidayDate(date);
        h.setName(name);
        h.setCreatedAt(LocalDateTime.now());
        holidayRepository.save(h);
        return ApiResponse.success(name + " added", settings());
    }

    @Transactional
    public ApiResponse<AttendanceSettingsDto> deleteHoliday(Long id) {
        AttendanceHoliday h = id == null ? null : holidayRepository.findById(id).orElse(null);
        if (h == null) {
            return ApiResponse.error(HOLIDAY_NOT_FOUND);
        }
        holidayRepository.delete(h);
        return ApiResponse.success(h.getName() + " removed", settings());
    }

    public static final String HOLIDAY_NOT_FOUND = "Holiday not found";

    // ------------------------------------------------------------------ helpers

    private void put(String key, String value, String description) {
        SystemSetting setting = systemSettingRepository.findBySettingKey(key).orElseGet(() -> {
            SystemSetting s = new SystemSetting();
            s.setSettingKey(key);
            s.setDescription(description);
            return s;
        });
        setting.setSettingValue(value);
        systemSettingRepository.save(setting);
    }

    /** "09:30" or "9:30" -> 09:30; anything else null. */
    static LocalTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(text.trim(), TIME_IN);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** "2026-12-25" -> the date; anything else null. */
    static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * What is wrong with a number of paid leave days a month, or null when it will do: 0 to 31, in
     * whole or half days. Shared with a staff member's own number.
     */
    static String paidLeaveProblem(BigDecimal days) {
        if (days == null || days.signum() < 0 || days.compareTo(new BigDecimal("31")) > 0) {
            return "Paid leave days a month are between 0 and 31";
        }
        if (days.multiply(new BigDecimal("2")).stripTrailingZeros().scale() > 0) {
            return "Paid leave is counted in whole or half days (like 2 or 1.5)";
        }
        return null;
    }

    /** "2", "1.5": no trailing zeros, no exponent. */
    static String plain(BigDecimal days) {
        BigDecimal d = days.stripTrailingZeros();
        return d.scale() < 0 ? d.setScale(0).toPlainString() : d.toPlainString();
    }

    /** A stored number of paid leave days, or the fallback when unset or not one (edited by hand). */
    static BigDecimal paidLeave(String stored, BigDecimal fallback) {
        if (stored == null || stored.isBlank()) {
            return fallback;
        }
        try {
            BigDecimal d = new BigDecimal(stored.trim());
            return paidLeaveProblem(d) == null ? d : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** A stored number with decimals, or null when unset, empty or not a number. */
    private static Double decimal(String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(stored.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static LocalTime time(String stored, LocalTime fallback) {
        LocalTime t = parseTime(stored);
        return t == null ? fallback : t;
    }

    private static int number(String stored, int fallback, int min, int max) {
        if (stored == null) {
            return fallback;
        }
        try {
            int n = Integer.parseInt(stored.trim());
            return n < min || n > max ? fallback : n;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** "SATURDAY,SUNDAY" -> those days; unknown words are skipped. Empty text is no weekly off. */
    private static Set<DayOfWeek> days(String text) {
        Set<DayOfWeek> out = parseDays(text);
        return out.size() == 7 ? AttendanceRules.DEFAULTS.weeklyOff() : out;
    }

    /** "SATURDAY,SUNDAY" -> those days, as stored; unknown words are skipped, "" is none. */
    static Set<DayOfWeek> parseDays(String text) {
        Set<DayOfWeek> out = EnumSet.noneOf(DayOfWeek.class);
        for (String part : text.split(",")) {
            DayOfWeek d = dayOfWeek(part);
            if (d != null) {
                out.add(d);
            }
        }
        return out;
    }

    static DayOfWeek dayOfWeek(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return DayOfWeek.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
