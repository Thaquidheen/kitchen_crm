package com.fleetmanagement.kitchencrmbackend.modules.ticket.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What a ticket is and who may move it where. A ticket is a bug in the CRM or a wish for a new
 * feature. Staff raise them; only the administrator works on them:
 *
 * <pre>
 *   NEW ──start──▶ IN_PROGRESS ──send to verify──▶ TO_VERIFY ──verify (who raised it)──▶ CLOSED
 *    │                 ▲                              │                                  │
 *    │                 └──────── start ── REOPENED ◀──┴── not fixed (who raised it) ─────┘ reopen
 *    └─ the administrator may send to verify or close from any open state
 * </pre>
 *
 * Plain functions, so the whole table is tested without a database.
 */
public final class TicketRules {

    private TicketRules() {
    }

    public static final String BUG = "BUG";
    public static final String FEATURE = "FEATURE";
    public static final Set<String> KINDS = Set.of(BUG, FEATURE);

    public static final String LOW = "LOW";
    public static final String NORMAL = "NORMAL";
    public static final String HIGH = "HIGH";
    public static final Set<String> PRIORITIES = Set.of(LOW, NORMAL, HIGH);

    public static final String NEW = "NEW";
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String TO_VERIFY = "TO_VERIFY";
    public static final String REOPENED = "REOPENED";
    public static final String CLOSED = "CLOSED";
    public static final Set<String> STATUSES = Set.of(NEW, IN_PROGRESS, TO_VERIFY, REOPENED, CLOSED);

    /** Timeline actions. RAISED is the first entry (the description); the rest are chosen by a person. */
    public static final String RAISED = "RAISED";
    public static final String NOTE = "NOTE";
    public static final String START = "START";
    public static final String SEND_TO_VERIFY = "SEND_TO_VERIFY";
    public static final String VERIFY = "VERIFY";
    public static final String REOPEN = "REOPEN";
    public static final String CLOSE = "CLOSE";
    /** In the order the screen offers them. */
    public static final List<String> ACTIONS = List.of(START, SEND_TO_VERIFY, VERIFY, REOPEN, CLOSE, NOTE);

    /** How a ticket was closed. */
    public static final String CLOSED_VERIFIED = "VERIFIED";
    public static final String CLOSED_BY_ADMIN = "CLOSED";

    public static final int TITLE_MAX = 160;
    public static final int PAGE_MAX = 120;
    public static final int BODY_MAX = 5000;

    public static final int IMAGE_MAX_BYTES = 2 * 1024 * 1024;
    public static final int AUDIO_MAX_BYTES = 5 * 1024 * 1024;
    public static final int IMAGES_PER_ENTRY = 6;
    public static final int AUDIO_PER_ENTRY = 1;
    public static final int AUDIO_MAX_SECONDS = 600;

    public static final String IMAGE = "IMAGE";
    public static final String AUDIO = "AUDIO";

    // ---- messages (the screen shows them as they are)
    public static final String NOT_FOUND = "Ticket not found";
    public static final String KIND_REQUIRED = "Choose whether it is a bug or a new feature";
    public static final String TITLE_REQUIRED = "Give the ticket a short title";
    public static final String TITLE_TOO_LONG = "Keep the title within " + TITLE_MAX + " characters";
    public static final String PAGE_TOO_LONG = "Keep \"where\" within " + PAGE_MAX + " characters";
    public static final String BODY_TOO_LONG = "Keep the text within " + BODY_MAX + " characters";
    public static final String PRIORITY_UNKNOWN = "Choose low, normal or high";
    public static final String DESCRIBE = "Describe the problem or the idea: write it, add a screenshot or record a voice message";
    public static final String EMPTY_NOTE = "Write something, add a screenshot or record a voice message";
    public static final String SAY_WHY = "Say what is still wrong: write it, add a screenshot or record a voice message";
    public static final String ACTION_UNKNOWN = "Unknown action";
    public static final String NOT_ALLOWED = "You cannot do that on this ticket";
    public static final String NOT_NOW = "The ticket has moved on: open it again to see where it is now";
    public static final String ONLY_ADMIN = "Only the administrator can change this";
    public static final String TOO_MANY_IMAGES = "Add at most " + IMAGES_PER_ENTRY + " screenshots at a time";
    public static final String TOO_MANY_AUDIO = "Add one voice message at a time";
    public static final String NOT_AN_IMAGE = "A screenshot must be a JPEG, PNG or WebP picture";
    public static final String NOT_AUDIO = "That voice message could not be read: record it again";
    public static final String IMAGE_TOO_BIG = "A screenshot can be at most 2 MB";
    public static final String AUDIO_TOO_BIG = "A voice message can be at most 5 MB (about 5 minutes)";

    public static boolean isOpen(String status) {
        return !CLOSED.equals(status);
    }

    /** Where an action takes a ticket, or null when it does not change the status (a note) or is not possible from here. */
    public static String target(String action, String status) {
        if (action == null || status == null) {
            return null;
        }
        return switch (action) {
            case START -> NEW.equals(status) || REOPENED.equals(status) ? IN_PROGRESS : null;
            case SEND_TO_VERIFY -> NEW.equals(status) || IN_PROGRESS.equals(status) || REOPENED.equals(status)
                    ? TO_VERIFY : null;
            case VERIFY -> TO_VERIFY.equals(status) ? CLOSED : null;
            case REOPEN -> TO_VERIFY.equals(status) || CLOSED.equals(status) ? REOPENED : null;
            case CLOSE -> isOpen(status) ? CLOSED : null;
            default -> null;
        };
    }

    /**
     * May this person take this action on a ticket in this state? {@code admin} is the administrator
     * (who works on tickets); {@code raiser} is whoever raised this one. Anyone else only reads.
     */
    public static boolean may(String action, String status, boolean admin, boolean raiser) {
        if (action == null || status == null || !STATUSES.contains(status)) {
            return false;
        }
        return switch (action) {
            case NOTE -> admin || raiser;
            case START, SEND_TO_VERIFY, CLOSE -> admin && target(action, status) != null;
            // Confirming the fix is for who asked for it; the administrator closes instead.
            case VERIFY -> raiser && target(action, status) != null;
            case REOPEN -> (admin || raiser) && target(action, status) != null;
            default -> false;
        };
    }

    /** The actions to offer this person, in the screen's order. */
    public static List<String> allowed(String status, boolean admin, boolean raiser) {
        List<String> out = new ArrayList<>();
        for (String a : ACTIONS) {
            if (may(a, status, admin, raiser)) {
                out.add(a);
            }
        }
        return out;
    }

    /** Saying "not fixed" needs a reason: text, a screenshot or a voice message. */
    public static boolean needsSomething(String action) {
        return NOTE.equals(action) || REOPEN.equals(action);
    }

    /** Line breaks made plain and the ends trimmed; null stays null. */
    public static String clean(String text) {
        if (text == null) {
            return null;
        }
        String t = text.replace("\r\n", "\n").replace('\r', '\n').strip();
        return t;
    }

    /** Within a limit, counted as a person sees characters (an emoji or a Malayalam letter is one). */
    public static boolean fits(String text, int max) {
        return text == null || text.codePointCount(0, text.length()) <= max;
    }

    /** The real type of a picture from its first bytes, or null when it is not one we keep. */
    public static String imageType(byte[] b) {
        if (b == null || b.length < 12) {
            return null;
        }
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    /**
     * The real type of a voice message from its first bytes, or null. Phones record WebM/Opus
     * (Android, desktop Chrome), MP4/AAC (iPhone) or Ogg (Firefox); MP3 is taken as well.
     */
    public static String audioType(byte[] b) {
        if (b == null || b.length < 12) {
            return null;
        }
        if ((b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45 && (b[2] & 0xFF) == 0xDF && (b[3] & 0xFF) == 0xA3) {
            return "audio/webm";
        }
        if (b[0] == 'O' && b[1] == 'g' && b[2] == 'g' && b[3] == 'S') {
            return "audio/ogg";
        }
        if (b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            return "audio/mp4";
        }
        if ((b[0] == 'I' && b[1] == 'D' && b[2] == '3') || ((b[0] & 0xFF) == 0xFF && (b[1] & 0xE0) == 0xE0)) {
            return "audio/mpeg";
        }
        return null;
    }

    /** A voice message's length as the phone measured it, kept within sense; null when unknown. */
    public static Integer seconds(Integer s) {
        if (s == null || s < 0) {
            return null;
        }
        return Math.min(s, AUDIO_MAX_SECONDS);
    }
}
