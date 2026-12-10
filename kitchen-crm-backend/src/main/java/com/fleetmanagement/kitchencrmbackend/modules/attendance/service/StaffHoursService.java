package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.StaffHoursDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.StaffHoursRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceStaffHours;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceStaffHoursRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.StaffHours;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceStaff.Person;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Staff with rules of their own: other hours than the office's, work away from it, other days off,
 * or another number of paid leave days a month (attendance_staff_hours, V169 and V170). The
 * Settings tab's "Staff rules" list. Whatever a person has of their own replaces the office's when
 * their days are judged; the late minutes, half-day hours and holidays stay the office's.
 */
@Service
public class StaffHoursService {

    @Autowired
    private AttendanceStaffHoursRepository repository;
    @Autowired
    private AttendanceStaff staff;
    @Autowired
    private AttendanceSettingsService settingsService;

    /** Everyone's own rules by user id; someone missing keeps the office's. One query. */
    @Transactional(readOnly = true)
    public Map<Long, StaffHours> all() {
        Map<Long, StaffHours> out = new HashMap<>();
        for (AttendanceStaffHours row : repository.findAll()) {
            out.put(row.getUserId(), of(row));
        }
        return out;
    }

    /** One person's own rules; the office's when they have none. */
    @Transactional(readOnly = true)
    public StaffHours of(Long userId) {
        return userId == null ? StaffHours.OFFICE
                : repository.findByUserId(userId).map(StaffHoursService::of).orElse(StaffHours.OFFICE);
    }

    private static StaffHours of(AttendanceStaffHours row) {
        // Start and end are written together and in order; a row edited by hand that is not falls
        // back to the office hours rather than judging the day by half a range. The same for days
        // off (all seven is nobody's week) and paid leave (not a number of days the form allows).
        LocalTime start = row.getWorkStart();
        LocalTime end = row.getWorkEnd();
        boolean own = start != null && end != null && start.isBefore(end);
        Set<DayOfWeek> off = row.getWeeklyOff() == null ? null : AttendanceSettingsService.parseDays(row.getWeeklyOff());
        if (off != null && off.size() == 7) {
            off = null;
        }
        BigDecimal paid = row.getPaidLeaveDays();
        if (paid != null && AttendanceSettingsService.paidLeaveProblem(paid) != null) {
            paid = null;
        }
        return new StaffHours(own ? start : null, own ? end : null, Boolean.TRUE.equals(row.getRemote()), off, paid);
    }

    /** Every active staff member, by name, with what they have of their own or nothing. */
    @Transactional(readOnly = true)
    public List<StaffHoursDto> list() {
        Map<Long, StaffHours> hours = all();
        List<StaffHoursDto> out = new ArrayList<>();
        for (Person p : staff.all().values()) {
            if (!p.active()) {
                continue;
            }
            StaffHours h = hours.getOrDefault(p.id(), StaffHours.OFFICE);
            StaffHoursDto dto = new StaffHoursDto();
            dto.setUserId(p.id());
            dto.setName(p.name());
            dto.setStaffTypeLabel(p.staffTypeLabel());
            dto.setWorkStart(h.hasOwnHours() ? h.start().format(AttendanceSettingsService.TIME_OUT) : null);
            dto.setWorkEnd(h.hasOwnHours() ? h.end().format(AttendanceSettingsService.TIME_OUT) : null);
            dto.setRemote(h.remote());
            dto.setWeeklyOff(h.hasOwnWeeklyOff() ? dayNames(h.weeklyOff()) : null);
            dto.setPaidLeaveDays(h.paidLeaveDays());
            out.add(dto);
        }
        out.sort(Comparator.comparing((StaffHoursDto d) -> d.getName() == null ? "" : d.getName(),
                String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** DayOfWeek names in week order. */
    static List<String> dayNames(Set<DayOfWeek> days) {
        return days.stream().sorted().map(DayOfWeek::name).collect(Collectors.toList());
    }

    /**
     * Sets one person's own rules: hours (start and end together; both empty for the office hours),
     * remote work, days off (null for the office's), paid leave days a month (null for the office's).
     * Everything the office's and not remote removes their row.
     */
    @Transactional
    public ApiResponse<List<StaffHoursDto>> save(StaffHoursRequest body, UserPrincipal by) {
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
        String startText = AttendanceService.clean(body.getWorkStart());
        String endText = AttendanceService.clean(body.getWorkEnd());
        LocalTime start = AttendanceSettingsService.parseTime(startText);
        LocalTime end = AttendanceSettingsService.parseTime(endText);
        if ((startText != null && start == null) || (endText != null && end == null)) {
            return ApiResponse.error("Give the hours as times, like 9:30 AM and 6:30 PM");
        }
        if ((start == null) != (end == null)) {
            return ApiResponse.error("Set both the start and the end of the day, or neither for the office hours");
        }
        if (start != null) {
            if (!start.isBefore(end)) {
                return ApiResponse.error("The day has to start before it ends, on the same day");
            }
            int late = settingsService.rules().lateAfterMinutes();
            if (start.getHour() * 60 + start.getMinute() + late >= 24 * 60) {
                return ApiResponse.error("The start plus the " + late + " late minutes has to stay within the day");
            }
        }
        boolean remote = Boolean.TRUE.equals(body.getRemote());
        Set<DayOfWeek> off = null;
        if (body.getWeeklyOff() != null) {
            off = EnumSet.noneOf(DayOfWeek.class);
            for (String day : body.getWeeklyOff()) {
                DayOfWeek d = AttendanceSettingsService.dayOfWeek(day);
                if (d == null) {
                    return ApiResponse.error("Not a day of the week: " + day);
                }
                off.add(d);
            }
            if (off.size() == 7) {
                return ApiResponse.error("At least one day of the week has to be a working day");
            }
        }
        BigDecimal paid = body.getPaidLeaveDays();
        if (paid != null && AttendanceSettingsService.paidLeaveProblem(paid) != null) {
            return ApiResponse.error(AttendanceSettingsService.paidLeaveProblem(paid));
        }
        StaffHours wanted = new StaffHours(start, end, remote, off, paid);
        AttendanceStaffHours row = repository.findByUserId(person.id()).orElse(null);
        if (wanted.isOffice()) {
            if (row != null) {
                repository.delete(row);
                repository.flush();
            }
            return ApiResponse.success(person.name() + " follows the office rules", list());
        }
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        if (row == null) {
            row = new AttendanceStaffHours();
            row.setUserId(person.id());
            row.setCreatedAt(now);
        }
        row.setWorkStart(start);
        row.setWorkEnd(end);
        row.setRemote(remote);
        row.setWeeklyOff(off == null ? null : String.join(",", dayNames(off)));
        row.setPaidLeaveDays(paid == null ? null : paid.setScale(1, java.math.RoundingMode.HALF_UP));
        row.setUpdatedByUserId(by != null ? by.getId() : null);
        row.setUpdatedByName(by != null ? by.getName() : null);
        row.setUpdatedAt(now);
        repository.saveAndFlush(row);
        return ApiResponse.success(person.name() + "'s rules saved", list());
    }
}
