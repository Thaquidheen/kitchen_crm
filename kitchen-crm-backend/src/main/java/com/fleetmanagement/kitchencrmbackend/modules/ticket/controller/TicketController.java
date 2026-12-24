package com.fleetmanagement.kitchencrmbackend.modules.ticket.controller;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Detail;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Feed;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.ListPage;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.TicketAttachment;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.rules.TicketRules;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.service.TicketService;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.service.TicketService.Files;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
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
 * Tickets. Everything here needs "Report problems and ideas" (PermissionInterceptor); who may see
 * or move which ticket is decided in {@link TicketService}. Literal paths before /{id}.
 *
 * <p>The two POSTs take a form (multipart) but do not insist on one: a request with no form at all
 * reaches the same checks and gets their words ("write something…"), not a type error.
 */
@RestController
@RequestMapping("/api/v1/tickets")
@CrossOrigin(origins = "*", maxAge = 3600)
public class TicketController {

    @Autowired
    private TicketService service;

    private static <T> ResponseEntity<ApiResponse<T>> respond(ApiResponse<T> r) {
        if (Boolean.TRUE.equals(r.getSuccess())) {
            return ResponseEntity.ok(r);
        }
        if (TicketRules.NOT_FOUND.equals(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(r);
        }
        if (TicketRules.NOT_ALLOWED.equals(r.getMessage()) || TicketRules.ONLY_ADMIN.equals(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(r);
        }
        if (TicketRules.NOT_NOW.equals(r.getMessage())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(r);
        }
        return ResponseEntity.badRequest().body(r);
    }

    @GetMapping
    public ResponseEntity<ApiResponse<ListPage>> list(@AuthenticationPrincipal UserPrincipal user) {
        return respond(service.list(user));
    }

    @GetMapping("/feed")
    public ResponseEntity<ApiResponse<Feed>> feed(@AuthenticationPrincipal UserPrincipal user) {
        return respond(service.feed(user));
    }

    /** A screenshot or a voice message. Needs the sign-in, so the screens fetch it rather than link to it. */
    @GetMapping("/attachments/{id}")
    public ResponseEntity<?> attachment(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        TicketAttachment a = service.file(user, id);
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

    /** Raise a ticket: form fields plus up to six screenshots ("images") and one voice message ("audio"). */
    @PostMapping
    public ResponseEntity<ApiResponse<Detail>> raise(@RequestParam(value = "kind", required = false) String kind,
                                                     @RequestParam(value = "title", required = false) String title,
                                                     @RequestParam(value = "page", required = false) String page,
                                                     @RequestParam(value = "priority", required = false) String priority,
                                                     @RequestParam(value = "body", required = false) String body,
                                                     @RequestParam(value = "images", required = false) List<MultipartFile> images,
                                                     @RequestParam(value = "audio", required = false) MultipartFile audio,
                                                     @RequestParam(value = "audioSeconds", required = false) Integer seconds,
                                                     @AuthenticationPrincipal UserPrincipal user) {
        Files files = service.read(images, audio, seconds);
        if (files.error() != null) {
            return respond(ApiResponse.error(files.error()));
        }
        return respond(service.raise(user, kind, title, page, priority, body, files.uploads()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Detail>> get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return respond(service.get(user, id));
    }

    /** Seen up to the timeline entry the screen showed ({@code upTo}); without it, up to the newest. */
    @PutMapping("/{id}/seen")
    public ResponseEntity<ApiResponse<Boolean>> seen(@PathVariable Long id,
                                                     @RequestParam(value = "upTo", required = false) Long upTo,
                                                     @AuthenticationPrincipal UserPrincipal user) {
        return respond(service.seen(user, id, upTo));
    }

    /**
     * A note, or a step (START, SEND_TO_VERIFY, VERIFY, REOPEN, CLOSE) with an optional note, plus
     * screenshots and a voice message. No action means a plain note.
     */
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

    /** The administrator sets the kind (bug or feature) or the priority. */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Detail>> classify(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body,
                                                        @AuthenticationPrincipal UserPrincipal user) {
        Object kind = body == null ? null : body.get("kind");
        Object priority = body == null ? null : body.get("priority");
        return respond(service.classify(user, id, kind == null ? null : kind.toString(),
                priority == null ? null : priority.toString()));
    }
}
