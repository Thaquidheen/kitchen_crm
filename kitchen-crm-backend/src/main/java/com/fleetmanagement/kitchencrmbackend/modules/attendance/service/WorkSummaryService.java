package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.DailyWorkDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.DailyWorkRowDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.WorkSummaryDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.WorkSummaryRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceRecord;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.entity.AttendanceWorkSummary;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceRecordRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.repository.AttendanceWorkSummaryRepository;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.WorkSummaryRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceStaff.Person;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import com.fleetmanagement.kitchencrmbackend.security.ViewerScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The daily work summary. Staff write their own (today or yesterday, by the server's calendar);
 * whoever may see the register reads everyone's for a day. The administrator keeps no attendance,
 * so has no summary of their own.
 */
@Service
public class WorkSummaryService {

    public static final String NOT_STAFF = "The administrator does not write a work summary: it is kept for staff only.";

    @Autowired
    private AttendanceWorkSummaryRepository summaryRepository;
    @Autowired
    private AttendanceRecordRepository recordRepository;
    @Autowired
    private AttendanceStaff staff;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    @Transactional(readOnly = true)
    public ApiResponse<WorkSummaryDto> mine(UserPrincipal user, String dateText) {
        LocalDate today = now().toLocalDate();
        LocalDate day = dateText == null || dateText.isBlank() ? today : WorkSummaryRules.parseDay(dateText);
        if (day == null) {
            return ApiResponse.error(WorkSummaryRules.DATE_FORMAT);
        }
        if (day.isAfter(today)) {
            return ApiResponse.error(WorkSummaryRules.FUTURE);
        }
        Person person = ViewerScope.isSuperAdmin(user) || user == null ? null : staff.one(user.getId());
        WorkSummaryDto dto = base(day, today);
        if (person == null) {
            dto.setStaff(false);
            dto.setEditable(false);
            return ApiResponse.success(dto);
        }
        summaryRepository.findByUserIdAndWorkDate(person.id(), day).ifPresent(s -> {
            dto.setSummary(s.getSummary());
            dto.setUpdatedAt(s.getUpdatedAt());
        });
        return ApiResponse.success(dto);
    }

    /**
     * Write (or, with an empty text, remove) one's own summary of a day. Two saves at once for a day
     * with no note yet both try to insert; the database's unique (person, day) refuses the second,
     * which is then written over the first instead of failing.
     */
    public ApiResponse<WorkSummaryDto> save(UserPrincipal user, WorkSummaryRequest body) {
        if (ViewerScope.isSuperAdmin(user) || user == null) {
            return ApiResponse.error(NOT_STAFF);
        }
        Person person = staff.one(user.getId());
        if (person == null) {
            return ApiResponse.error(AttendanceService.STAFF_NOT_FOUND);
        }
        LocalDateTime now = now();
        LocalDate today = now.toLocalDate();
        String dateText = body == null ? null : body.getDate();
        LocalDate day = dateText == null || dateText.isBlank() ? today : WorkSummaryRules.parseDay(dateText);
        if (day == null) {
            return ApiResponse.error(WorkSummaryRules.DATE_FORMAT);
        }
        if (!WorkSummaryRules.canWrite(day, today)) {
            return ApiResponse.error(day.isAfter(today) ? WorkSummaryRules.FUTURE : WorkSummaryRules.DAY_CLOSED);
        }
        String text = WorkSummaryRules.clean(body == null ? null : body.getSummary());
        if (!WorkSummaryRules.fits(text)) {
            return ApiResponse.error(WorkSummaryRules.TOO_LONG);
        }
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        try {
            tx.executeWithoutResult(s -> write(person.id(), day, text, now));
        } catch (DataIntegrityViolationException raced) {
            tx.executeWithoutResult(s -> write(person.id(), day, text, now));
        }
        WorkSummaryDto dto = base(day, today);
        if (!text.isEmpty()) {
            dto.setSummary(text);
            dto.setUpdatedAt(now);
        }
        return ApiResponse.success(dto);
    }

    private void write(Long userId, LocalDate day, String text, LocalDateTime now) {
        AttendanceWorkSummary row = summaryRepository.findByUserIdAndWorkDate(userId, day).orElse(null);
        if (text.isEmpty()) {
            if (row != null) {
                summaryRepository.delete(row);
            }
            return;
        }
        if (row == null) {
            row = new AttendanceWorkSummary();
            row.setUserId(userId);
            row.setWorkDate(day);
            row.setCreatedAt(now);
        }
        row.setSummary(text);
        row.setUpdatedAt(now);
        summaryRepository.saveAndFlush(row);
    }

    /** Everyone's summary for a day (today when left out): every active staff member, and anyone else who wrote one. */
    @Transactional(readOnly = true)
    public ApiResponse<DailyWorkDto> day(String dateText) {
        LocalDate today = now().toLocalDate();
        LocalDate day = dateText == null || dateText.isBlank() ? today : WorkSummaryRules.parseDay(dateText);
        if (day == null) {
            return ApiResponse.error(WorkSummaryRules.DATE_FORMAT);
        }
        if (day.isAfter(today)) {
            return ApiResponse.error(WorkSummaryRules.FUTURE);
        }
        Map<Long, AttendanceWorkSummary> notes = new HashMap<>();
        for (AttendanceWorkSummary s : summaryRepository.findByWorkDate(day)) {
            notes.put(s.getUserId(), s);
        }
        Map<Long, AttendanceRecord> records = new HashMap<>();
        for (AttendanceRecord r : recordRepository.findByWorkDateBetween(day, day)) {
            records.put(r.getUserId(), r);
        }
        DailyWorkDto dto = new DailyWorkDto();
        dto.setDate(day);
        dto.setToday(today);
        int written = 0;
        for (Person p : staff.all().values()) {
            AttendanceWorkSummary note = notes.get(p.id());
            // Not yet with the company that day, or no longer active and silent: not on the page.
            boolean joined = p.since() == null || !p.since().isAfter(day);
            if (note == null && (!p.active() || !joined)) {
                continue;
            }
            AttendanceRecord rec = records.get(p.id());
            DailyWorkRowDto row = new DailyWorkRowDto();
            row.setUserId(p.id());
            row.setName(p.name());
            row.setStaffTypeLabel(p.staffTypeLabel());
            row.setActive(p.active());
            row.setCheckInAt(rec == null || rec.getCheckInAt() == null ? null : rec.getCheckInAt().format(AttendanceService.HH_MM));
            row.setCheckOutAt(rec == null || rec.getCheckOutAt() == null ? null : rec.getCheckOutAt().format(AttendanceService.HH_MM));
            if (note != null) {
                row.setSummary(note.getSummary());
                row.setUpdatedAt(note.getUpdatedAt());
                written++;
            }
            dto.getRows().add(row);
        }
        dto.getRows().sort(Comparator.comparing((DailyWorkRowDto r) -> r.getSummary() == null)
                .thenComparing(r -> r.getName() == null ? "" : r.getName(), String.CASE_INSENSITIVE_ORDER));
        dto.setWritten(written);
        return ApiResponse.success(dto);
    }

    private static WorkSummaryDto base(LocalDate day, LocalDate today) {
        WorkSummaryDto dto = new WorkSummaryDto();
        dto.setDate(day);
        dto.setToday(today);
        dto.setStaff(true);
        dto.setSummary("");
        dto.setEditable(WorkSummaryRules.canWrite(day, today));
        dto.setMaxChars(WorkSummaryRules.MAX_CHARS);
        return dto;
    }
}
