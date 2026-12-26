package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * What a daily work summary may be: plain text up to MAX_CHARS, and a staff member writes only
 * their own, for today or yesterday (a note forgotten at night can still be written the next
 * morning). Older days are only read. No clock in here: "today" is passed in by the caller.
 */
public final class WorkSummaryRules {

    public static final int MAX_CHARS = 2000;

    public static final String DATE_FORMAT = "Give the day as yyyy-MM-dd";
    public static final String TOO_LONG = "Keep the summary within " + MAX_CHARS + " characters";
    public static final String DAY_CLOSED = "You can write the summary for today or yesterday only";
    public static final String FUTURE = "That day has not come yet";

    private WorkSummaryRules() {
    }

    /** The day in the text, or null when it is not a yyyy-MM-dd date. */
    public static LocalDate parseDay(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /** Whether a person may write their own summary for this day. */
    public static boolean canWrite(LocalDate day, LocalDate today) {
        return day != null && today != null && !day.isAfter(today) && !day.isBefore(today.minusDays(1));
    }

    /**
     * The text as kept: line breaks made plain, spaces at both ends taken off. Empty (or only
     * spaces) means "no summary": the caller removes the day's note.
     */
    public static String clean(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\r\n", "\n").replace('\r', '\n').strip();
    }

    /** Whether the cleaned text is within the limit, counted in characters as a person sees them. */
    public static boolean fits(String cleaned) {
        return cleaned.codePointCount(0, cleaned.length()) <= MAX_CHARS;
    }

    // ---- the voice message (V176)
    public static final int VOICE_MAX_BYTES = 5 * 1024 * 1024;
    public static final int VOICE_MAX_SECONDS = 300;
    public static final String VOICE_REQUIRED = "Record the voice message first";
    public static final String VOICE_TOO_BIG = "A voice message can be at most 5 MB (about 5 minutes)";
    public static final String NOT_VOICE = "That voice message could not be read: record it again";
    public static final String VOICE_NOT_FOUND = "Voice message not found";

    /** A voice message's length as the phone measured it, kept within sense; null when unknown. */
    public static Integer voiceSeconds(Integer s) {
        if (s == null || s < 0) {
            return null;
        }
        return Math.min(s, 3600);
    }
}
