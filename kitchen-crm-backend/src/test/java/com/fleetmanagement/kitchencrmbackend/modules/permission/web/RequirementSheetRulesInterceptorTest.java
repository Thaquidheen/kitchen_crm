package com.fleetmanagement.kitchencrmbackend.modules.permission.web;

import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RequirementSheetRulesInterceptorTest {

    private static final String BASE = "/api/v1/customers/5/requirement-sheet";

    @Test
    void readingIsSeeingTheCustomer() {
        assertEquals(Permission.CUSTOMERS_VIEW, PermissionInterceptor.needed("GET", BASE));
        assertEquals(Permission.CUSTOMERS_VIEW, PermissionInterceptor.needed("GET", BASE + "/sheets"));
    }

    @Test
    void changingSheetsIsChangingTheRequirements() {
        assertEquals(Permission.CUSTOMERS_REQUIREMENTS, PermissionInterceptor.needed("PUT", BASE));
        assertEquals(Permission.CUSTOMERS_REQUIREMENTS, PermissionInterceptor.needed("POST", BASE + "/sheets"));
        assertEquals(Permission.CUSTOMERS_REQUIREMENTS, PermissionInterceptor.needed("PUT", BASE + "/sheets/12"));
        assertEquals(Permission.CUSTOMERS_REQUIREMENTS, PermissionInterceptor.needed("DELETE", BASE + "/sheets/12"));
        assertEquals(Permission.CUSTOMERS_REQUIREMENTS, PermissionInterceptor.needed("PUT", BASE + "/sheets/main"));
    }
}
