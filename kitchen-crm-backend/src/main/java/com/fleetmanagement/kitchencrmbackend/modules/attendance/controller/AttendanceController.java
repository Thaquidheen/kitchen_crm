package com.fleetmanagement.kitchencrmbackend.modules.attendance.controller;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceDayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceSettingsDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.AttendanceSettingsRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.CheckRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.CorrectionRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.DailyWorkDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.HolidayRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveAskRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveDecisionRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.LeaveRequestDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.MyMonthDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.MyTodayDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.OfficeLocationRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.RegisterDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.StaffHoursDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.StaffHoursRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.StaffPickDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.TodayBoardRowDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.WorkSummaryDto;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.dto.WorkSummaryRequest;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.export.AttendanceRegisterExcel;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendancePhotos;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceService;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.AttendanceSettingsService;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.LeaveService;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.StaffHoursService;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.service.WorkSummaryService;
import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import com.fleetmanagement.kitchencrmbackend.modules.permission.service.PermissionService;
import com.fleetmanagement.kitchencrmbackend.modules.permission.web.PermissionInterceptor;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import com.fleetmanagement.kitchencrmbackend.security.ViewerScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

/**
 * Attendance. Which permission each address needs is in PermissionInterceptor (the "Attendance"
 * block); the office rules and holidays are the administrator's alone (the role check below).
 * Staff check in for themselves only: there is no address that takes someone else's id except a
 * correction, which needs "Correct attendance".
 */
@RestController
@RequestMapping("/api/v1/attendance")
@CrossOrigin(origins = "*", maxAge = 3600)
public class AttendanceController {

    private static final Set<String> NOT_FOUND = Set.of(AttendanceService.STAFF_NOT_FOUND, LeaveService.NOT_FOUND,
            AttendanceSettingsService.HOLIDAY_NOT_FOUND);

    @Autowired
    private AttendanceService attendanceService;
    @Autowired
    private LeaveService leaveService;
    @Autowired
    private AttendanceSettingsService settingsService;
    @Autowired
    private StaffHoursService staffHoursService;
    @Autowired
    private WorkSummaryService workSummaryService;
    @Autowired
    private AttendancePhotos photos;
    @Autowired
    private PermissionService permissionService;

    private static <T> ResponseEntity<ApiResponse<T>> respond(ApiResponse<T> r) {
        if (Boolean.TRUE.equals(r.getSuccess())) {
            return ResponseEntity.ok(r);
        }
        if (NOT_FOUND.contains(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(r);
        }
        return ResponseEntity.badRequest().body(r);
    }

    // ---- the check-in button and one's own days (attendance.mark)

    @GetMapping("/me/today")
    public ResponseEntity<ApiResponse<MyTodayDto>> myToday(@AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(attendanceService.myToday(user)));
    }

    @PostMapping("/check-in")
    public ResponseEntity<ApiResponse<MyTodayDto>> checkIn(@RequestBody(required = false) CheckRequest body,
                                                           @AuthenticationPrincipal UserPrincipal user) {
        return respond(attendanceService.checkIn(user, body));
    }

    @PostMapping("/check-out")
    public ResponseEntity<ApiResponse<MyTodayDto>> checkOut(@RequestBody(required = false) CheckRequest body,
                                                            @AuthenticationPrincipal UserPrincipal user) {
        return respond(attendanceService.checkOut(user, body));
    }

    @GetMapping("/me/month")
    public ResponseEntity<ApiResponse<MyMonthDto>> myMonth(@RequestParam(required = false) String month,
                                                           @AuthenticationPrincipal UserPrincipal user) {
        return respond(attendanceService.myMonth(user, month == null ? currentMonth() : month));
    }

    /**
     * The photo of a check-in or check-out. Open in PermissionInterceptor and checked by
     * AttendancePhotos: the person may see their own, whoever has the register everyone's. Anyone
     * else is told there is none.
     */
    @GetMapping("/photos/{id}")
    public ResponseEntity<?> photo(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        byte[] image = photos.open(id, user);
        if (image == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(AttendancePhotos.NOT_FOUND));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(image);
    }

    // ---- the daily work summary: one's own (attendance.mark), everyone's for a day (attendance.register)

    @GetMapping("/me/work-summary")
    public ResponseEntity<ApiResponse<WorkSummaryDto>> myWorkSummary(@RequestParam(required = false) String date,
                                                                     @AuthenticationPrincipal UserPrincipal user) {
        return respond(workSummaryService.mine(user, date));
    }

    @PutMapping("/me/work-summary")
    public ResponseEntity<ApiResponse<WorkSummaryDto>> saveMyWorkSummary(@RequestBody(required = false) WorkSummaryRequest body,
                                                                         @AuthenticationPrincipal UserPrincipal user) {
        return respond(workSummaryService.save(user, body));
    }

    @GetMapping("/work-summaries")
    public ResponseEntity<ApiResponse<DailyWorkDto>> workSummaries(@RequestParam(required = false) String date) {
        return respond(workSummaryService.day(date));
    }

    /** The day's voice message (form: date, audio, audioSeconds); a new one replaces the old. */
    @PostMapping("/me/work-summary/voice")
    public ResponseEntity<ApiResponse<WorkSummaryDto>> saveMyWorkSummaryVoice(
            @RequestParam(value = "date", required = false) String date,
            @RequestParam(value = "audio", required = false) org.springframework.web.multipart.MultipartFile audio,
            @RequestParam(value = "audioSeconds", required = false) Integer seconds,
            @AuthenticationPrincipal UserPrincipal user) {
        return respond(workSummaryService.saveVoice(user, date, audio, seconds));
    }

    @DeleteMapping("/me/work-summary/voice")
    public ResponseEntity<ApiResponse<WorkSummaryDto>> deleteMyWorkSummaryVoice(@RequestParam(required = false) String date,
                                                                                @AuthenticationPrincipal UserPrincipal user) {
        return respond(workSummaryService.deleteVoice(user, date));
    }

    /**
     * A voice message to play: the person who recorded it, or whoever may see everyone's attendance.
     * Anyone else is told there is none.
     */
    @GetMapping("/work-summaries/voice/{id}")
    public ResponseEntity<?> workSummaryVoice(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        var voice = workSummaryService.voice(user, id);
        if (voice == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error(com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.WorkSummaryRules.VOICE_NOT_FOUND));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(voice.getContentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(voice.getData());
    }

    // ---- everyone (attendance.register, attendance.correct)

    @GetMapping("/today")
    public ResponseEntity<ApiResponse<List<TodayBoardRowDto>>> today() {
        return ResponseEntity.ok(ApiResponse.success(attendanceService.todayBoard()));
    }

    @GetMapping("/register")
    public ResponseEntity<ApiResponse<RegisterDto>> register(@RequestParam(required = false) String month) {
        return respond(attendanceService.register(month == null ? currentMonth() : month));
    }

    @GetMapping("/register/export")
    public ResponseEntity<?> export(@RequestParam(required = false) String month) {
        ApiResponse<RegisterDto> register = attendanceService.register(month == null ? currentMonth() : month);
        if (!Boolean.TRUE.equals(register.getSuccess())) {
            return respond(register);
        }
        byte[] file = AttendanceRegisterExcel.build(register.getData());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"attendance-" + register.getData().getMonth() + ".xlsx\"")
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(file);
    }

    @PutMapping("/records")
    public ResponseEntity<ApiResponse<AttendanceDayDto>> correct(@RequestBody(required = false) CorrectionRequest body,
                                                                 @AuthenticationPrincipal UserPrincipal user) {
        return respond(attendanceService.correct(body, user));
    }

    // ---- leave (attendance.leave, attendance.approve_leave)

    @PostMapping("/leave")
    public ResponseEntity<ApiResponse<LeaveRequestDto>> askLeave(@RequestBody(required = false) LeaveAskRequest body,
                                                                 @AuthenticationPrincipal UserPrincipal user) {
        return respond(leaveService.ask(body, user));
    }

    @GetMapping("/leave/mine")
    public ResponseEntity<ApiResponse<List<LeaveRequestDto>>> myLeave(@AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(leaveService.mine(user)));
    }

    @PutMapping("/leave/{id}/cancel")
    public ResponseEntity<ApiResponse<LeaveRequestDto>> cancelLeave(@PathVariable Long id,
                                                                    @AuthenticationPrincipal UserPrincipal user) {
        return respond(leaveService.cancel(id, user));
    }

    @GetMapping("/leave")
    public ResponseEntity<ApiResponse<List<LeaveRequestDto>>> leaveRequests(@RequestParam(required = false) String status) {
        return respond(leaveService.list(status));
    }

    @PutMapping("/leave/{id}/decide")
    public ResponseEntity<ApiResponse<LeaveRequestDto>> decideLeave(@PathVariable Long id,
                                                                    @RequestBody(required = false) LeaveDecisionRequest body,
                                                                    @AuthenticationPrincipal UserPrincipal user) {
        return respond(leaveService.decide(id, body, user));
    }

    /** Leave for a staff member (body.userId), approved at once by whoever may approve leave. */
    @PostMapping("/leave/record")
    public ResponseEntity<ApiResponse<LeaveRequestDto>> recordLeave(@RequestBody(required = false) LeaveAskRequest body,
                                                                    @AuthenticationPrincipal UserPrincipal user) {
        return respond(leaveService.record(body, user));
    }

    /** Approved leave taken back by whoever may approve leave: a recording or an approval that was a mistake. */
    @PutMapping("/leave/{id}/revoke")
    public ResponseEntity<ApiResponse<LeaveRequestDto>> revokeLeave(@PathVariable Long id,
                                                                    @RequestBody(required = false) LeaveDecisionRequest body,
                                                                    @AuthenticationPrincipal UserPrincipal user) {
        return respond(leaveService.revoke(id, body, user));
    }

    /** Whom leave can be recorded for. */
    @GetMapping("/leave/staff")
    public ResponseEntity<ApiResponse<List<StaffPickDto>>> leaveStaff() {
        return ResponseEntity.ok(ApiResponse.success(leaveService.staffForLeave()));
    }

    // ---- rules and holidays

    /**
     * Open in PermissionInterceptor and checked here instead: anyone with any attendance permission
     * may read the office hours and holidays (the button, their own month and the register all
     * show them), which one rule there cannot say.
     */
    @GetMapping("/settings")
    public ResponseEntity<ApiResponse<AttendanceSettingsDto>> settings(@AuthenticationPrincipal UserPrincipal user) {
        if (!ViewerScope.isSuperAdmin(user)
                && !permissionService.can(user, Permission.ATTENDANCE_MARK)
                && !permissionService.can(user, Permission.ATTENDANCE_LEAVE)
                && !permissionService.can(user, Permission.ATTENDANCE_REGISTER)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error(PermissionInterceptor.message(Permission.ATTENDANCE_MARK)));
        }
        return ResponseEntity.ok(ApiResponse.success(settingsService.settings()));
    }

    @PutMapping("/settings")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<AttendanceSettingsDto>> saveSettings(
            @RequestBody(required = false) AttendanceSettingsRequest body) {
        return respond(settingsService.saveRules(body));
    }

    @PutMapping("/settings/office-location")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<AttendanceSettingsDto>> saveOfficeLocation(
            @RequestBody(required = false) OfficeLocationRequest body) {
        return respond(settingsService.saveOfficeLocation(body));
    }

    // ---- staff with rules of their own: hours, remote work, days off, paid leave

    @GetMapping("/staff-hours")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<List<StaffHoursDto>>> staffHours() {
        return ResponseEntity.ok(ApiResponse.success(staffHoursService.list()));
    }

    @PutMapping("/staff-hours")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<List<StaffHoursDto>>> saveStaffHours(
            @RequestBody(required = false) StaffHoursRequest body, @AuthenticationPrincipal UserPrincipal user) {
        return respond(staffHoursService.save(body, user));
    }

    @PostMapping("/holidays")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<AttendanceSettingsDto>> addHoliday(@RequestBody(required = false) HolidayRequest body) {
        return respond(settingsService.addHoliday(body));
    }

    @DeleteMapping("/holidays/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<AttendanceSettingsDto>> deleteHoliday(@PathVariable Long id) {
        return respond(settingsService.deleteHoliday(id));
    }

    private static String currentMonth() {
        return java.time.YearMonth.now().toString();
    }
}
