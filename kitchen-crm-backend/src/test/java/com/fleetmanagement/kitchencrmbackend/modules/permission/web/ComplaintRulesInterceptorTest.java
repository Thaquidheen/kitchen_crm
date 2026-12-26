package com.fleetmanagement.kitchencrmbackend.modules.permission.web;

import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComplaintRulesInterceptorTest {

    private static final String BASE = "/api/v1/service-complaints";

    @Test
    void readingNeedsSeeComplaints() {
        for (String m : new String[] {"GET", "HEAD"}) {
            assertEquals(Permission.SERVICE_VIEW, PermissionInterceptor.needed(m, BASE), m);
            assertEquals(Permission.SERVICE_VIEW, PermissionInterceptor.needed(m, BASE + "/7"), m);
            assertEquals(Permission.SERVICE_VIEW, PermissionInterceptor.needed(m, BASE + "/attachments/3"), m);
        }
    }

    @Test
    void everythingElseNeedsRegisterAndUpdate() {
        for (String m : new String[] {"POST", "PUT", "DELETE", "PATCH"}) {
            assertEquals(Permission.SERVICE_EDIT, PermissionInterceptor.needed(m, BASE), m);
            assertEquals(Permission.SERVICE_EDIT, PermissionInterceptor.needed(m, BASE + "/7"), m);
            assertEquals(Permission.SERVICE_EDIT, PermissionInterceptor.needed(m, BASE + "/7/entries"), m);
        }
    }

    @Test
    void updatingNeedsSeeing() {
        assertEquals(Permission.SERVICE_VIEW, Permission.SERVICE_EDIT.requires());
        assertEquals("Service", Permission.SERVICE_EDIT.module());
    }
}
