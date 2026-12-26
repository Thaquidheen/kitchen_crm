package com.fleetmanagement.kitchencrmbackend.modules.complaint.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What a service complaint is and where it can go. The customer phones; staff register it:
 *
 * <pre>
 *   OPEN ──start──▶ IN_PROGRESS ──resolve──▶ RESOLVED
 *    └──────────────resolve───────────────────▲  │
 *    ▲                                            │
 *    └────────────────reopen──────────────────────┘
 * </pre>
 *
 * Anyone with "Register and update complaints" moves it. Plain functions, tested without a database.
 * The file checks are the tickets' ({@code TicketRules}), kept the same on purpose.
 */
public final class ComplaintRules {

    private ComplaintRules() {
    }

    public static final String OPEN = "OPEN";
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String RESOLVED = "RESOLVED";
    public static final Set<String> STATUSES = Set.of(OPEN, IN_PROGRESS, RESOLVED);

    public static final String REGISTERED = "REGISTERED";
    public static final String NOTE = "NOTE";
    public static final String START = "START";
    public static final String RESOLVE = "RESOLVE";
    public static final String REOPEN = "REOPEN";
    /** In the order the screen offers them. */
    public static final List<String> ACTIONS = List.of(START, RESOLVE, REOPEN, NOTE);

    /** What the problem is about, in the order the screen offers them. */
    public static final List<String> CATEGORIES = List.of("HARDWARE", "SHUTTER", "COUNTERTOP", "APPLIANCE", "WATER",
            "ELECTRICAL", "FINISH", "OTHER");
    public static final List<String> CHANNELS = List.of("PHONE", "WHATSAPP", "VISIT", "OTHER");
    public static final Set<String> PROJECT_TYPES = Set.of("KITCHEN", "WARDROBE");

    public static final int TITLE_MAX = 160;
    public static final int BODY_MAX = 5000;

    // ---- messages (the screen shows them as they are)
    public static final String NOT_FOUND = "Complaint not found";
    public static final String CUSTOMER_REQUIRED = "Choose the customer who called";
    public static final String CUSTOMER_NOT_FOUND = "That customer is not there any more";
    public static final String TITLE_REQUIRED = "Say in a line what is wrong";
    public static final String TITLE_TOO_LONG = "Keep that line within " + TITLE_MAX + " characters";
    public static final String BODY_TOO_LONG = "Keep the text within " + BODY_MAX + " characters";
    public static final String CATEGORY_UNKNOWN = "Choose what the problem is about";
    public static final String CHANNEL_UNKNOWN = "Choose how the customer told us";
    public static final String TYPE_UNKNOWN = "Choose kitchen or wardrobe";
    public static final String EMPTY_NOTE = "Write something, add a photo or record a voice message";
    public static final String SAY_WHY = "Say what is wrong again: write it, add a photo or record a voice message";
    public static final String ACTION_UNKNOWN = "Unknown action";
    public static final String NOT_NOW = "The complaint has moved on: open it again to see where it is now";
    public static final String ONLY_ADMIN = "Only the administrator can delete a complaint";

    /** Where an action takes a complaint, or null when it does not change the status or is not possible from here. */
    public static String target(String action, String status) {
        if (action == null || status == null) {
            return null;
        }
        return switch (action) {
            case START -> OPEN.equals(status) ? IN_PROGRESS : null;
            case RESOLVE -> OPEN.equals(status) || IN_PROGRESS.equals(status) ? RESOLVED : null;
            case REOPEN -> RESOLVED.equals(status) ? OPEN : null;
            default -> null;
        };
    }

    /** May someone who can update complaints take this action now? A note can always be added. */
    public static boolean may(String action, String status) {
        if (action == null || status == null || !STATUSES.contains(status)) {
            return false;
        }
        return NOTE.equals(action) || target(action, status) != null;
    }

    /** The actions to offer someone who can update complaints, in the screen's order. */
    public static List<String> allowed(String status) {
        List<String> out = new ArrayList<>();
        for (String a : ACTIONS) {
            if (may(a, status)) {
                out.add(a);
            }
        }
        return out;
    }

    /** A note, or reopening, needs something said: text, a photo or a voice message. */
    public static boolean needsSomething(String action) {
        return NOTE.equals(action) || REOPEN.equals(action);
    }

    /** A word from the screen made the stored form; null when empty. */
    public static String word(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase(java.util.Locale.ROOT);
    }
}
