package com.fleetmanagement.kitchencrmbackend.modules.complaint.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.auth.entity.User;
import com.fleetmanagement.kitchencrmbackend.modules.auth.repository.UserRepository;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.Attachment;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.Detail;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.Entry;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.ListPage;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.Row;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.dto.ComplaintDtos.Upload;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.entity.Complaint;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.entity.ComplaintAttachment;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.entity.ComplaintEntry;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.repository.ComplaintAttachmentRepository;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.repository.ComplaintEntryRepository;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.repository.ComplaintRepository;
import com.fleetmanagement.kitchencrmbackend.modules.complaint.rules.ComplaintRules;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.Customer;
import com.fleetmanagement.kitchencrmbackend.modules.customer.entity.ProjectTypes;
import com.fleetmanagement.kitchencrmbackend.modules.customer.repository.CustomerRepository;
import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import com.fleetmanagement.kitchencrmbackend.modules.permission.service.PermissionService;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.rules.TicketRules;
import com.fleetmanagement.kitchencrmbackend.security.UserPrincipal;
import com.fleetmanagement.kitchencrmbackend.security.ViewerScope;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Service: customer complaints. Staff register a complaint when the customer calls and move it
 * Open → In progress → Resolved (and back to Open if it comes again), with notes, photos and voice
 * messages. Seeing them needs "See complaints"; everything else "Register and update complaints"
 * (both checked by the PermissionInterceptor; "can edit" is also worked out here for the screen).
 */
@Service
public class ComplaintService {

    @Autowired
    private ComplaintRepository complaints;
    @Autowired
    private ComplaintEntryRepository entries;
    @Autowired
    private ComplaintAttachmentRepository attachments;
    @Autowired
    private CustomerRepository customers;
    @Autowired
    private UserRepository users;
    @Autowired
    private PermissionService permissions;

    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private boolean canEdit(UserPrincipal user) {
        return ViewerScope.isSuperAdmin(user) || permissions.can(user, Permission.SERVICE_EDIT);
    }

    private Map<Long, String> names(Collection<Long> ids) {
        Set<Long> wanted = new HashSet<>(ids);
        wanted.remove(null);
        if (wanted.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> out = new HashMap<>();
        for (User u : users.findAllById(wanted)) {
            out.put(u.getId(), u.getName());
        }
        return out;
    }

    /**
     * Who may see the customer's phone and street address: as everywhere else in the CRM, only
     * someone with "See customer details". Without it a complaint shows the name and the place.
     */
    private boolean seesCustomer(UserPrincipal user) {
        return ViewerScope.isSuperAdmin(user) || permissions.can(user, Permission.CUSTOMERS_VIEW);
    }

    private static String phoneOf(Customer c, boolean full) {
        return c == null || !full ? null : c.getContact();
    }

    /** The place; with full sight, the street address when no place was written. */
    private static String placeOf(Customer c, boolean full) {
        if (c == null) {
            return null;
        }
        boolean hasPlace = c.getPlace() != null && !c.getPlace().isBlank();
        return hasPlace ? c.getPlace() : full ? c.getAddress() : null;
    }

    // ------------------------------------------------------------------------------------ reading

    /** Every complaint, newest activity first; or one customer's when {@code customerId} is given. */
    @Transactional(readOnly = true)
    public ApiResponse<ListPage> list(UserPrincipal user, Long customerId) {
        List<Complaint> found = customerId == null ? complaints.findAllByOrderByLastActivityAtDesc()
                : complaints.findByCustomerIdOrderByLastActivityAtDesc(customerId);
        Map<Long, Customer> who = new HashMap<>();
        for (Customer c : customers.findAllById(found.stream().map(Complaint::getCustomerId).toList())) {
            who.put(c.getId(), c);
        }
        Set<Long> people = new HashSet<>();
        found.forEach(c -> {
            people.add(c.getRegisteredBy());
            people.add(c.getLastActivityBy());
        });
        Map<Long, String> staff = names(people);
        Map<Long, Integer> notes = new HashMap<>();
        if (!found.isEmpty()) {
            for (Object[] r : entries.countByComplaint(found.stream().map(Complaint::getId).toList())) {
                notes.put(((Number) r[0]).longValue(), Math.max(0, ((Number) r[1]).intValue() - 1));
            }
        }
        boolean full = seesCustomer(user);
        List<Row> rows = found.stream().map(c -> {
            Customer cu = who.get(c.getCustomerId());
            return new Row(c.getId(), c.getCustomerId(), cu == null ? null : cu.getName(),
                    phoneOf(cu, full), placeOf(cu, full), c.getProjectType(), c.getCategory(),
                    c.getTitle(), c.getReportedVia(), c.getStatus(), staff.get(c.getRegisteredBy()),
                    c.getCreatedAt(), c.getLastActivityAt(), staff.get(c.getLastActivityBy()), c.getResolvedAt(),
                    notes.getOrDefault(c.getId(), 0));
        }).toList();
        int open = (int) found.stream().filter(c -> ComplaintRules.OPEN.equals(c.getStatus())).count();
        int busy = (int) found.stream().filter(c -> ComplaintRules.IN_PROGRESS.equals(c.getStatus())).count();
        int done = (int) found.stream().filter(c -> ComplaintRules.RESOLVED.equals(c.getStatus())).count();
        return ApiResponse.success(new ListPage(rows, open, busy, done, canEdit(user)));
    }

    @Transactional(readOnly = true)
    public ApiResponse<Detail> get(UserPrincipal user, Long id) {
        Complaint c = id == null ? null : complaints.findById(id).orElse(null);
        if (c == null) {
            return ApiResponse.error(ComplaintRules.NOT_FOUND);
        }
        return ApiResponse.success(detail(c, user));
    }

    private Detail detail(Complaint c, UserPrincipal user) {
        List<ComplaintEntry> timeline = entries.findByComplaintIdOrderByIdAsc(c.getId());
        Map<Long, List<Attachment>> files = new HashMap<>();
        for (ComplaintAttachmentRepository.Meta m : attachments.findMetaByComplaintId(c.getId())) {
            files.computeIfAbsent(m.getEntryId(), k -> new ArrayList<>())
                    .add(new Attachment(m.getId(), m.getKind(), m.getContentType(), m.getSizeBytes(), m.getSeconds()));
        }
        Set<Long> people = new HashSet<>();
        people.add(c.getRegisteredBy());
        people.add(c.getResolvedBy());
        timeline.forEach(e -> people.add(e.getAuthorId()));
        Map<Long, String> who = names(people);
        List<Entry> list = timeline.stream().map(e -> new Entry(e.getId(), e.getAction(), e.getFromStatus(),
                e.getToStatus(), e.getBody(), e.getAuthorId(), who.get(e.getAuthorId()), e.getCreatedAt(),
                files.getOrDefault(e.getId(), List.of()))).toList();
        Customer cu = customers.findById(c.getCustomerId()).orElse(null);
        List<String> types = cu == null ? List.of()
                : ProjectTypes.list(cu.getProjectTypes()).stream().map(Enum::name).toList();
        boolean edit = canEdit(user);
        boolean full = seesCustomer(user);
        return new Detail(c.getId(), c.getCustomerId(), cu == null ? null : cu.getName(),
                phoneOf(cu, full), placeOf(cu, full), types, c.getProjectType(), c.getCategory(),
                c.getTitle(), c.getReportedVia(), c.getStatus(), c.getRegisteredBy(), who.get(c.getRegisteredBy()),
                c.getCreatedAt(), c.getLastActivityAt(), c.getResolvedAt(), who.get(c.getResolvedBy()), edit,
                ViewerScope.isSuperAdmin(user), edit ? ComplaintRules.allowed(c.getStatus()) : List.of(), list);
    }

    /** A photo or voice message of a complaint (who may see complaints is checked by the interceptor). */
    @Transactional(readOnly = true)
    public ComplaintAttachment file(Long attachmentId) {
        return attachmentId == null ? null : attachments.findById(attachmentId).orElse(null);
    }

    // ------------------------------------------------------------------------------------ writing

    /** The files of one form, checked before anything is written; an error message instead when one is wrong. */
    public record Files(List<Upload> uploads, String error) {
        static Files bad(String message) {
            return new Files(List.of(), message);
        }
    }

    /** Same limits and checks as on tickets: up to six photos (2 MB each) and one voice message (5 MB). */
    public Files read(List<MultipartFile> images, MultipartFile audio, Integer seconds) {
        List<Upload> out = new ArrayList<>();
        List<MultipartFile> pics = images == null ? List.of()
                : images.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (pics.size() > TicketRules.IMAGES_PER_ENTRY) {
            return Files.bad("Add at most " + TicketRules.IMAGES_PER_ENTRY + " photos at a time");
        }
        try {
            for (MultipartFile f : pics) {
                if (f.getSize() > TicketRules.IMAGE_MAX_BYTES) {
                    return Files.bad("A photo can be at most 2 MB");
                }
                byte[] data = f.getBytes();
                String type = TicketRules.imageType(data);
                if (type == null) {
                    return Files.bad("A photo must be a JPEG, PNG or WebP picture");
                }
                out.add(new Upload(TicketRules.IMAGE, type, data, null));
            }
            if (audio != null && !audio.isEmpty()) {
                if (audio.getSize() > TicketRules.AUDIO_MAX_BYTES) {
                    return Files.bad(TicketRules.AUDIO_TOO_BIG);
                }
                byte[] data = audio.getBytes();
                String type = TicketRules.audioType(data);
                if (type == null) {
                    return Files.bad(TicketRules.NOT_AUDIO);
                }
                out.add(new Upload(TicketRules.AUDIO, type, data, TicketRules.seconds(seconds)));
            }
        } catch (IOException e) {
            return Files.bad("The files could not be read: try again");
        }
        return new Files(out, null);
    }

    /** Checks a line of "what is wrong"; the cleaned line, or null with {@code error[0]} set. */
    private static String title(String raw, String[] error) {
        String t = TicketRules.clean(raw);
        if (t == null || t.isEmpty()) {
            error[0] = ComplaintRules.TITLE_REQUIRED;
            return null;
        }
        t = t.replace('\n', ' ');
        if (!TicketRules.fits(t, ComplaintRules.TITLE_MAX)) {
            error[0] = ComplaintRules.TITLE_TOO_LONG;
            return null;
        }
        return t;
    }

    @Transactional
    public ApiResponse<Detail> register(UserPrincipal user, Long customerId, String projectType, String category,
                                        String rawTitle, String reportedVia, String body, List<Upload> uploads) {
        if (customerId == null) {
            return ApiResponse.error(ComplaintRules.CUSTOMER_REQUIRED);
        }
        Customer cu = customers.findById(customerId).orElse(null);
        if (cu == null) {
            return ApiResponse.error(ComplaintRules.CUSTOMER_NOT_FOUND);
        }
        String[] error = new String[1];
        String ti = title(rawTitle, error);
        if (ti == null) {
            return ApiResponse.error(error[0]);
        }
        String cat = ComplaintRules.word(category);
        cat = cat == null ? "OTHER" : cat;
        if (!ComplaintRules.CATEGORIES.contains(cat)) {
            return ApiResponse.error(ComplaintRules.CATEGORY_UNKNOWN);
        }
        String via = ComplaintRules.word(reportedVia);
        via = via == null ? "PHONE" : via;
        if (!ComplaintRules.CHANNELS.contains(via)) {
            return ApiResponse.error(ComplaintRules.CHANNEL_UNKNOWN);
        }
        String type = ComplaintRules.word(projectType);
        if (type != null && !ComplaintRules.PROJECT_TYPES.contains(type)) {
            return ApiResponse.error(ComplaintRules.TYPE_UNKNOWN);
        }
        if (type == null) {
            // A customer with one kind of project: that one.
            List<Customer.ProjectType> types = ProjectTypes.list(cu.getProjectTypes());
            type = types.size() == 1 ? types.get(0).name() : null;
        }
        String text = TicketRules.clean(body);
        text = text == null || text.isEmpty() ? null : text;
        if (!TicketRules.fits(text, ComplaintRules.BODY_MAX)) {
            return ApiResponse.error(ComplaintRules.BODY_TOO_LONG);
        }
        LocalDateTime at = now();
        Complaint c = new Complaint();
        c.setCustomerId(customerId);
        c.setProjectType(type);
        c.setCategory(cat);
        c.setTitle(ti);
        c.setReportedVia(via);
        c.setStatus(ComplaintRules.OPEN);
        c.setRegisteredBy(user.getId());
        c.setLastActivityAt(at);
        c.setLastActivityBy(user.getId());
        c.setCreatedAt(at);
        c.setUpdatedAt(at);
        c = complaints.save(c);
        addEntry(c, user.getId(), ComplaintRules.REGISTERED, null, ComplaintRules.OPEN, text, uploads, at);
        return ApiResponse.success(detail(c, user));
    }

    /** A note, or a step with an optional note. Locked, so two steps at once happen one after the other. */
    @Transactional
    public ApiResponse<Detail> act(UserPrincipal user, Long id, String action, String body, List<Upload> uploads) {
        String a = action == null || action.isBlank() ? ComplaintRules.NOTE : action.trim().toUpperCase();
        if (!ComplaintRules.ACTIONS.contains(a)) {
            return ApiResponse.error(ComplaintRules.ACTION_UNKNOWN);
        }
        Complaint c = id == null ? null : complaints.findForUpdate(id).orElse(null);
        if (c == null) {
            return ApiResponse.error(ComplaintRules.NOT_FOUND);
        }
        if (!ComplaintRules.may(a, c.getStatus())) {
            return ApiResponse.error(ComplaintRules.NOT_NOW);
        }
        String text = TicketRules.clean(body);
        text = text == null || text.isEmpty() ? null : text;
        if (!TicketRules.fits(text, ComplaintRules.BODY_MAX)) {
            return ApiResponse.error(ComplaintRules.BODY_TOO_LONG);
        }
        if (ComplaintRules.needsSomething(a) && text == null && uploads.isEmpty()) {
            return ApiResponse.error(ComplaintRules.NOTE.equals(a) ? ComplaintRules.EMPTY_NOTE : ComplaintRules.SAY_WHY);
        }
        LocalDateTime at = now();
        String from = c.getStatus();
        String to = ComplaintRules.NOTE.equals(a) ? null : ComplaintRules.target(a, from);
        if (to != null) {
            c.setStatus(to);
            if (ComplaintRules.RESOLVED.equals(to)) {
                c.setResolvedAt(at);
                c.setResolvedBy(user.getId());
            } else {
                c.setResolvedAt(null);
                c.setResolvedBy(null);
            }
        }
        c.setLastActivityAt(at);
        c.setLastActivityBy(user.getId());
        c.setUpdatedAt(at);
        complaints.save(c);
        addEntry(c, user.getId(), a, to == null ? null : from, to, text, uploads, at);
        return ApiResponse.success(detail(c, user));
    }

    /** Correct what was registered: what is wrong, the category, kitchen or wardrobe, how it came in. */
    @Transactional
    public ApiResponse<Detail> edit(UserPrincipal user, Long id, String rawTitle, String category, String projectType,
                                    String reportedVia) {
        Complaint c = id == null ? null : complaints.findForUpdate(id).orElse(null);
        if (c == null) {
            return ApiResponse.error(ComplaintRules.NOT_FOUND);
        }
        if (rawTitle != null) {
            String[] error = new String[1];
            String ti = title(rawTitle, error);
            if (ti == null) {
                return ApiResponse.error(error[0]);
            }
            c.setTitle(ti);
        }
        String cat = ComplaintRules.word(category);
        if (cat != null) {
            if (!ComplaintRules.CATEGORIES.contains(cat)) {
                return ApiResponse.error(ComplaintRules.CATEGORY_UNKNOWN);
            }
            c.setCategory(cat);
        }
        if (projectType != null) {
            String type = ComplaintRules.word(projectType);
            if (type != null && !ComplaintRules.PROJECT_TYPES.contains(type)) {
                return ApiResponse.error(ComplaintRules.TYPE_UNKNOWN);
            }
            c.setProjectType(type);
        }
        String via = ComplaintRules.word(reportedVia);
        if (via != null) {
            if (!ComplaintRules.CHANNELS.contains(via)) {
                return ApiResponse.error(ComplaintRules.CHANNEL_UNKNOWN);
            }
            c.setReportedVia(via);
        }
        c.setUpdatedAt(now());
        complaints.save(c);
        return ApiResponse.success(detail(c, user));
    }

    /** The administrator removes a complaint registered by mistake, with its timeline and files. */
    @Transactional
    public ApiResponse<Boolean> delete(UserPrincipal user, Long id) {
        if (!ViewerScope.isSuperAdmin(user)) {
            return ApiResponse.error(ComplaintRules.ONLY_ADMIN);
        }
        Complaint c = id == null ? null : complaints.findForUpdate(id).orElse(null);
        if (c == null) {
            return ApiResponse.error(ComplaintRules.NOT_FOUND);
        }
        complaints.delete(c);
        return ApiResponse.success(true);
    }

    private void addEntry(Complaint c, Long authorId, String action, String from, String to, String body,
                          List<Upload> uploads, LocalDateTime at) {
        ComplaintEntry e = new ComplaintEntry();
        e.setComplaintId(c.getId());
        e.setAuthorId(authorId);
        e.setAction(action);
        e.setFromStatus(from);
        e.setToStatus(to);
        e.setBody(body);
        e.setCreatedAt(at);
        e = entries.save(e);
        for (Upload u : uploads) {
            ComplaintAttachment f = new ComplaintAttachment();
            f.setComplaintId(c.getId());
            f.setEntryId(e.getId());
            f.setKind(u.kind());
            f.setContentType(u.contentType());
            f.setSizeBytes(u.data().length);
            f.setSeconds(u.seconds());
            f.setData(u.data());
            f.setCreatedAt(at);
            attachments.save(f);
        }
    }
}
