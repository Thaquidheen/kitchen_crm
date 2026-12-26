package com.fleetmanagement.kitchencrmbackend.modules.complaint.controller;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.Detail;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.ListPage;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.entity.ComplaintAttachment;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.rules.ComplaintRules;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.service.ComplaintService;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.service.ComplaintService.Files;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * Service complaints. Reading needs "See complaints", everything else "Register and update
 * complaints" (PermissionInterceptor). Literal paths before /{id}. The POSTs take a form (multipart)
 * without insisting on one, so a request with no form gets the checks' own words.
 */
@RestController
@RequestMapping("/api/v1/service-complaints")
@CrossOrigin(origins = "*", maxAge = 3600)
public class ComplaintController {

    @Autowired
    private ComplaintService service;

    private static <T> ResponseEntity<ApiResponse<T>> respond(ApiResponse<T> r) {
        if (Boolean.TRUE.equals(r.getSuccess())) {
            return ResponseEntity.ok(r);
        }
        if (ComplaintRules.NOT_FOUND.equals(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(r);
        }
        if (ComplaintRules.ONLY_ADMIN.equals(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(r);
        }
        if (ComplaintRules.NOT_NOW.equals(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(r);
        }
        return ResponseEntity.badRequest().body(r);
    }

    /** All complaints, or one customer's ({@code customerId}). */
    @GetMapping
    public ResponseEntity<ApiResponse<ListPage>> list(@RequestParam(value = "customerId", required = false) Long customerId,
                                                      @AuthenticationPrincipal UserPrincipal user) {
        return respond(service.list(user, customerId));
    }

    /** A photo or a voice message. Needs the sign-in, so the screens fetch it rather than link to it. */
    @GetMapping("/attachments/{id}")
    public ResponseEntity<?> attachment(@PathVariable Long id) {
        ComplaintAttachment a = service.file(id);
        if (a == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error("File not found"));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getContentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "inline")
                .body(a.getData());
    }

    /** Register a complaint: form fields plus up to six photos ("images") and one voice message ("audio"). */
    @PostMapping
    public ResponseEntity<ApiResponse<Detail>> register(@RequestParam(value = "customerId", required = false) Long customerId,
                                                        @RequestParam(value = "projectType", required = false) String projectType,
                                                        @RequestParam(value = "category", required = false) String category,
                                                        @RequestParam(value = "title", required = false) String title,
                                                        @RequestParam(value = "reportedVia", required = false) String reportedVia,
                                                        @RequestParam(value = "body", required = false) String body,
                                                        @RequestParam(value = "images", required = false) List<MultipartFile> images,
                                                        @RequestParam(value = "audio", required = false) MultipartFile audio,
                                                        @RequestParam(value = "audioSeconds", required = false) Integer seconds,
                                                        @AuthenticationPrincipal UserPrincipal user) {
        Files files = service.read(images, audio, seconds);
        if (files.error() != null) {
            return respond(ApiResponse.error(files.error()));
        }
        return respond(service.register(user, customerId, projectType, category, title, reportedVia, body, files.uploads()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Detail>> get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return respond(service.get(user, id));
    }

    /** A note, or a step (START, RESOLVE, REOPEN) with an optional note, photos and a voice message. */
    @PostMapping("/{id}/entries")
    public ResponseEntity<ApiResponse<Detail>> act(@PathVariable Long id,
                                                   @RequestParam(value = "action", required = false) String action,
                                                   @RequestParam(value = "body", required = false) String body,
                                                   @RequestParam(value = "images", required = false) List<MultipartFile> images,
                                                   @RequestParam(value = "audio", required = false) MultipartFile audio,
                                                   @RequestParam(value = "audioSeconds", required = false) Integer seconds,
                                                   @AuthenticationPrincipal UserPrincipal user) {
        Files files = service.read(images, audio, seconds);
        if (files.error() != null) {
            return respond(ApiResponse.error(files.error()));
        }
        return respond(service.act(user, id, action, body, files.uploads()));
    }

    /** Correct what was registered: {"title", "category", "projectType", "reportedVia"} (any of them). */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Detail>> edit(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body,
                                                    @AuthenticationPrincipal UserPrincipal user) {
        return respond(service.edit(user, id, str(body, "title"), str(body, "category"), str(body, "projectType"),
                str(body, "reportedVia")));
    }

    /** The administrator removes a complaint registered by mistake. */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Boolean>> delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return respond(service.delete(user, id));
    }

    private static String str(Map<String, Object> body, String key) {
        Object v = body == null ? null : body.get(key);
        return v == null ? null : v.toString();
    }
}
