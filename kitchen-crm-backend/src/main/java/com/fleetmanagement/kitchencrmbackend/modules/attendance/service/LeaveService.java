package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveAskRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveDecisionRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveRequestDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceHoliday;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.LeaveRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceHolidayRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.LeaveRequestRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceStaff.Person;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import com.fleetmanagement.kitchencrmbackend.security.ViewerScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Leave: staff ask, the administrator (or whoever may approve leave) approves or refuses, and the
 * person can take back a request that is still pending or approved leave that has not started.
 * Only approved leave changes what a day counts as.
 */
@Service
public class LeaveService {

    public static final String NOT_FOUND = "Leave request not found";

    /** A request covers at most this many days. */
    static final int MAX_DAYS = 60;
    /** How far back a request may start (leave taken and asked for afterwards). */
    static final int MAX_DAYS_BACK = 30;
    /** How far ahead a request may start, so a mistyped year is caught. */
    static final int MAX_DAYS_AHEAD = 365;

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final Set<String> OPEN = Set.of(LeaveRequest.PENDING, LeaveRequest.APPROVED);

    @Autowired
    private LeaveRequestRepository repository;
    @Autowired
    private AttendanceHolidayRepository holidayRepository;
    @Autowired
    private AttendanceSettingsService settingsService;
    @Autowired
    private AttendanceStaff staff;

    // ------------------------------------------------------------------ staff

    @Transactional
    public ApiResponse<LeaveRequestDto> ask(LeaveAskRequest body, UserPrincipal user) {
        if (ViewerScope.isSuperAdmin(user)) {
            return ApiResponse.error("The administrator does not ask for leave: leave is kept for staff only.");
        }
        Person person = user == null ? null : staff.one(user.getId());
        if (person == null || !person.active()) {
            return ApiResponse.error(AttendanceService.STAFF_NOT_FOUND);
        }
        if (body == null) {
            return ApiResponse.error("Choose the days of your leave");
        }
        LocalDate start = AttendanceSettingsService.parseDate(body.getStartDate());
        LocalDate end = AttendanceSettingsService.parseDate(body.getEndDate());
        if (start == null || end == null) {
            return ApiResponse.error("Choose the first and the last day of your leave");
        }
        if (end.isBefore(start)) {
            return ApiResponse.error("The last day cannot be before the first day");
        }
        boolean halfDay = Boolean.TRUE.equals(body.getHalfDay());
        if (halfDay && !start.equals(end)) {
            return ApiResponse.error("A half day is for one day only: make the first and last day the same");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            return ApiResponse.error("Leave can be asked for at most " + MAX_DAYS + " days at a time");
        }
        LocalDate today = LocalDate.now();
        if (start.isBefore(today.minusDays(MAX_DAYS_BACK))) {
            return ApiResponse.error("Leave cannot start more than " + MAX_DAYS_BACK + " days ago");
        }
        if (start.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            return ApiResponse.error("Leave can be asked for up to a year ahead");
        }
        String reason = AttendanceService.clean(body.getReason());
        if (reason != null && reason.length() > 500) {
            return ApiResponse.error("The reason is at most 500 characters");
        }
        List<LeaveRequest> clash = repository.findOverlappingForUser(person.id(), OPEN, start, end);
        if (!clash.isEmpty()) {
            LeaveRequest c = clash.get(0);
            return ApiResponse.error("You already asked for leave on some of these days ("
                    + range(c) + ", " + c.getStatus().toLowerCase(Locale.ROOT) + ")");
        }
        LeaveRequest l = new LeaveRequest();
        l.setUserId(person.id());
        l.setStartDate(start);
        l.setEndDate(end);
        l.setHalfDay(halfDay);
        l.setReason(reason);
        l.setStatus(LeaveRequest.PENDING);
        l.setCreatedAt(LocalDateTime.now());
        repository.save(l);
        return ApiResponse.success("Leave asked for " + range(l), dto(l, person, context()));
    }

    @Transactional(readOnly = true)
    public List<LeaveRequestDto> mine(UserPrincipal user) {
        List<LeaveRequestDto> out = new ArrayList<>();
        if (user == null || ViewerScope.isSuperAdmin(user)) {
            return out;
        }
        Person person = staff.one(user.getId());
        if (person == null) {
            return out;
        }
        Context ctx = context();
        for (LeaveRequest l : repository.findByUserIdOrderByStartDateDesc(person.id())) {
            out.add(dto(l, person, ctx));
        }
        return out;
    }

    /** Only the person who asked; a pending request, or approved leave that has not started yet. */
    @Transactional
    public ApiResponse<LeaveRequestDto> cancel(Long id, UserPrincipal user) {
        LeaveRequest l = id == null ? null : repository.findById(id).orElse(null);
        if (l == null || user == null || !l.getUserId().equals(user.getId())) {
            return ApiResponse.error(NOT_FOUND);
        }
        if (!cancellable(l, LocalDate.now())) {
            return ApiResponse.error("Only a pending request, or approved leave that has not started yet, can be cancelled");
        }
        l.setStatus(LeaveRequest.CANCELLED);
        repository.save(l);
        return ApiResponse.success("Leave " + range(l) + " cancelled", dto(l, staff.one(l.getUserId()), context()));
    }

    // ------------------------------------------------------------------ deciding

    /** PENDING (the default) or ALL. Pending requests come first, soonest first; the rest newest first. */
    @Transactional(readOnly = true)
    public ApiResponse<List<LeaveRequestDto>> list(String status) {
        String s = status == null || status.isBlank() ? LeaveRequest.PENDING : status.trim().toUpperCase(Locale.ROOT);
        if (!LeaveRequest.PENDING.equals(s) && !"ALL".equals(s)) {
            return ApiResponse.error("Status is PENDING or ALL");
        }
        List<LeaveRequest> rows = new ArrayList<>(LeaveRequest.PENDING.equals(s)
                ? repository.findByStatusOrderByStartDateAsc(LeaveRequest.PENDING)
                : repository.findAllByOrderByStartDateDesc());
        rows.sort(Comparator.comparing((LeaveRequest l) -> !LeaveRequest.PENDING.equals(l.getStatus()))
                .thenComparing((a, b) -> LeaveRequest.PENDING.equals(a.getStatus())
                        ? a.getStartDate().compareTo(b.getStartDate())
                        : b.getStartDate().compareTo(a.getStartDate())));
        Map<Long, Person> people = staff.all();
        Context ctx = context();
        List<LeaveRequestDto> out = new ArrayList<>();
        for (LeaveRequest l : rows) {
            out.add(dto(l, people.get(l.getUserId()), ctx));
        }
        return ApiResponse.success(out);
    }

    @Transactional
    public ApiResponse<LeaveRequestDto> decide(Long id, LeaveDecisionRequest body, UserPrincipal by) {
        LeaveRequest l = id == null ? null : repository.findById(id).orElse(null);
        if (l == null) {
            return ApiResponse.error(NOT_FOUND);
        }
        if (body == null || body.getApprove() == null) {
            return ApiResponse.error("Say whether the leave is approved or refused");
        }
        if (!LeaveRequest.PENDING.equals(l.getStatus())) {
            return ApiResponse.error("This request is already " + l.getStatus().toLowerCase(Locale.ROOT));
        }
        if (by != null && l.getUserId().equals(by.getId())) {
            return ApiResponse.error("Someone else has to decide on your own leave");
        }
        String note = AttendanceService.clean(body.getNote());
        if (note != null && note.length() > 255) {
            return ApiResponse.error("The note is at most 255 characters");
        }
        boolean approve = body.getApprove();
        l.setStatus(approve ? LeaveRequest.APPROVED : LeaveRequest.REFUSED);
        l.setDecidedByUserId(by != null ? by.getId() : null);
        l.setDecidedByName(by != null ? by.getName() : null);
        l.setDecidedAt(LocalDateTime.now());
        l.setDecisionNote(note);
        repository.save(l);
        Person person = staff.all().get(l.getUserId());
        String who = person != null && person.name() != null ? person.name() + "'s leave " : "Leave ";
        return ApiResponse.success(who + range(l) + (approve ? " approved" : " refused"), dto(l, person, context()));
    }

    // ------------------------------------------------------------------ helpers

    static boolean cancellable(LeaveRequest l, LocalDate today) {
        return LeaveRequest.PENDING.equals(l.getStatus())
                || (LeaveRequest.APPROVED.equals(l.getStatus()) && l.getStartDate().isAfter(today));
    }

    /** What working days are judged by: the rules and every holiday. */
    private record Context(AttendanceRules rules, Set<LocalDate> holidays, LocalDate today) {
    }

    private Context context() {
        Set<LocalDate> holidays = new HashSet<>();
        for (AttendanceHoliday h : holidayRepository.findAll()) {
            holidays.add(h.getHolidayDate());
        }
        return new Context(settingsService.rules(), holidays, LocalDate.now());
    }

    private static LeaveRequestDto dto(LeaveRequest l, Person person, Context ctx) {
        LeaveRequestDto dto = new LeaveRequestDto();
        dto.setId(l.getId());
        dto.setUserId(l.getUserId());
        dto.setName(person != null ? person.name() : null);
        dto.setStaffTypeLabel(person != null ? person.staffTypeLabel() : null);
        dto.setStartDate(l.getStartDate());
        dto.setEndDate(l.getEndDate());
        boolean half = Boolean.TRUE.equals(l.getHalfDay());
        dto.setHalfDay(half);
        long calendar = ChronoUnit.DAYS.between(l.getStartDate(), l.getEndDate()) + 1;
        int working = 0;
        for (LocalDate d = l.getStartDate(); !d.isAfter(l.getEndDate()); d = d.plusDays(1)) {
            if (!ctx.holidays().contains(d) && !ctx.rules().isWeeklyOff(d.getDayOfWeek())) {
                working++;
            }
        }
        dto.setDays(half ? new BigDecimal("0.5") : BigDecimal.valueOf(calendar));
        dto.setWorkingDays(half ? (working > 0 ? new BigDecimal("0.5") : BigDecimal.ZERO) : BigDecimal.valueOf(working));
        dto.setReason(l.getReason());
        dto.setStatus(l.getStatus());
        dto.setDecidedByName(l.getDecidedByName());
        dto.setDecidedAt(l.getDecidedAt());
        dto.setDecisionNote(l.getDecisionNote());
        dto.setCreatedAt(l.getCreatedAt());
        dto.setCanCancel(cancellable(l, ctx.today()));
        return dto;
    }

    private static String range(LeaveRequest l) {
        String text = l.getStartDate().equals(l.getEndDate())
                ? l.getStartDate().format(SHORT)
                : l.getStartDate().format(SHORT) + " to " + l.getEndDate().format(SHORT);
        return Boolean.TRUE.equals(l.getHalfDay()) ? text + " (half day)" : text;
    }
}
