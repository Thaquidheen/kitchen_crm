package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveAskRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveDecisionRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveRequestDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.StaffPickDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceHoliday;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.LeaveRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceHolidayRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.LeaveRequestRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.AttendanceRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.DayStatusRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LeaveAllocation;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.LeaveAllocation.Split;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.StaffHours;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceStaff.Person;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import com.fleetmanagement.kitchencrmbackend.security.ViewerScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Leave: staff ask, the administrator (or whoever may approve leave) approves or refuses, or records
 * leave for a staff member outright (approved at once: for an absence that is to be leave after the
 * fact), and the person can take back a request that is still pending or approved leave that has
 * not started. An approver can revoke approved leave, past or ahead (a recording for the wrong
 * person or days, an approval that was a mistake). Only approved leave changes what a day counts
 * as. How much of a request is paid and how much is loss of pay (the month's paid leave days, see
 * PaidLeaveLedger) is shown with every request so whoever decides sees it first; days before the
 * person's first counted day (see DayStatusRules.startOf) are nobody's and count nothing, as in
 * the register.
 */
@Service
public class LeaveService {

    public static final String NOT_FOUND = "Leave request not found";
    static final String OWN_REVOKE = "Someone else has to take back your own leave";
    static final String STILL_WAITING = "This request is still waiting: approve or refuse it";

    /** A request covers at most this many days. */
    static final int MAX_DAYS = 60;
    /** How far back a staff member's request may start (leave taken and asked for afterwards). */
    static final int MAX_DAYS_BACK = 30;
    /** How far back leave recorded by an approver may start (making an old absence leave). */
    static final int MAX_DAYS_BACK_RECORDED = 365;
    /** How far ahead a request may start, so a mistyped year is caught. */
    static final int MAX_DAYS_AHEAD = 365;

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final Set<String> OPEN = Set.of(LeaveRequest.PENDING, LeaveRequest.APPROVED);

    @Autowired
    private LeaveRequestRepository repository;
    @Autowired
    private AttendanceHolidayRepository holidayRepository;
    @Autowired
    private AttendanceSettingsService settingsService;
    @Autowired
    private StaffHoursService staffHours;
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
        Dates dates = dates(body, MAX_DAYS_BACK, "your leave");
        if (dates.problem != null) {
            return ApiResponse.error(dates.problem);
        }
        String before = beforeFirstDay(person, dates, "Your");
        if (before != null) {
            return ApiResponse.error(before);
        }
        String reason = AttendanceService.clean(body.getReason());
        if (reason != null && reason.length() > 500) {
            return ApiResponse.error("The reason is at most 500 characters");
        }
        List<LeaveRequest> clash = repository.findOverlappingForUser(person.id(), OPEN, dates.start, dates.end);
        if (!clash.isEmpty()) {
            LeaveRequest c = clash.get(0);
            return ApiResponse.error("You already asked for leave on some of these days ("
                    + range(c) + ", " + c.getStatus().toLowerCase(Locale.ROOT) + ")");
        }
        LeaveRequest l = new LeaveRequest();
        l.setUserId(person.id());
        l.setStartDate(dates.start);
        l.setEndDate(dates.end);
        l.setHalfDay(dates.halfDay);
        l.setReason(reason);
        l.setStatus(LeaveRequest.PENDING);
        l.setCreatedAt(LocalDateTime.now());
        repository.save(l);
        LeaveRequestDto dto = dto(l, person, context(List.of(l)));
        return ApiResponse.success("Leave asked for " + range(l) + paidText(dto), dto);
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
        List<LeaveRequest> rows = repository.findByUserIdOrderByStartDateDesc(person.id());
        Context ctx = context(rows);
        for (LeaveRequest l : rows) {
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
        return ApiResponse.success("Leave " + range(l) + " cancelled", dto(l, staff.one(l.getUserId()), context(List.of(l))));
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
        Context ctx = context(rows);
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
        LeaveRequestDto dto = dto(l, person, context(List.of(l)));
        return ApiResponse.success(who + range(l) + (approve ? " approved" + paidText(dto) : " refused"), dto);
    }

    /**
     * Leave for a staff member, recorded by whoever may approve leave and approved at once: a day
     * the person was away without asking (absent, loss of pay) becomes leave, paid while the
     * month's paid days last. Not for oneself: someone else has to.
     */
    @Transactional
    public ApiResponse<LeaveRequestDto> record(LeaveAskRequest body, UserPrincipal by) {
        if (body == null || body.getUserId() == null) {
            return ApiResponse.error("Choose the staff member");
        }
        Person person = staff.one(body.getUserId());
        if (person == null) {
            return ApiResponse.error(AttendanceService.STAFF_NOT_FOUND);
        }
        if (!person.active()) {
            return ApiResponse.error(person.name() + " is inactive");
        }
        if (by != null && person.id().equals(by.getId())) {
            return ApiResponse.error("Someone else has to record your own leave");
        }
        Dates dates = dates(body, MAX_DAYS_BACK_RECORDED, "the leave");
        if (dates.problem != null) {
            return ApiResponse.error(dates.problem);
        }
        String before = beforeFirstDay(person, dates, person.name() + "'s");
        if (before != null) {
            return ApiResponse.error(before);
        }
        String reason = AttendanceService.clean(body.getReason());
        if (reason != null && reason.length() > 500) {
            return ApiResponse.error("The reason is at most 500 characters");
        }
        List<LeaveRequest> clash = repository.findOverlappingForUser(person.id(), OPEN, dates.start, dates.end);
        if (!clash.isEmpty()) {
            LeaveRequest c = clash.get(0);
            return ApiResponse.error(person.name() + " already has leave on some of these days ("
                    + range(c) + ", " + c.getStatus().toLowerCase(Locale.ROOT) + ")");
        }
        LocalDateTime now = LocalDateTime.now();
        LeaveRequest l = new LeaveRequest();
        l.setUserId(person.id());
        l.setStartDate(dates.start);
        l.setEndDate(dates.end);
        l.setHalfDay(dates.halfDay);
        l.setReason(reason);
        l.setStatus(LeaveRequest.APPROVED);
        l.setDecidedByUserId(by != null ? by.getId() : null);
        l.setDecidedByName(by != null ? by.getName() : null);
        l.setDecidedAt(now);
        l.setDecisionNote("Recorded" + (by != null && by.getName() != null ? " by " + by.getName() : ""));
        l.setCreatedAt(now);
        repository.save(l);
        LeaveRequestDto dto = dto(l, person, context(List.of(l)));
        return ApiResponse.success("Leave recorded for " + person.name() + ", " + range(l) + paidText(dto), dto);
    }

    /**
     * Approved leave taken back by whoever may approve leave, past or ahead: leave recorded for the
     * wrong person or the wrong days, an approval that was a mistake. The days read as they would
     * without it (absent, or worked) and the paid leave days it used are free again. Not one's own;
     * a request still waiting is refused instead.
     */
    @Transactional
    public ApiResponse<LeaveRequestDto> revoke(Long id, LeaveDecisionRequest body, UserPrincipal by) {
        LeaveRequest l = id == null ? null : repository.findById(id).orElse(null);
        if (l == null) {
            return ApiResponse.error(NOT_FOUND);
        }
        if (by != null && l.getUserId().equals(by.getId())) {
            return ApiResponse.error(OWN_REVOKE);
        }
        if (LeaveRequest.PENDING.equals(l.getStatus())) {
            return ApiResponse.error(STILL_WAITING);
        }
        if (!LeaveRequest.APPROVED.equals(l.getStatus())) {
            return ApiResponse.error("This leave is already " + l.getStatus().toLowerCase(Locale.ROOT));
        }
        String note = AttendanceService.clean(body == null ? null : body.getNote());
        if (note != null && note.length() > 255) {
            return ApiResponse.error("The note is at most 255 characters");
        }
        String name = by != null ? by.getName() : null;
        l.setStatus(LeaveRequest.CANCELLED);
        l.setDecidedByUserId(by != null ? by.getId() : null);
        l.setDecidedByName(name);
        l.setDecidedAt(LocalDateTime.now());
        l.setDecisionNote("Revoked" + (name != null ? " by " + name : "") + (note != null ? ": " + note : ""));
        repository.save(l);
        Person person = staff.all().get(l.getUserId());
        String who = person != null && person.name() != null ? person.name() + "'s leave " : "Leave ";
        return ApiResponse.success(who + range(l) + " revoked", dto(l, person, context(List.of(l))));
    }

    /** Whom leave can be recorded for: every active staff member, by name. */
    @Transactional(readOnly = true)
    public List<StaffPickDto> staffForLeave() {
        List<StaffPickDto> out = new ArrayList<>();
        for (Person p : staff.all().values()) {
            if (p.active()) {
                out.add(new StaffPickDto(p.id(), p.name(), p.staffTypeLabel()));
            }
        }
        out.sort(Comparator.comparing((StaffPickDto s) -> s.getName() == null ? "" : s.getName(),
                String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    // ------------------------------------------------------------------ helpers

    static boolean cancellable(LeaveRequest l, LocalDate today) {
        return LeaveRequest.PENDING.equals(l.getStatus())
                || (LeaveRequest.APPROVED.equals(l.getStatus()) && l.getStartDate().isAfter(today));
    }

    /**
     * The first day the person counts on: the later of their account's creation and the attendance
     * start date (the register's rule, DayStatusRules.startOf). Null when neither is known.
     */
    private static LocalDate firstDay(Person person, LocalDate attendanceStart) {
        return DayStatusRules.startOf(person != null ? person.since() : null, attendanceStart);
    }

    /**
     * Leave that ends before the person's first counted day changes nothing (those days are a dash in
     * the register), so it is refused with a word on why. Null when the dates are fine.
     *
     * @param whose "Your" or "Asha's", for the message
     */
    private String beforeFirstDay(Person person, Dates dates, String whose) {
        LocalDate first = firstDay(person, settingsService.startDate());
        if (first == null || !dates.end.isBefore(first)) {
            return null;
        }
        return whose + " attendance is counted from " + first.format(LONG) + ": leave before that day changes nothing";
    }

    /** The days asked for, read and checked; problem says what is wrong when something is. */
    private static final class Dates {
        LocalDate start;
        LocalDate end;
        boolean halfDay;
        String problem;
    }

    /**
     * @param maxBack how many days ago the leave may start at most
     * @param whose   "your leave" or "the leave", for the messages
     */
    private static Dates dates(LeaveAskRequest body, int maxBack, String whose) {
        Dates d = new Dates();
        d.start = AttendanceSettingsService.parseDate(body.getStartDate());
        d.end = AttendanceSettingsService.parseDate(body.getEndDate());
        if (d.start == null || d.end == null) {
            d.problem = "Choose the first and the last day of " + whose;
            return d;
        }
        if (d.end.isBefore(d.start)) {
            d.problem = "The last day cannot be before the first day";
            return d;
        }
        d.halfDay = Boolean.TRUE.equals(body.getHalfDay());
        if (d.halfDay && !d.start.equals(d.end)) {
            d.problem = "A half day is for one day only: make the first and last day the same";
            return d;
        }
        if (ChronoUnit.DAYS.between(d.start, d.end) + 1 > MAX_DAYS) {
            d.problem = "Leave can be asked for at most " + MAX_DAYS + " days at a time";
            return d;
        }
        LocalDate today = LocalDate.now();
        if (d.start.isBefore(today.minusDays(maxBack))) {
            d.problem = maxBack >= 365 ? "Leave cannot start more than a year ago"
                    : "Leave cannot start more than " + maxBack + " days ago";
            return d;
        }
        if (d.start.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            d.problem = "Leave can be asked for up to a year ahead";
            return d;
        }
        return d;
    }

    /** " (2 paid, 1 without pay)" for a request with working days; "" otherwise. */
    static String paidText(LeaveRequestDto dto) {
        if (dto.getPaidDays() == null || dto.getUnpaidDays() == null) {
            return "";
        }
        if (dto.getUnpaidDays().signum() == 0 && dto.getPaidDays().signum() == 0) {
            return "";
        }
        if (dto.getUnpaidDays().signum() == 0) {
            return " (" + days(dto.getPaidDays()) + " paid)";
        }
        if (dto.getPaidDays().signum() == 0) {
            return " (" + days(dto.getUnpaidDays()) + " without pay)";
        }
        return " (" + days(dto.getPaidDays()) + " paid, " + days(dto.getUnpaidDays()) + " without pay)";
    }

    private static String days(BigDecimal d) {
        return AttendanceSettingsService.plain(d);
    }

    /**
     * What working days and paid days are judged by: the office rules, each person's own, every
     * holiday, the attendance start date, and the approved leave of the people concerned in the
     * months concerned.
     */
    private record Context(AttendanceRules office, Map<Long, StaffHours> hours, Set<LocalDate> holidays,
                           LocalDate today, LocalDate start, Map<Long, List<LeaveAllocation.Leave>> approved) {

        AttendanceRules rulesFor(Long userId) {
            return office.forPerson(hours.getOrDefault(userId, StaffHours.OFFICE));
        }
    }

    /** For the requests about to be shown: their people's approved leave in their months is read once. */
    private Context context(Collection<LeaveRequest> rows) {
        Set<LocalDate> holidays = new HashSet<>();
        for (AttendanceHoliday h : holidayRepository.findAll()) {
            holidays.add(h.getHolidayDate());
        }
        Map<Long, List<LeaveAllocation.Leave>> approved = new HashMap<>();
        LocalDate from = null;
        LocalDate to = null;
        for (LeaveRequest l : rows) {
            if (!LeaveRequest.PENDING.equals(l.getStatus()) && !LeaveRequest.APPROVED.equals(l.getStatus())) {
                continue;
            }
            LocalDate f = YearMonth.from(l.getStartDate()).atDay(1);
            LocalDate t = YearMonth.from(l.getEndDate()).atEndOfMonth();
            from = from == null || f.isBefore(from) ? f : from;
            to = to == null || t.isAfter(to) ? t : to;
        }
        if (from != null) {
            for (LeaveRequest l : repository.findOverlapping(Set.of(LeaveRequest.APPROVED), from, to)) {
                approved.computeIfAbsent(l.getUserId(), k -> new ArrayList<>()).add(leave(l));
            }
        }
        return new Context(settingsService.rules(), staffHours.all(), holidays, LocalDate.now(), settingsService.startDate(), approved);
    }

    private static LeaveAllocation.Leave leave(LeaveRequest l) {
        return new LeaveAllocation.Leave(l.getId(), l.getStartDate(), l.getEndDate(), Boolean.TRUE.equals(l.getHalfDay()));
    }

    private static LeaveRequestDto dto(LeaveRequest l, Person person, Context ctx) {
        AttendanceRules rules = ctx.rulesFor(l.getUserId());
        LocalDate first = firstDay(person, ctx.start());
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
            if (LeaveAllocation.counts(d, rules, ctx.holidays(), first)) {
                working++;
            }
        }
        dto.setDays(half ? new BigDecimal("0.5") : BigDecimal.valueOf(calendar));
        dto.setWorkingDays(half ? (working > 0 ? new BigDecimal("0.5") : BigDecimal.ZERO) : BigDecimal.valueOf(working));
        if (LeaveRequest.PENDING.equals(l.getStatus()) || LeaveRequest.APPROVED.equals(l.getStatus())) {
            Split split = LeaveAllocation.split(leave(l), ctx.approved().getOrDefault(l.getUserId(), List.of()),
                    rules, ctx.holidays(), first);
            dto.setPaidDays(split.paid());
            dto.setUnpaidDays(split.unpaid());
        }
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
