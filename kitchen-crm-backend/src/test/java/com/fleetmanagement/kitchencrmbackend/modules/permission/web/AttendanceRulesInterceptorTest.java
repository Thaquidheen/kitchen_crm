package com.fleetmanagement.kitchencrmbackend.modules.permission.web;

import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Which permission each attendance address needs (the "attendance" block of PermissionInterceptor). */
class AttendanceRulesInterceptorTest {

    private static final String BASE = "/api/v1/attendance";

    @Test
    void ownAttendanceNeedsCheckInAndOut() {
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("GET", BASE + "/me/today"));
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("HEAD", BASE + "/me/today"));
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("GET", BASE + "/me/month"));
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("POST", BASE + "/check-in"));
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("POST", BASE + "/check-out"));
    }

    @Test
    void everyonesAttendance() {
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/today"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/register"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/register/export"));
        assertEquals(Permission.ATTENDANCE_CORRECT, PermissionInterceptor.needed("PUT", BASE + "/records"));
    }

    @Test
    void workSummaryOwnByCheckInEveryonesByTheRegister() {
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("GET", BASE + "/me/work-summary"));
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("PUT", BASE + "/me/work-summary"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/work-summaries"));
        // Anything else at these addresses falls to the closed last rule.
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("DELETE", BASE + "/me/work-summary"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("POST", BASE + "/work-summaries"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/me/work-summary/5"));
        // The voice message: recorded and removed with check-in, played as checked in the service.
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("POST", BASE + "/me/work-summary/voice"));
        assertEquals(Permission.ATTENDANCE_MARK, PermissionInterceptor.needed("DELETE", BASE + "/me/work-summary/voice"));
        assertNull(PermissionInterceptor.needed("GET", BASE + "/work-summaries/voice/7"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("PUT", BASE + "/me/work-summary/voice"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/work-summaries/voice/7/x"));
    }

    @Test
    void aPhotoIsCheckedByWhoItIsOf() {
        // open here: one's own or, with the register, anyone's (AttendancePhotos decides)
        assertNull(PermissionInterceptor.needed("GET", BASE + "/photos/7"));
        // nothing else under it is
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/photos"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/photos/7/x"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("DELETE", BASE + "/photos/7"));
    }

    @Test
    void leave() {
        assertEquals(Permission.ATTENDANCE_LEAVE, PermissionInterceptor.needed("POST", BASE + "/leave"));
        assertEquals(Permission.ATTENDANCE_LEAVE, PermissionInterceptor.needed("GET", BASE + "/leave/mine"));
        assertEquals(Permission.ATTENDANCE_LEAVE, PermissionInterceptor.needed("PUT", BASE + "/leave/7/cancel"));
        assertEquals(Permission.ATTENDANCE_APPROVE_LEAVE, PermissionInterceptor.needed("GET", BASE + "/leave"));
        assertEquals(Permission.ATTENDANCE_APPROVE_LEAVE, PermissionInterceptor.needed("PUT", BASE + "/leave/7/decide"));
        // an id Spring would also read as 7 is caught by the same one-segment rule
        assertEquals(Permission.ATTENDANCE_APPROVE_LEAVE, PermissionInterceptor.needed("PUT", BASE + "/leave/0x7/decide"));
        // recording leave for someone, and the list of staff it can be recorded for
        assertEquals(Permission.ATTENDANCE_APPROVE_LEAVE, PermissionInterceptor.needed("POST", BASE + "/leave/record"));
        assertEquals(Permission.ATTENDANCE_APPROVE_LEAVE, PermissionInterceptor.needed("GET", BASE + "/leave/staff"));
        // taking approved leave back is for whoever may approve it, cancelling one's own request for the person
        assertEquals(Permission.ATTENDANCE_APPROVE_LEAVE, PermissionInterceptor.needed("PUT", BASE + "/leave/7/revoke"));
        assertEquals(Permission.ATTENDANCE_APPROVE_LEAVE, PermissionInterceptor.needed("PUT", BASE + "/leave/0x7/revoke"));
        // but asking for one's own leave stays with the person
        assertEquals(Permission.ATTENDANCE_LEAVE, PermissionInterceptor.needed("POST", BASE + "/leave"));
    }

    @Test
    void rulesAndHolidaysAreOpenHereAndCheckedOnTheController() {
        assertNull(PermissionInterceptor.needed("GET", BASE + "/settings"));
        assertNull(PermissionInterceptor.needed("PUT", BASE + "/settings"));
        assertNull(PermissionInterceptor.needed("PUT", BASE + "/settings/office-location"));
        assertNull(PermissionInterceptor.needed("GET", BASE + "/staff-hours"));
        assertNull(PermissionInterceptor.needed("PUT", BASE + "/staff-hours"));
        assertNull(PermissionInterceptor.needed("POST", BASE + "/holidays"));
        assertNull(PermissionInterceptor.needed("DELETE", BASE + "/holidays/3"));
    }

    @Test
    void anythingElseUnderAttendanceIsClosed() {
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/something-new"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("DELETE", BASE + "/records"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/me/today/extra"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("PUT", BASE + "/settings/other"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("PUT", BASE + "/settings/office-location/x"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("PUT", BASE + "/staff-hours/5"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/staff-hours/x"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("PUT", BASE + "/leave/record"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("GET", BASE + "/leave/staff/5"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("POST", BASE + "/leave/7/revoke"));
        assertEquals(Permission.ATTENDANCE_REGISTER, PermissionInterceptor.needed("PUT", BASE + "/leave/7/revoke/x"));
    }
}
