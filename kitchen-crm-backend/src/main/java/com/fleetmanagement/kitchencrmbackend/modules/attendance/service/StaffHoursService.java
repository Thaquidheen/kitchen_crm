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

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Staff who keep other hours than the office, or work away from it: the Settings tab's "Staff hours"
 * list (attendance_staff_hours, V169). Their own start and end replace the office's when their days
 * are judged; the late minutes, half-day hours, weekly off and holidays stay the office's.
 */
@Service
public class StaffHoursService {

    @Autowired
    private AttendanceStaffHoursRepository repository;
    @Autowired
    private AttendanceStaff staff;
    @Autowired
    private AttendanceSettingsService settingsService;

    /** Everyone's own hours by user id; someone missing keeps the office's. One query. */
    @Transactional(readOnly = true)
    public Map<Long, StaffHours> all() {
        Map<Long, StaffHours> out = new HashMap<>();
        for (AttendanceStaffHours row : repository.findAll()) {
            out.put(row.getUserId(), of(row));
        }
        return out;
    }

    /** One person's own hours; the office's when they have none. */
    @Transactional(readOnly = true)
    public StaffHours of(Long userId) {
        return userId == null ? StaffHours.OFFICE
                : repository.findByUserId(userId).map(StaffHoursService::of).orElse(StaffHours.OFFICE);
    }

    private static StaffHours of(AttendanceStaffHours row) {
        // Start and end are written together and in order; a row edited by hand that is not falls
        // back to the office hours rather than judging the day by half a range.
        LocalTime start = row.getWorkStart();
        LocalTime end = row.getWorkEnd();
        boolean own = start != null && end != null && start.isBefore(end);
        return new StaffHours(own ? start : null, own ? end : null, Boolean.TRUE.equals(row.getRemote()));
    }

    /** Every active staff member, by name, with their own hours or none. */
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
            out.add(dto);
        }
        out.sort(Comparator.comparing((StaffHoursDto d) -> d.getName() == null ? "" : d.getName(),
                String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /**
     * Sets one person's own hours (start and end together; both empty for the office hours) and
     * whether they work remotely. Office hours and not remote removes their row.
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
        AttendanceStaffHours row = repository.findByUserId(person.id()).orElse(null);
        if (start == null && !remote) {
            if (row != null) {
                repository.delete(row);
                repository.flush();
            }
            return ApiResponse.success(person.name() + " keeps the office hours", list());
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
        row.setUpdatedByUserId(by != null ? by.getId() : null);
        row.setUpdatedByName(by != null ? by.getName() : null);
        row.setUpdatedAt(now);
        repository.saveAndFlush(row);
        return ApiResponse.success(person.name() + "'s hours saved", list());
    }
}
