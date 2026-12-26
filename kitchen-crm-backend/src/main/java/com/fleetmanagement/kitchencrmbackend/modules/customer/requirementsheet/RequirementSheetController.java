package com.fleetmanagement.kitchencrmbackend.modules.customer.requirementsheet;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * A customer's requirement sheet on the customer page. Seeing it needs "See customer details",
 * changing it "Requirement sheet" (both in PermissionInterceptor). The designer's read-only copy is
 * GET /api/v1/design-jobs/{id}/requirement-sheet.
 */
@RestController
@RequestMapping("/api/v1/customers/{customerId}/requirement-sheet")
@CrossOrigin(origins = "*", maxAge = 3600)
public class RequirementSheetController {

    @Autowired
    private RequirementSheetService service;

    private static <T> ResponseEntity<ApiResponse<T>> respond(ApiResponse<T> r) {
        if (Boolean.TRUE.equals(r.getSuccess())) {
            return ResponseEntity.ok(r);
        }
        if (RequirementSheetService.CUSTOMER_NOT_FOUND.equals(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(r);
        }
        return ResponseEntity.badRequest().body(r);
    }

    /** One sheet (?sheet=main | id | new-wardrobe; the first when left out), with the list of all of them. */
    @GetMapping
    public ResponseEntity<ApiResponse<RequirementSheetDto>> get(@PathVariable Long customerId,
                                                                @RequestParam(value = "sheet", required = false) String sheet) {
        return respond(service.get(customerId, sheet, null));
    }

    /** Add a kitchen or a wardrobe sheet: {"kind": "KITCHEN" | "WARDROBE", "name": "…"}. */
    @PostMapping("/sheets")
    public ResponseEntity<ApiResponse<RequirementSheetDto>> addSheet(@PathVariable Long customerId,
                                                                     @RequestBody(required = false) java.util.Map<String, Object> body) {
        Object kind = body == null ? null : body.get("kind");
        Object name = body == null ? null : body.get("name");
        return respond(service.addSheet(customerId, kind == null ? null : kind.toString(), name == null ? null : name.toString()));
    }

    /** Rename a sheet: {"name": "…"}. */
    @PutMapping("/sheets/{sheet}")
    public ResponseEntity<ApiResponse<RequirementSheetDto>> renameSheet(@PathVariable Long customerId, @PathVariable String sheet,
                                                                        @RequestBody(required = false) java.util.Map<String, Object> body) {
        Object name = body == null ? null : body.get("name");
        return respond(service.renameSheet(customerId, sheet, name == null ? null : name.toString()));
    }

    /** Remove an added sheet with everything in it. */
    @DeleteMapping("/sheets/{sheet}")
    public ResponseEntity<ApiResponse<RequirementSheetDto>> removeSheet(@PathVariable Long customerId, @PathVariable String sheet) {
        return respond(service.removeSheet(customerId, sheet));
    }

    /** Only the items sent change; see RequirementSheetSaveRequest. */
    @PutMapping
    public ResponseEntity<ApiResponse<RequirementSheetDto>> save(@PathVariable Long customerId,
                                                                 @RequestParam(value = "sheet", required = false) String sheet,
                                                                 @RequestBody(required = false) RequirementSheetSaveRequest body,
                                                                 @AuthenticationPrincipal UserPrincipal user) {
        return respond(service.save(customerId, sheet, body,
                user != null ? user.getId() : null, user != null ? user.getName() : null));
    }
}
