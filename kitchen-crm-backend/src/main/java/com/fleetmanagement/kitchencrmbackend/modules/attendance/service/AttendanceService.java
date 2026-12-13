package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceDayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceTotalsDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.CheckRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.CorrectionRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.HolidayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveSummaryDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LocationDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.MyMonthDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.MyTodayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.PhotoDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.RegisterDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.TodayBoardRowDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceHoliday;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.LeaveRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceHolidayRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceRecordRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.LeaveRequestRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatus;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatusRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatusRules.Day;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatusRules.LeaveCover;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Fix;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Office;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LocationRules.Place;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PaidLeaveLedger;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PhotoRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PhotoRules.Shot;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.StaffHours;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceStaff.Person;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import com.fleetmanagement.kitchencrmbackend.security.ViewerScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Checking in and out, a person's own days, the Today board, the monthly register and corrections.
 * Every time comes from the server clock (the JVM runs in Asia/Kolkata like the rest of the
 * application), never from the browser. What a day counts as is decided by DayStatusRules alone.
 */
@Service
public class AttendanceService {

    public static final String NOT_STAFF = "The administrator does not check in: attendance is kept for staff only.";
    public static final String STAFF_NOT_FOUND = "Staff member not found";

    /** The wire format of every time the screens get (they cut and compare it). */
    static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    /** How a time reads in a message to a person: "9:42 AM". */
    public static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    static final DateTimeFormatter DAY_TEXT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final int NOTE_MAX = 255;

    @Autowired
    private AttendanceRecordRepository recordRepository;
    @Autowired
    private AttendanceHolidayRepository holidayRepository;
    @Autowired
    private LeaveRequestRepository leaveRepository;
    @Autowired
    private AttendanceSettingsService settingsService;
    @Autowired
    private AttendanceStaff staff;
    @Autowired
    private StaffHoursService staffHours;
    @Autowired
    private AttendancePlaces places;
    @Autowired
    private AttendancePhotos photos;
    @Autowired
    private PlatformTransactionManager transactionManager;

    /** Where the Today board puts each status: working now first, then those who came and went. */
    private static final Map<DayStatus, Integer> BOARD_ORDER = new HashMap<>();

    static {
        DayStatus[] order = {DayStatus.IN, DayStatus.LATE, DayStatus.PRESENT, DayStatus.HALF_DAY,
                DayStatus.NO_CHECKOUT, DayStatus.NOT_IN_YET, DayStatus.ABSENT, DayStatus.LEAVE,
                DayStatus.HALF_LEAVE, DayStatus.LEAVE_UNPAID, DayStatus.HALF_LEAVE_UNPAID, DayStatus.HOLIDAY,
                DayStatus.WEEKLY_OFF, DayStatus.BEFORE_START,
                DayStatus.AFTER_END, DayStatus.FUTURE};
        for (int i = 0; i < order.length; i++) {
            BOARD_ORDER.put(order[i], i);
        }
        // Checked in today and already gone: one group, ordered by check-in time below.
        BOARD_ORDER.put(DayStatus.PRESENT, BOARD_ORDER.get(DayStatus.LATE));
        BOARD_ORDER.put(DayStatus.HALF_DAY, BOARD_ORDER.get(DayStatus.LATE));
    }

    /** Seconds are kept, fractions are not: MySQL would round them and the stored time would drift. */
    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    // ------------------------------------------------------------------ the check-in button

    @Transactional(readOnly = true)
    public MyTodayDto myToday(UserPrincipal user) {
        LocalDateTime now = now();
        Person person = ViewerScope.isSuperAdmin(user) || user == null ? null : staff.one(user.getId());
        StaffHours own = person == null ? StaffHours.OFFICE : staffHours.of(person.id());
        // The person's own start and end when they have them; everything else is the office's.
        AttendanceRules rules = settingsService.rules().forPerson(own);
        MyTodayDto dto = new MyTodayDto();
        dto.setDate(now.toLocalDate());
        dto.setOfficeStart(rules.officeStart().format(HH_MM));
        dto.setOfficeEnd(rules.officeEnd().format(HH_MM));
        dto.setOwnHours(own.hasOwnHours());
        dto.setRemote(own.remote());
        if (person == null) {
            dto.setStaff(false);
            dto.setCanCheckIn(false);
            dto.setCanCheckOut(false);
            return dto;
        }
        LocalDate today = now.toLocalDate();
        // The month so far, not only today: whether today's leave is paid depends on the leave before it.
        MonthData data = monthData(today.withDayOfMonth(1), today, person.id());
        AttendanceRecord rec = data.record(person.id(), today);
        Day day = evaluate(person, today, data);
        DayStatus status = settle(day.status(), ledgerBefore(person, today, data));
        dto.setStaff(true);
        dto.setStatus(status.name());
        dto.setLate(day.late());
        dto.setCheckInAt(hhmm(checkIn(rec)));
        dto.setCheckOutAt(hhmm(checkOut(rec)));
        dto.setCheckInLocation(checkInLocation(rec, data.office));
        dto.setCheckOutLocation(checkOutLocation(rec, data.office));
        dto.setCheckInPhoto(checkInPhoto(rec));
        dto.setCheckOutPhoto(checkOutPhoto(rec));
        boolean in = checkIn(rec) != null;
        if (in) {
            LocalDateTime until = checkOut(rec) != null ? checkOut(rec) : now;
            dto.setHoursWorked(DayStatusRules.hoursOf(DayStatusRules.minutesBetween(checkIn(rec), until)));
        }
        dto.setCanCheckIn(!in);
        dto.setCanCheckOut(in);
        return dto;
    }

    /**
     * The first check-in of the day. Only the saving is a transaction (the day and its photo together): two taps at once both try to
     * insert, the database's unique (person, day) refuses the second, and that one is told it was
     * already done instead of getting an error.
     */
    public ApiResponse<MyTodayDto> checkIn(UserPrincipal user, CheckRequest body) {
        if (ViewerScope.isSuperAdmin(user)) {
            return ApiResponse.error(NOT_STAFF);
        }
        Person person = user == null ? null : staff.one(user.getId());
        if (person == null || !person.active()) {
            return ApiResponse.error(NOT_STAFF);
        }
        String cleanNote = clean(body == null ? null : body.getNote());
        if (cleanNote != null && cleanNote.length() > NOTE_MAX) {
            return ApiResponse.error("A note is at most " + NOTE_MAX + " characters");
        }
        // Never refused for its location: without one the reason is kept instead. Someone who works
        // remotely is not asked; that they were remote is kept on the check-in itself.
        Fix fix = staffHours.of(person.id()).remote() ? LocationRules.remote() : fix(body);
        // The same goes for the photo, which is asked of everyone, remote or not.
        Shot shot = shot(body);
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();
        AttendanceRecord rec = recordRepository.findByUserIdAndWorkDate(person.id(), today).orElse(null);
        if (rec != null && rec.getCheckInAt() != null) {
            return ApiResponse.error(alreadyIn(rec));
        }
        if (rec == null) {
            rec = new AttendanceRecord();
            rec.setUserId(person.id());
            rec.setWorkDate(today);
            rec.setCreatedAt(now);
        }
        rec.setCheckInAt(now);
        rec.setCheckInNote(cleanNote);
        rec.setCheckInLat(fix.latitude());
        rec.setCheckInLng(fix.longitude());
        rec.setCheckInAccuracyM(fix.accuracyMeters());
        rec.setCheckInLocationIssue(fix.issue());
        rec.setCheckInPhotoIssue(shot.issue());
        rec.setUpdatedAt(now);
        AttendanceRecord day = rec;
        Long recordId;
        try {
            recordId = new TransactionTemplate(transactionManager).execute(status -> {
                // The photo points at its day, so the day is written first and its photo's id after.
                AttendanceRecord saved = recordRepository.saveAndFlush(day);
                saved.setCheckInPhotoId(photos.keep(saved.getCheckInPhotoId(), saved.getId(), AttendancePhotos.IN, shot.image(), now));
                return saved.getId();
            });
        } catch (DataIntegrityViolationException e) {
            AttendanceRecord other = recordRepository.findByUserIdAndWorkDate(person.id(), today).orElse(null);
            if (other != null && other.getCheckInAt() != null) {
                return ApiResponse.error(alreadyIn(other));
            }
            throw e;
        }
        // The place in words is looked up afterwards, so the tap is not kept waiting on the map service.
        places.fillLater(recordId, true, fix.latitude(), fix.longitude());
        return ApiResponse.success("Checked in at " + now.format(CLOCK), myToday(user));
    }

    /** The last check-out of the day wins: checking out again moves the time. */
    @Transactional
    public ApiResponse<MyTodayDto> checkOut(UserPrincipal user, CheckRequest body) {
        if (ViewerScope.isSuperAdmin(user)) {
            return ApiResponse.error(NOT_STAFF);
        }
        Person person = user == null ? null : staff.one(user.getId());
        if (person == null || !person.active()) {
            return ApiResponse.error(NOT_STAFF);
        }
        String cleanNote = clean(body == null ? null : body.getNote());
        if (cleanNote != null && cleanNote.length() > NOTE_MAX) {
            return ApiResponse.error("A note is at most " + NOTE_MAX + " characters");
        }
        // Never refused for its location: without one the reason is kept instead. Remote: see checkIn.
        Fix fix = staffHours.of(person.id()).remote() ? LocationRules.remote() : fix(body);
        Shot shot = shot(body);
        LocalDateTime now = now();
        AttendanceRecord rec = held(person.id(), now.toLocalDate());
        if (rec == null || rec.getCheckInAt() == null) {
            return ApiResponse.error("You have not checked in today. Check in first.");
        }
        if (now.isBefore(rec.getCheckInAt())) {
            // Only possible after someone set today's check-in by hand to a later time.
            return ApiResponse.error("Your check-in today is set to " + rec.getCheckInAt().format(CLOCK)
                    + ", which is later than now. Ask the administrator to correct it.");
        }
        boolean again = rec.getCheckOutAt() != null;
        rec.setCheckOutAt(now);
        if (cleanNote != null) {
            rec.setCheckOutNote(cleanNote);
        }
        // Like the time, the location and the photo are the last check-out's.
        setCheckOutLocation(rec, fix);
        setCheckOutPhoto(rec, shot, now);
        rec.setUpdatedAt(now);
        recordRepository.save(rec);
        places.fillLater(rec.getId(), false, fix.latitude(), fix.longitude());
        String message = again ? "Check-out moved to " + now.format(CLOCK) : "Checked out at " + now.format(CLOCK);
        return ApiResponse.success(message, myToday(user));
    }

    /**
     * The person's day, kept to this transaction: a check-out from a second phone, or a correction,
     * waits for the first and then sees what it wrote, so the day never points at a photo the other
     * one removed. Looked up by its id, so a day that does not exist locks nothing.
     */
    private AttendanceRecord held(Long userId, LocalDate date) {
        Long id = recordRepository.findIdOf(userId, date);
        return id == null ? null : recordRepository.findHeldById(id).orElse(null);
    }

    private static Fix fix(CheckRequest body) {
        return body == null ? LocationRules.read(null, null, null, null)
                : LocationRules.read(body.getLatitude(), body.getLongitude(), body.getAccuracy(), body.getLocationIssue());
    }

    private static Shot shot(CheckRequest body) {
        return body == null ? PhotoRules.read(null, null) : PhotoRules.read(body.getPhoto(), body.getPhotoIssue());
    }

    private void setCheckOutPhoto(AttendanceRecord rec, Shot shot, LocalDateTime at) {
        rec.setCheckOutPhotoId(photos.keep(rec.getCheckOutPhotoId(), rec.getId(), AttendancePhotos.OUT, shot.image(), at));
        rec.setCheckOutPhotoIssue(shot.issue());
    }

    private static void setCheckOutLocation(AttendanceRecord rec, Fix fix) {
        rec.setCheckOutLat(fix.latitude());
        rec.setCheckOutLng(fix.longitude());
        rec.setCheckOutAccuracyM(fix.accuracyMeters());
        rec.setCheckOutLocationIssue(fix.issue());
        // A new position (or none): the old place in words no longer says where this check-out was.
        rec.setCheckOutPlace(null);
    }

    private static String alreadyIn(AttendanceRecord rec) {
        return "You already checked in today at " + rec.getCheckInAt().format(CLOCK);
    }

    // ------------------------------------------------------------------ one person's month

    @Transactional(readOnly = true)
    public ApiResponse<MyMonthDto> myMonth(UserPrincipal user, String monthText) {
        YearMonth month = parseMonth(monthText);
        if (month == null) {
            return ApiResponse.error(MONTH_FORMAT);
        }
        MyMonthDto dto = new MyMonthDto();
        dto.setMonth(month.toString());
        Person person = ViewerScope.isSuperAdmin(user) || user == null ? null : staff.one(user.getId());
        if (person == null) {
            dto.setStaff(false);
            return ApiResponse.success(dto);
        }
        dto.setStaff(true);
        MonthData data = monthData(month, person.id());
        AttendanceTotalsDto totals = new AttendanceTotalsDto();
        PaidLeaveLedger ledger = data.ledgerFor(person.id());
        int[] minutes = {0};
        for (LocalDate date = month.atDay(1); !date.isAfter(month.atEndOfMonth()); date = date.plusDays(1)) {
            dto.getDays().add(day(person, date, data, totals, minutes, ledger));
        }
        finish(totals, ledger, minutes[0]);
        dto.setTotals(totals);
        return ApiResponse.success(dto);
    }

    // ------------------------------------------------------------------ the Today board

    @Transactional(readOnly = true)
    public List<TodayBoardRowDto> todayBoard() {
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();
        // The month so far: whether someone's leave today is paid depends on their leave before it.
        MonthData data = monthData(today.withDayOfMonth(1), today, null);
        List<TodayBoardRowDto> rows = new ArrayList<>();
        Map<TodayBoardRowDto, LocalDateTime> checkedIn = new HashMap<>();
        for (Person p : staff.all().values()) {
            if (!p.active()) {
                continue;
            }
            AttendanceRecord rec = data.record(p.id(), today);
            LeaveRequest leave = data.leave(p.id(), today);
            Day day = evaluate(p, today, data);
            DayStatus status = settle(day.status(), ledgerBefore(p, today, data));
            StaffHours own = data.hoursOf(p.id());
            TodayBoardRowDto row = new TodayBoardRowDto();
            row.setUserId(p.id());
            row.setName(p.name());
            row.setStaffTypeLabel(p.staffTypeLabel());
            row.setStatus(status.name());
            row.setLate(day.late());
            row.setCheckInAt(hhmm(checkIn(rec)));
            row.setCheckOutAt(hhmm(checkOut(rec)));
            if (checkIn(rec) != null) {
                LocalDateTime until = checkOut(rec) != null ? checkOut(rec) : now;
                row.setHours(DayStatusRules.hoursOf(DayStatusRules.minutesBetween(checkIn(rec), until)));
                checkedIn.put(row, checkIn(rec));
            }
            row.setLeave(summary(leave));
            row.setCheckInLocation(checkInLocation(rec, data.office));
            row.setCheckOutLocation(checkOutLocation(rec, data.office));
            row.setCheckInPhoto(checkInPhoto(rec));
            row.setCheckOutPhoto(checkOutPhoto(rec));
            row.setWorkStart(own.hasOwnHours() ? own.start().format(HH_MM) : null);
            row.setWorkEnd(own.hasOwnHours() ? own.end().format(HH_MM) : null);
            row.setRemote(own.remote());
            row.setOwnWeeklyOff(own.hasOwnWeeklyOff() ? dayNames(own.weeklyOff()) : null);
            row.setOwnPaidLeaveDays(own.paidLeaveDays());
            rows.add(row);
        }
        rows.sort(Comparator.comparing((TodayBoardRowDto r) -> BOARD_ORDER.getOrDefault(DayStatus.valueOf(r.getStatus()), 99))
                .thenComparing(r -> checkedIn.getOrDefault(r, LocalDateTime.MAX))
                .thenComparing(r -> r.getName() == null ? "" : r.getName(), String.CASE_INSENSITIVE_ORDER));
        return rows;
    }

    // ------------------------------------------------------------------ the register

    @Transactional(readOnly = true)
    public ApiResponse<RegisterDto> register(String monthText) {
        YearMonth month = parseMonth(monthText);
        if (month == null) {
            return ApiResponse.error(MONTH_FORMAT);
        }
        return ApiResponse.success(register(month));
    }

    /**
     * Everyone's month. Active staff are always listed; someone made inactive since is listed only
     * when they have a check-in in the month, so last month's register still shows a person who left
     * after working part of it. Their days after the last check-in are a dash, not absent.
     */
    @Transactional(readOnly = true)
    public RegisterDto register(YearMonth month) {
        MonthData data = monthData(month, null);
        RegisterDto dto = new RegisterDto();
        dto.setMonth(month.toString());
        dto.setToday(data.now.toLocalDate());
        for (LocalDate date = month.atDay(1); !date.isAfter(month.atEndOfMonth()); date = date.plusDays(1)) {
            dto.getDays().add(date);
        }
        data.holidayRows.forEach(h -> dto.getHolidays().add(new HolidayDto(h.getId(), h.getHolidayDate(), h.getName())));
        List<Person> people = new ArrayList<>();
        for (Person p : staff.all().values()) {
            if (p.active() || data.records.containsKey(p.id())) {
                people.add(p);
            }
        }
        people.sort(Comparator.comparing((Person p) -> p.name() == null ? "" : p.name(), String.CASE_INSENSITIVE_ORDER));
        for (Person p : people) {
            RegisterDto.Staff row = new RegisterDto.Staff();
            row.setUserId(p.id());
            row.setName(p.name());
            row.setStaffTypeLabel(p.staffTypeLabel());
            row.setActive(p.active());
            StaffHours own = data.hoursOf(p.id());
            row.setWorkStart(own.hasOwnHours() ? own.start().format(HH_MM) : null);
            row.setWorkEnd(own.hasOwnHours() ? own.end().format(HH_MM) : null);
            row.setRemote(own.remote());
            row.setOwnWeeklyOff(own.hasOwnWeeklyOff() ? dayNames(own.weeklyOff()) : null);
            row.setOwnPaidLeaveDays(own.paidLeaveDays());
            AttendanceTotalsDto totals = new AttendanceTotalsDto();
            PaidLeaveLedger ledger = data.ledgerFor(p.id());
            int[] minutes = {0};
            for (LocalDate date : dto.getDays()) {
                row.getDays().add(day(p, date, data, totals, minutes, ledger));
            }
            finish(totals, ledger, minutes[0]);
            row.setTotals(totals);
            dto.getStaff().add(row);
        }
        return dto;
    }

    // ------------------------------------------------------------------ corrections

    /**
     * Sets or clears one person's times on one day, by hand, with a reason. Both times empty removes
     * the day's record. The person who did it, when and why are kept on the record.
     */
    @Transactional
    public ApiResponse<AttendanceDayDto> correct(CorrectionRequest body, UserPrincipal by) {
        if (body == null) {
            return ApiResponse.error("Nothing to save");
        }
        String reason = clean(body.getReason());
        if (reason == null) {
            return ApiResponse.error("Give a reason for the correction");
        }
        if (reason.length() > NOTE_MAX) {
            return ApiResponse.error("The reason is at most " + NOTE_MAX + " characters");
        }
        Person person = staff.one(body.getUserId());
        if (person == null) {
            return ApiResponse.error(STAFF_NOT_FOUND);
        }
        // Like deciding one's own leave: a register someone can rewrite for themselves proves nothing.
        if (by != null && person.id().equals(by.getId())) {
            return ApiResponse.error("Someone else has to correct your own attendance");
        }
        LocalDate date = AttendanceSettingsService.parseDate(body.getDate());
        if (date == null) {
            return ApiResponse.error("The date looks like 2026-12-03");
        }
        LocalDateTime now = now();
        if (date.isAfter(now.toLocalDate())) {
            return ApiResponse.error("Attendance cannot be set for a day that has not come yet");
        }
        String inText = clean(body.getCheckInAt());
        String outText = clean(body.getCheckOutAt());
        LocalTime in = AttendanceSettingsService.parseTime(inText);
        LocalTime out = AttendanceSettingsService.parseTime(outText);
        if ((inText != null && in == null) || (outText != null && out == null)) {
            return ApiResponse.error("Give the times like 9:30 AM");
        }
        AttendanceRecord rec = held(person.id(), date);
        if (in == null && out == null) {
            if (rec != null) {
                recordRepository.delete(rec);
                recordRepository.flush();
            }
            return ApiResponse.success("Attendance of " + person.name() + " on " + date.format(DAY_TEXT) + " cleared",
                    dayOf(person, date));
        }
        if (in == null) {
            return ApiResponse.error("Set the check-in time as well");
        }
        if (out != null && !out.isAfter(in)) {
            return ApiResponse.error("Check-out has to be after check-in");
        }
        LocalDateTime inAt = date.atTime(in);
        LocalDateTime outAt = out == null ? null : date.atTime(out);
        if (inAt.isAfter(now) || (outAt != null && outAt.isAfter(now))) {
            return ApiResponse.error("A time later than now cannot be set");
        }
        if (rec == null) {
            rec = new AttendanceRecord();
            rec.setUserId(person.id());
            rec.setWorkDate(date);
            rec.setCreatedAt(now);
        }
        rec.setCheckInAt(inAt);
        rec.setCheckOutAt(outAt);
        if (outAt == null) {
            // No check-out left, so no place it was done from and no photo of it either. A check-in or
            // check-out the person made keeps both when only its time is corrected; one set by hand
            // has none and shows none.
            setCheckOutLocation(rec, new Fix(null, null, null, null));
            if (rec.getId() != null) {
                setCheckOutPhoto(rec, new Shot(null, null), now);
            }
        }
        rec.setCorrectedByUserId(by != null ? by.getId() : null);
        rec.setCorrectedByName(by != null ? by.getName() : null);
        rec.setCorrectedAt(now);
        rec.setCorrectionReason(reason);
        rec.setUpdatedAt(now);
        recordRepository.saveAndFlush(rec);
        return ApiResponse.success("Attendance of " + person.name() + " on " + date.format(DAY_TEXT) + " saved",
                dayOf(person, date));
    }

    /**
     * One person's day as the register shows it, read fresh. The whole month is read: for someone
     * made inactive the day depends on their last check-in in it.
     */
    private AttendanceDayDto dayOf(Person person, LocalDate date) {
        MonthData data = monthData(YearMonth.from(date), person.id());
        return day(person, date, data, new AttendanceTotalsDto(), new int[]{0}, ledgerBefore(person, date, data));
    }

    // ------------------------------------------------------------------ shared

    static final String MONTH_FORMAT = "The month looks like 2026-12";

    /** "2026-12" -> that month; out-of-range years and anything else null. */
    static YearMonth parseMonth(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            YearMonth m = YearMonth.parse(text.trim());
            return m.getYear() < 2000 || m.getYear() > 2100 ? null : m;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Everything a range of days needs, read once: records, approved leave, holidays, the rules and
     * each person's own rules. The range starts on the first of a month ({@link #from}): which leave
     * days are paid is counted from there.
     */
    static final class MonthData {
        /** The office rules; see rulesFor for one person's. */
        final AttendanceRules rules;
        /** user id -> own hours / remote; someone missing keeps the office hours. */
        final Map<Long, StaffHours> hours = new HashMap<>();
        final LocalDateTime now;
        /** The first day of the range read. */
        final LocalDate from;
        /** The day attendance started (the Settings tab's, or the first check-in). */
        final LocalDate start;
        /** user id -> date -> record */
        final Map<Long, Map<LocalDate, AttendanceRecord>> records = new HashMap<>();
        /** user id -> approved leave touching the range */
        final Map<Long, List<LeaveRequest>> leaves = new HashMap<>();
        final Map<LocalDate, String> holidays = new HashMap<>();
        final List<AttendanceHoliday> holidayRows = new ArrayList<>();
        /** The office check-in locations are compared with; null while none is set. */
        final Office office;

        MonthData(AttendanceRules rules, LocalDateTime now, LocalDate from, LocalDate start, Office office) {
            this.office = office;
            this.rules = rules;
            this.now = now;
            this.from = from;
            this.start = start;
        }

        StaffHours hoursOf(Long userId) {
            return hours.getOrDefault(userId, StaffHours.OFFICE);
        }

        /** The rules one person's days are judged by: the office's, with whatever they have of their own. */
        AttendanceRules rulesFor(Long userId) {
            return rules.forPerson(hoursOf(userId));
        }

        /** A fresh month of paid leave for one person, under their rules. */
        PaidLeaveLedger ledgerFor(Long userId) {
            return new PaidLeaveLedger(rulesFor(userId).paidLeaveDays());
        }

        AttendanceRecord record(Long userId, LocalDate date) {
            Map<LocalDate, AttendanceRecord> byDate = records.get(userId);
            return byDate == null ? null : byDate.get(date);
        }

        LeaveRequest leave(Long userId, LocalDate date) {
            for (LeaveRequest l : leaves.getOrDefault(userId, List.of())) {
                if (l.covers(date)) {
                    return l;
                }
            }
            return null;
        }

        /**
         * For someone made inactive, the last day they count on: their last check-in in the range,
         * or the day before it when they have none. Null while they are active.
         */
        LocalDate lastDay(Person p) {
            if (p.active()) {
                return null;
            }
            LocalDate last = from.minusDays(1);
            for (Map.Entry<LocalDate, AttendanceRecord> e : records.getOrDefault(p.id(), Map.of()).entrySet()) {
                if (checkIn(e.getValue()) != null && e.getKey().isAfter(last)) {
                    last = e.getKey();
                }
            }
            return last;
        }
    }

    private MonthData monthData(YearMonth month, Long userId) {
        return monthData(month.atDay(1), month.atEndOfMonth(), userId);
    }

    /** For one person when userId is given, for everyone otherwise. */
    private MonthData monthData(LocalDate from, LocalDate to, Long userId) {
        MonthData data = new MonthData(settingsService.rules(), now(), from, settingsService.startDate(),
                settingsService.officeLocation());
        if (userId == null) {
            data.hours.putAll(staffHours.all());
        } else {
            data.hours.put(userId, staffHours.of(userId));
        }
        List<AttendanceRecord> recs = userId == null
                ? recordRepository.findByWorkDateBetween(from, to)
                : recordRepository.findByUserIdAndWorkDateBetween(userId, from, to);
        for (AttendanceRecord r : recs) {
            data.records.computeIfAbsent(r.getUserId(), k -> new HashMap<>()).put(r.getWorkDate(), r);
        }
        List<LeaveRequest> approved = userId == null
                ? leaveRepository.findOverlapping(Set.of(LeaveRequest.APPROVED), from, to)
                : leaveRepository.findOverlappingForUser(userId, Set.of(LeaveRequest.APPROVED), from, to);
        for (LeaveRequest l : approved) {
            data.leaves.computeIfAbsent(l.getUserId(), k -> new ArrayList<>()).add(l);
        }
        List<AttendanceHoliday> hs = new ArrayList<>(holidayRepository.findByHolidayDateBetween(from, to));
        hs.sort(Comparator.comparing(AttendanceHoliday::getHolidayDate));
        for (AttendanceHoliday h : hs) {
            data.holidays.put(h.getHolidayDate(), h.getName());
            data.holidayRows.add(h);
        }
        return data;
    }

    /** What one day counts as for one person, before the paid-or-not of leave is settled. */
    static Day evaluate(Person p, LocalDate date, MonthData data) {
        AttendanceRecord rec = data.record(p.id(), date);
        return DayStatusRules.evaluate(date, data.now, DayStatusRules.startOf(p.since(), data.start),
                data.lastDay(p), checkIn(rec), checkOut(rec), cover(data.leave(p.id(), date)),
                data.holidays.containsKey(date), data.rulesFor(p.id()));
    }

    /**
     * Leave settled against the month's paid days: LEAVE and HALF_LEAVE take their day or half day
     * from the ledger and become LEAVE_UNPAID / HALF_LEAVE_UNPAID when it does not fit. Any other
     * status is returned as it is. Days have to be settled in date order.
     */
    static DayStatus settle(DayStatus status, PaidLeaveLedger ledger) {
        if (status == DayStatus.LEAVE) {
            return ledger.take(PaidLeaveLedger.FULL_DAY) ? status : DayStatus.LEAVE_UNPAID;
        }
        if (status == DayStatus.HALF_LEAVE) {
            return ledger.take(PaidLeaveLedger.HALF_DAY) ? status : DayStatus.HALF_LEAVE_UNPAID;
        }
        return status;
    }

    /**
     * One person's paid leave of the month as it stands on the morning of a date: the days from the
     * first of the month ({@link MonthData#from}) up to the day before, replayed.
     */
    static PaidLeaveLedger ledgerBefore(Person p, LocalDate date, MonthData data) {
        PaidLeaveLedger ledger = data.ledgerFor(p.id());
        for (LocalDate d = data.from; d.isBefore(date); d = d.plusDays(1)) {
            settle(evaluate(p, d, data).status(), ledger);
        }
        return ledger;
    }

    /** The month's last numbers: hours, and the paid leave as the ledger has it. */
    static void finish(AttendanceTotalsDto t, PaidLeaveLedger ledger, int minutes) {
        t.setHours(DayStatusRules.hoursOf(minutes));
        t.setPaidLeaveDays(ledger.quota());
        t.setPaidLeaveTaken(ledger.paid());
        t.setPaidLeaveLeft(ledger.left());
        BigDecimal lossOfPay = BigDecimal.valueOf(t.getAbsent())
                .add(BigDecimal.valueOf(t.getUnpaidLeave()))
                .add(PaidLeaveLedger.HALF_DAY.multiply(BigDecimal.valueOf(t.getUnpaidHalfLeave())))
                .stripTrailingZeros();
        t.setLossOfPayDays(lossOfPay.scale() < 0 ? lossOfPay.setScale(0) : lossOfPay);
    }

    /** DayOfWeek names in week order. */
    static List<String> dayNames(Set<DayOfWeek> days) {
        return days.stream().sorted().map(DayOfWeek::name).collect(Collectors.toList());
    }

    /**
     * One day of one person, counted into the totals as it goes. Days of a month are passed in date
     * order with the same ledger, so leave is paid while the month's paid days last.
     */
    static AttendanceDayDto day(Person p, LocalDate date, MonthData data, AttendanceTotalsDto totals,
                                int[] minutes, PaidLeaveLedger ledger) {
        AttendanceRecord rec = data.record(p.id(), date);
        LeaveRequest leave = data.leave(p.id(), date);
        String holiday = data.holidays.get(date);
        Day day = evaluate(p, date, data);
        DayStatus status = settle(day.status(), ledger);
        AttendanceDayDto dto = new AttendanceDayDto();
        dto.setDate(date);
        dto.setStatus(status.name());
        dto.setCode(status.code());
        dto.setLate(day.late());
        dto.setHours(day.hours());
        dto.setHolidayName(holiday);
        dto.setLeave(summary(leave));
        dto.setCorrected(false);
        if (rec != null) {
            dto.setCheckInAt(hhmm(rec.getCheckInAt()));
            dto.setCheckOutAt(hhmm(rec.getCheckOutAt()));
            dto.setCheckInNote(rec.getCheckInNote());
            dto.setCheckOutNote(rec.getCheckOutNote());
            dto.setCheckInLocation(checkInLocation(rec, data.office));
            dto.setCheckOutLocation(checkOutLocation(rec, data.office));
            dto.setCheckInPhoto(checkInPhoto(rec));
            dto.setCheckOutPhoto(checkOutPhoto(rec));
            dto.setCorrected(rec.getCorrectedAt() != null);
            dto.setCorrectedByName(rec.getCorrectedByName());
            dto.setCorrectedAt(rec.getCorrectedAt());
            dto.setCorrectionReason(rec.getCorrectionReason());
        }
        count(totals, status, day);
        countPlace(totals, dto.getCheckInLocation());
        if (day.minutes() != null) {
            minutes[0] += day.minutes();
        }
        return dto;
    }

    /** See AttendanceTotalsDto for what each number holds. The status is the day's, settled (paid or not). */
    static void count(AttendanceTotalsDto t, DayStatus status, Day day) {
        switch (status) {
            case IN, PRESENT, LATE -> t.setPresent(t.getPresent() + 1);
            case NO_CHECKOUT -> {
                t.setPresent(t.getPresent() + 1);
                t.setNoCheckout(t.getNoCheckout() + 1);
            }
            case HALF_DAY -> t.setHalfDay(t.getHalfDay() + 1);
            case ABSENT -> t.setAbsent(t.getAbsent() + 1);
            case LEAVE -> t.setLeave(t.getLeave() + 1);
            case HALF_LEAVE -> t.setHalfLeave(t.getHalfLeave() + 1);
            case LEAVE_UNPAID -> t.setUnpaidLeave(t.getUnpaidLeave() + 1);
            case HALF_LEAVE_UNPAID -> t.setUnpaidHalfLeave(t.getUnpaidHalfLeave() + 1);
            case HOLIDAY -> t.setHoliday(t.getHoliday() + 1);
            case WEEKLY_OFF -> t.setWeeklyOff(t.getWeeklyOff() + 1);
            default -> {
                // FUTURE, BEFORE_START, AFTER_END, NOT_IN_YET: nothing to count
            }
        }
        if (day.late() && status.worked()) {
            t.setLate(t.getLate() + 1);
        }
    }

    /**
     * A check-in away from the office, or without a location, counted into the month. REMOTE is
     * neither: someone who works away from the office is never flagged for it.
     */
    static void countPlace(AttendanceTotalsDto t, LocationDto checkIn) {
        if (checkIn == null) {
            return;
        }
        if (Place.OUTSIDE.name().equals(checkIn.getPlace())) {
            t.setOutsideOffice(t.getOutsideOffice() + 1);
        } else if (Place.NONE.name().equals(checkIn.getPlace())) {
            t.setNoLocation(t.getNoLocation() + 1);
        }
    }

    /** Where the day's check-in was done from; null without a check-in or with nothing to say. */
    static LocationDto checkInLocation(AttendanceRecord rec, Office office) {
        if (checkIn(rec) == null) {
            return null;
        }
        return location(rec.getCheckInLat(), rec.getCheckInLng(), rec.getCheckInAccuracyM(),
                rec.getCheckInLocationIssue(), office, rec.getCheckInPlace());
    }

    /** Where the day's last check-out was done from; null without a check-out or with nothing to say. */
    static LocationDto checkOutLocation(AttendanceRecord rec, Office office) {
        if (checkOut(rec) == null) {
            return null;
        }
        return location(rec.getCheckOutLat(), rec.getCheckOutLng(), rec.getCheckOutAccuracyM(),
                rec.getCheckOutLocationIssue(), office, rec.getCheckOutPlace());
    }

    /** The photo of the day's check-in, or why there is none; null without a check-in or with nothing to say. */
    static PhotoDto checkInPhoto(AttendanceRecord rec) {
        return checkIn(rec) == null ? null : photo(rec.getCheckInPhotoId(), rec.getCheckInPhotoIssue());
    }

    /** The same for the day's last check-out. */
    static PhotoDto checkOutPhoto(AttendanceRecord rec) {
        return checkOut(rec) == null ? null : photo(rec.getCheckOutPhotoId(), rec.getCheckOutPhotoIssue());
    }

    private static PhotoDto photo(Long id, String issue) {
        if (id != null) {
            return new PhotoDto(id, null);
        }
        return issue == null ? null : new PhotoDto(null, issue);
    }

    static LocationDto location(BigDecimal lat, BigDecimal lng, Integer accuracy, String issue, Office office) {
        return location(lat, lng, accuracy, issue, office, null);
    }

    /** @param address the place in words looked up for the position, or null while there is none */
    static LocationDto location(BigDecimal lat, BigDecimal lng, Integer accuracy, String issue, Office office,
                                String address) {
        Place place = LocationRules.place(lat, lng, accuracy, issue, office);
        if (place == null) {
            return null;
        }
        LocationDto dto = new LocationDto();
        dto.setPlace(place.name());
        if (place == Place.REMOTE) {
            // Done by someone who works remotely: no location was asked for, nothing to explain.
            return dto;
        }
        if (place == Place.NONE) {
            dto.setIssue(issue);
            return dto;
        }
        dto.setLatitude(lat.doubleValue());
        dto.setLongitude(lng.doubleValue());
        dto.setAccuracyMeters(accuracy);
        dto.setDistanceMeters(LocationRules.distanceFromOffice(lat, lng, office));
        dto.setAddress(address == null || address.isBlank() ? null : address);
        return dto;
    }

    private static LeaveCover cover(LeaveRequest leave) {
        if (leave == null) {
            return LeaveCover.NONE;
        }
        return Boolean.TRUE.equals(leave.getHalfDay()) ? LeaveCover.HALF_DAY : LeaveCover.FULL_DAY;
    }

    private static LeaveSummaryDto summary(LeaveRequest leave) {
        return leave == null ? null
                : new LeaveSummaryDto(leave.getId(), leave.getStartDate(), leave.getEndDate(),
                Boolean.TRUE.equals(leave.getHalfDay()), leave.getReason());
    }

    /** A record's check-in; a record without one (never written that way) counts as no record. */
    private static LocalDateTime checkIn(AttendanceRecord rec) {
        return rec == null ? null : rec.getCheckInAt();
    }

    private static LocalDateTime checkOut(AttendanceRecord rec) {
        return rec == null || rec.getCheckInAt() == null ? null : rec.getCheckOutAt();
    }

    private static String hhmm(LocalDateTime t) {
        return t == null ? null : t.format(HH_MM);
    }

    /** Trimmed text, or null when empty. */
    static String clean(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        return t.isEmpty() ? null : t;
    }
}
