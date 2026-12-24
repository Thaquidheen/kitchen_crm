package com.fleetmanagement.kitchencrmbackend.modules.ticket.service;

import com.fleetmanagement.kitchencrmbackend.common.dto.ApiResponse;
import com.fleetmanagement.kitchencrmbackend.modules.auth.entity.User;
import com.fleetmanagement.kitchencrmbackend.modules.auth.repository.UserRepository;
import com.fleetmanagement.kitchencrmbackend.modules.permission.Permission;
import com.fleetmanagement.kitchencrmbackend.modules.permission.service.PermissionService;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Attachment;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Detail;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Entry;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Feed;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.FeedItem;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.ListPage;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Row;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.dto.TicketDtos.Upload;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.Ticket;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.TicketAttachment;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.TicketEntry;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.entity.TicketRead;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.repository.TicketAttachmentRepository;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.repository.TicketEntryRepository;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.repository.TicketReadRepository;
import com.fleetmanagement.kitchencrmbackend.modules.ticket.repository.TicketRepository;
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
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tickets: bugs in the CRM and wishes for new features. Staff raise them and follow their own;
 * the administrator sees and works on all of them. "See all tickets" lets a staff member read
 * everyone's, without acting on them. A ticket nobody may see answers "not found", never "refused",
 * so its existence is not given away.
 */
@Service
public class TicketService {

    @Autowired
    private TicketRepository tickets;
    @Autowired
    private TicketEntryRepository entries;
    @Autowired
    private TicketAttachmentRepository attachments;
    @Autowired
    private TicketReadRepository reads;
    @Autowired
    private UserRepository users;
    @Autowired
    private PermissionService permissions;

    /** How many tickets the bell lists at most. */
    static final int FEED_MAX = 30;

    private static LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }

    private static boolean admin(UserPrincipal user) {
        return ViewerScope.isSuperAdmin(user);
    }

    private boolean seesAll(UserPrincipal user) {
        return admin(user) || permissions.can(user, Permission.TICKETS_VIEW_ALL);
    }

    private boolean visible(Ticket t, UserPrincipal user) {
        return user != null && (Objects.equals(t.getRaisedBy(), user.getId()) || seesAll(user));
    }

    /** Admin and who raised it follow a ticket; a reader with "See all tickets" only looks. */
    private static boolean involved(Ticket t, UserPrincipal user) {
        return admin(user) || Objects.equals(t.getRaisedBy(), user.getId());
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
     * The tickets among these with an entry by someone else after the newest one this person has
     * seen. By entry id, not by time: a note written in the same second as a "seen" is still new.
     */
    private Set<Long> unreadOf(List<Ticket> list, Long userId) {
        return newsOf(list, userId).keySet();
    }

    /** For each ticket with news: the id of its newest entry by someone else. */
    private Map<Long, Long> newsOf(List<Ticket> list, Long userId) {
        if (list.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> seen = reads.findByUserId(userId).stream()
                .collect(Collectors.toMap(TicketRead::getTicketId, TicketRead::getLastEntryId, Math::max));
        Map<Long, Long> out = new HashMap<>();
        for (Object[] r : entries.newestByOthers(list.stream().map(Ticket::getId).toList(), userId)) {
            Long ticketId = ((Number) r[0]).longValue();
            long newest = ((Number) r[1]).longValue();
            Long upTo = seen.get(ticketId);
            if (upTo == null || newest > upTo) {
                out.put(ticketId, newest);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public ApiResponse<ListPage> list(UserPrincipal user) {
        boolean all = seesAll(user);
        List<Ticket> found = all ? tickets.findAllByOrderByLastActivityAtDesc()
                : tickets.findByRaisedByOrderByLastActivityAtDesc(user.getId());
        Set<Long> unread = unreadOf(found.stream().filter(t -> involved(t, user)).toList(), user.getId());
        Set<Long> people = new HashSet<>();
        found.forEach(t -> {
            people.add(t.getRaisedBy());
            people.add(t.getLastActivityBy());
        });
        Map<Long, String> who = names(people);
        Map<Long, Integer> notes = noteCounts(found.stream().map(Ticket::getId).toList());
        List<Row> rows = found.stream().map(t -> new Row(t.getId(), t.getKind(), t.getTitle(), t.getPriority(),
                t.getStatus(), t.getClosedHow(), t.getRaisedBy(), who.get(t.getRaisedBy()), t.getCreatedAt(),
                t.getLastActivityAt(), who.get(t.getLastActivityBy()), notes.getOrDefault(t.getId(), 0),
                unread.contains(t.getId()))).toList();
        return ApiResponse.success(new ListPage(admin(user), all, rows));
    }

    /** How many entries each ticket has after its description. */
    private Map<Long, Integer> noteCounts(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> out = new HashMap<>();
        for (Object[] r : entries.countByTicket(ids)) {
            out.put(((Number) r[0]).longValue(), Math.max(0, ((Number) r[1]).intValue() - 1));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public ApiResponse<Detail> get(UserPrincipal user, Long id) {
        Ticket t = id == null ? null : tickets.findById(id).orElse(null);
        if (t == null || !visible(t, user)) {
            return ApiResponse.error(TicketRules.NOT_FOUND);
        }
        return ApiResponse.success(detail(t, user));
    }

    private Detail detail(Ticket t, UserPrincipal user) {
        List<TicketEntry> timeline = entries.findByTicketIdOrderByIdAsc(t.getId());
        Map<Long, List<Attachment>> files = new HashMap<>();
        for (TicketAttachmentRepository.Meta m : attachments.findMetaByTicketId(t.getId())) {
            files.computeIfAbsent(m.getEntryId(), k -> new ArrayList<>())
                    .add(new Attachment(m.getId(), m.getKind(), m.getContentType(), m.getSizeBytes(), m.getSeconds()));
        }
        Set<Long> people = new HashSet<>();
        people.add(t.getRaisedBy());
        timeline.forEach(e -> people.add(e.getAuthorId()));
        Map<Long, String> who = names(people);
        List<Entry> list = timeline.stream().map(e -> new Entry(e.getId(), e.getAction(), e.getFromStatus(),
                e.getToStatus(), e.getBody(), e.getAuthorId(), who.get(e.getAuthorId()), e.getCreatedAt(),
                files.getOrDefault(e.getId(), List.of()))).toList();
        boolean mine = Objects.equals(t.getRaisedBy(), user.getId());
        boolean admin = admin(user);
        return new Detail(t.getId(), t.getKind(), t.getTitle(), t.getPage(), t.getPriority(), t.getStatus(),
                t.getClosedHow(), t.getClosedAt(), t.getRaisedBy(), who.get(t.getRaisedBy()), t.getCreatedAt(),
                t.getLastActivityAt(), mine, admin, TicketRules.allowed(t.getStatus(), admin, mine), list);
    }

    /**
     * The bell: tickets this person follows with something new from someone else. Each line tells
     * the newest thing someone else did (not their own last step), newest first.
     */
    @Transactional(readOnly = true)
    public ApiResponse<Feed> feed(UserPrincipal user) {
        List<Ticket> mine = admin(user) ? tickets.findAllByOrderByLastActivityAtDesc()
                : tickets.findByRaisedByOrderByLastActivityAtDesc(user.getId());
        Map<Long, Long> news = newsOf(mine, user.getId());
        Map<Long, TicketEntry> newest = new HashMap<>();
        for (TicketEntry e : entries.findAllById(news.values())) {
            newest.put(e.getTicketId(), e);
        }
        List<Ticket> fresh = mine.stream().filter(t -> newest.containsKey(t.getId()))
                .sorted((a, b) -> newest.get(b.getId()).getId().compareTo(newest.get(a.getId()).getId()))
                .toList();
        List<Ticket> shown = fresh.stream().limit(FEED_MAX).toList();
        Map<Long, String> who = names(shown.stream().map(t -> newest.get(t.getId()).getAuthorId()).toList());
        List<FeedItem> items = shown.stream().map(t -> {
            TicketEntry e = newest.get(t.getId());
            return new FeedItem(t.getId(), t.getKind(), t.getTitle(), t.getStatus(), e.getAction(),
                    who.get(e.getAuthorId()), e.getCreatedAt(), Objects.equals(t.getRaisedBy(), user.getId()));
        }).toList();
        return ApiResponse.success(new Feed(fresh.size(), items));
    }

    /**
     * Opened: the timeline up to the entry the screen showed ({@code upTo}) is no longer new to this
     * person. Without it, up to the newest entry. Never past the newest, and never backwards.
     */
    @Transactional
    public ApiResponse<Boolean> seen(UserPrincipal user, Long id, Long upTo) {
        Ticket t = id == null ? null : tickets.findById(id).orElse(null);
        if (t == null || !visible(t, user)) {
            return ApiResponse.error(TicketRules.NOT_FOUND);
        }
        Long newest = entries.newestId(t.getId());
        if (newest == null) {
            return ApiResponse.success(false);
        }
        long entry = upTo == null || upTo <= 0 ? newest : Math.min(upTo, newest);
        reads.markSeen(t.getId(), user.getId(), entry, now());
        return ApiResponse.success(true);
    }

    /** A screenshot or voice message, for whoever may see its ticket; null when not found or not theirs. */
    @Transactional(readOnly = true)
    public TicketAttachment file(UserPrincipal user, Long attachmentId) {
        // Who may see it is decided before the file itself is read from the database.
        Long ticketId = attachmentId == null ? null : attachments.findTicketId(attachmentId).orElse(null);
        Ticket t = ticketId == null ? null : tickets.findById(ticketId).orElse(null);
        if (t == null || !visible(t, user)) {
            return null;
        }
        return attachments.findById(attachmentId).orElse(null);
    }

    // ------------------------------------------------------------------------------------ writing

    /** The files of one form, checked before anything is written; an error message instead when one is wrong. */
    public record Files(List<Upload> uploads, String error) {
        static Files bad(String message) {
            return new Files(List.of(), message);
        }
    }

    public Files read(List<MultipartFile> images, MultipartFile audio, Integer seconds) {
        List<Upload> out = new ArrayList<>();
        List<MultipartFile> pics = images == null ? List.of()
                : images.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (pics.size() > TicketRules.IMAGES_PER_ENTRY) {
            return Files.bad(TicketRules.TOO_MANY_IMAGES);
        }
        try {
            for (MultipartFile f : pics) {
                if (f.getSize() > TicketRules.IMAGE_MAX_BYTES) {
                    return Files.bad(TicketRules.IMAGE_TOO_BIG);
                }
                byte[] data = f.getBytes();
                String type = TicketRules.imageType(data);
                if (type == null) {
                    return Files.bad(TicketRules.NOT_AN_IMAGE);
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

    @Transactional
    public ApiResponse<Detail> raise(UserPrincipal user, String kind, String title, String page, String priority,
                                     String body, List<Upload> uploads) {
        String k = kind == null ? null : kind.trim().toUpperCase();
        if (k == null || !TicketRules.KINDS.contains(k)) {
            return ApiResponse.error(TicketRules.KIND_REQUIRED);
        }
        String ti = TicketRules.clean(title);
        if (ti == null || ti.isEmpty()) {
            return ApiResponse.error(TicketRules.TITLE_REQUIRED);
        }
        ti = ti.replace('\n', ' ');
        if (!TicketRules.fits(ti, TicketRules.TITLE_MAX)) {
            return ApiResponse.error(TicketRules.TITLE_TOO_LONG);
        }
        String pg = TicketRules.clean(page);
        pg = pg == null || pg.isEmpty() ? null : pg.replace('\n', ' ');
        if (!TicketRules.fits(pg, TicketRules.PAGE_MAX)) {
            return ApiResponse.error(TicketRules.PAGE_TOO_LONG);
        }
        String pr = priority == null || priority.isBlank() ? TicketRules.NORMAL : priority.trim().toUpperCase();
        if (!TicketRules.PRIORITIES.contains(pr)) {
            return ApiResponse.error(TicketRules.PRIORITY_UNKNOWN);
        }
        String text = TicketRules.clean(body);
        text = text == null || text.isEmpty() ? null : text;
        if (!TicketRules.fits(text, TicketRules.BODY_MAX)) {
            return ApiResponse.error(TicketRules.BODY_TOO_LONG);
        }
        if (text == null && uploads.isEmpty()) {
            return ApiResponse.error(TicketRules.DESCRIBE);
        }
        LocalDateTime at = now();
        Ticket t = new Ticket();
        t.setKind(k);
        t.setTitle(ti);
        t.setPage(pg);
        t.setPriority(pr);
        t.setStatus(TicketRules.NEW);
        t.setRaisedBy(user.getId());
        t.setLastActivityAt(at);
        t.setLastActivityBy(user.getId());
        t.setCreatedAt(at);
        t.setUpdatedAt(at);
        t = tickets.save(t);
        addEntry(t, user.getId(), TicketRules.RAISED, null, TicketRules.NEW, text, uploads, at);
        return ApiResponse.success(detail(t, user));
    }

    /**
     * A note, or a step in the ticket's life with an optional note. The ticket is locked while it
     * changes, so two steps at once (the administrator closing while the reporter reopens) happen
     * one after the other, and the second is checked against where the first left it.
     */
    @Transactional
    public ApiResponse<Detail> act(UserPrincipal user, Long id, String action, String body, List<Upload> uploads) {
        String a = action == null || action.isBlank() ? TicketRules.NOTE : action.trim().toUpperCase();
        if (!TicketRules.ACTIONS.contains(a)) {
            return ApiResponse.error(TicketRules.ACTION_UNKNOWN);
        }
        Ticket t = id == null ? null : tickets.findForUpdate(id).orElse(null);
        if (t == null || !visible(t, user)) {
            return ApiResponse.error(TicketRules.NOT_FOUND);
        }
        boolean admin = admin(user);
        boolean mine = Objects.equals(t.getRaisedBy(), user.getId());
        if (!TicketRules.may(a, t.getStatus(), admin, mine)) {
            boolean somewhere = TicketRules.STATUSES.stream().anyMatch(s -> TicketRules.may(a, s, admin, mine));
            return ApiResponse.error(somewhere ? TicketRules.NOT_NOW : TicketRules.NOT_ALLOWED);
        }
        String text = TicketRules.clean(body);
        text = text == null || text.isEmpty() ? null : text;
        if (!TicketRules.fits(text, TicketRules.BODY_MAX)) {
            return ApiResponse.error(TicketRules.BODY_TOO_LONG);
        }
        if (TicketRules.needsSomething(a) && text == null && uploads.isEmpty()) {
            return ApiResponse.error(TicketRules.NOTE.equals(a) ? TicketRules.EMPTY_NOTE : TicketRules.SAY_WHY);
        }
        LocalDateTime at = now();
        String from = t.getStatus();
        String to = TicketRules.NOTE.equals(a) ? null : TicketRules.target(a, from);
        if (to != null) {
            t.setStatus(to);
            if (TicketRules.CLOSED.equals(to)) {
                t.setClosedHow(TicketRules.VERIFY.equals(a) ? TicketRules.CLOSED_VERIFIED : TicketRules.CLOSED_BY_ADMIN);
                t.setClosedAt(at);
            } else {
                t.setClosedHow(null);
                t.setClosedAt(null);
            }
        }
        t.setLastActivityAt(at);
        t.setLastActivityBy(user.getId());
        t.setUpdatedAt(at);
        tickets.save(t);
        // Their own entry is never news to them; what others wrote before it stays new until the
        // screen, showing it, marks it seen.
        addEntry(t, user.getId(), a, to == null ? null : from, to, text, uploads, at);
        return ApiResponse.success(detail(t, user));
    }

    /** The administrator corrects what kind of ticket it is, or how urgent. Not shown as news. */
    @Transactional
    public ApiResponse<Detail> classify(UserPrincipal user, Long id, String kind, String priority) {
        if (!admin(user)) {
            return ApiResponse.error(TicketRules.ONLY_ADMIN);
        }
        Ticket t = id == null ? null : tickets.findForUpdate(id).orElse(null);
        if (t == null) {
            return ApiResponse.error(TicketRules.NOT_FOUND);
        }
        if (kind != null && !kind.isBlank()) {
            String k = kind.trim().toUpperCase();
            if (!TicketRules.KINDS.contains(k)) {
                return ApiResponse.error(TicketRules.KIND_REQUIRED);
            }
            t.setKind(k);
        }
        if (priority != null && !priority.isBlank()) {
            String p = priority.trim().toUpperCase();
            if (!TicketRules.PRIORITIES.contains(p)) {
                return ApiResponse.error(TicketRules.PRIORITY_UNKNOWN);
            }
            t.setPriority(p);
        }
        t.setUpdatedAt(now());
        tickets.save(t);
        return ApiResponse.success(detail(t, user));
    }

    private void addEntry(Ticket t, Long authorId, String action, String from, String to, String body,
                          List<Upload> uploads, LocalDateTime at) {
        TicketEntry e = new TicketEntry();
        e.setTicketId(t.getId());
        e.setAuthorId(authorId);
        e.setAction(action);
        e.setFromStatus(from);
        e.setToStatus(to);
        e.setBody(body);
        e.setCreatedAt(at);
        e = entries.save(e);
        for (Upload u : uploads) {
            TicketAttachment f = new TicketAttachment();
            f.setTicketId(t.getId());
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
