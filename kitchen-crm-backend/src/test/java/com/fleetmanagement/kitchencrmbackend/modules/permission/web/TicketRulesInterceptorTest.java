package com.fleetmanagement.kitchencrmbackend.modules.permission.web;

import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TicketRulesInterceptorTest {

    private static final String BASE = "/api/v1/tickets";

    @Test
    void everythingUnderTicketsNeedsReportProblems() {
        for (String m : new String[] {"GET", "HEAD", "POST", "PUT", "DELETE", "PATCH"}) {
            assertEquals(Permission.TICKETS_RAISE, PermissionInterceptor.needed(m, BASE), m);
            assertEquals(Permission.TICKETS_RAISE, PermissionInterceptor.needed(m, BASE + "/"), m);
            assertEquals(Permission.TICKETS_RAISE, PermissionInterceptor.needed(m, BASE + "/7"), m);
            assertEquals(Permission.TICKETS_RAISE, PermissionInterceptor.needed(m, BASE + "/7/entries"), m);
            assertEquals(Permission.TICKETS_RAISE, PermissionInterceptor.needed(m, BASE + "/attachments/3"), m);
            assertEquals(Permission.TICKETS_RAISE, PermissionInterceptor.needed(m, BASE + "/feed"), m);
        }
    }

    @Test
    void seeingAllNeedsRaisingToo() {
        assertEquals(Permission.TICKETS_RAISE, Permission.TICKETS_VIEW_ALL.requires());
        assertEquals("Tickets", Permission.TICKETS_VIEW_ALL.module());
    }
}
