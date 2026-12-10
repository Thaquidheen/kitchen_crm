package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Set;

/**
 * Where someone was when they checked in or out, and whether that was the office. The location comes
 * from the phone (the browser's GPS) and is never required: without one the check-in still counts and
 * the reason the phone gave none is kept instead. Nothing here decides whether a day counts; it only
 * flags where it was done from.
 *
 * <p>A location is a claim made by the phone, not proof: the register shows it so the administrator
 * can see who checked in from elsewhere, nothing more.
 */
public final class LocationRules {

    /** The phone refused: location is blocked for the site, or for the browser. */
    public static final String DENIED = "DENIED";
    /** No fix: GPS (Location) off, indoors without signal, or the phone could not tell. */
    public static final String UNAVAILABLE = "UNAVAILABLE";
    /** The phone took too long. */
    public static final String TIMEOUT = "TIMEOUT";
    /** The browser has no location at all. */
    public static final String UNSUPPORTED = "UNSUPPORTED";
    /** Neither a location nor a reason came: a screen from before locations were asked for. */
    public static final String NOT_SENT = "NOT_SENT";
    /** Numbers that are not a place on earth. */
    public static final String INVALID = "INVALID";
    /**
     * Done by someone who works remotely (attendance_staff_hours.remote at that moment): they are not
     * asked for a location. Set by the server only, never accepted from a screen, and kept on the
     * check-in so turning remote off later does not turn their past days into "no location".
     */
    public static final String REMOTE = "REMOTE";

    /** The reasons a screen may send; anything else it sends is taken as UNAVAILABLE. */
    private static final Set<String> SENT_REASONS = Set.of(DENIED, UNAVAILABLE, TIMEOUT, UNSUPPORTED);

    public static final int DEFAULT_RADIUS_M = 200;
    public static final int MIN_RADIUS_M = 50;
    public static final int MAX_RADIUS_M = 5000;
    /** A worse accuracy than this is kept as this: the place is then anyone's guess anyway. */
    public static final int MAX_ACCURACY_M = 1_000_000;

    /** Mean radius of the earth, metres. */
    private static final double EARTH_M = 6_371_008.8;

    private LocationRules() {
    }

    /** Where a check-in or check-out was done from, as the screens show it. */
    public enum Place {
        /** Within the office radius. */
        OFFICE,
        /** Further than the radius from the office. */
        OUTSIDE,
        /** A location, but no office location is set to compare it with. */
        NO_OFFICE,
        /** Done without a location; the issue says why. */
        NONE,
        /** Done by someone who works remotely: never judged against the office, nor asked for a location. */
        REMOTE
    }

    /** The office, as the administrator set it on the Settings tab. */
    public record Office(double latitude, double longitude, int radiusMeters) {
    }

    /**
     * What is stored for one check-in or check-out: a location (six decimals, about 10 cm) with its
     * accuracy, or no location and the reason.
     */
    public record Fix(BigDecimal latitude, BigDecimal longitude, Integer accuracyMeters, String issue) {
        public boolean located() {
            return latitude != null && longitude != null;
        }
    }

    /** What is kept for a check-in or check-out by someone who works remotely: no location, REMOTE. */
    public static Fix remote() {
        return new Fix(null, null, null, REMOTE);
    }

    /**
     * Reads what the screen sent. A location needs both numbers, finite and on the globe; then any
     * reason sent with it is ignored. Without one, the reason sent is kept when it is one of the
     * known ones (UNAVAILABLE otherwise), NOT_SENT when none came, INVALID when numbers came that are
     * not a place. Never refuses anything: a check-in is not held up by its location.
     */
    public static Fix read(Double latitude, Double longitude, Double accuracy, String issue) {
        if (latitude == null && longitude == null) {
            return new Fix(null, null, null, reason(issue));
        }
        if (!valid(latitude, longitude)) {
            return new Fix(null, null, null, INVALID);
        }
        return new Fix(scale(latitude), scale(longitude), accuracy(accuracy), null);
    }

    /** True for a latitude and longitude that are both given, finite and within ±90 / ±180. */
    public static boolean valid(Double latitude, Double longitude) {
        return latitude != null && longitude != null
                && Double.isFinite(latitude) && Double.isFinite(longitude)
                && latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180;
    }

    private static String reason(String issue) {
        if (issue == null || issue.isBlank()) {
            return NOT_SENT;
        }
        String r = issue.trim().toUpperCase(Locale.ROOT);
        return SENT_REASONS.contains(r) ? r : UNAVAILABLE;
    }

    private static BigDecimal scale(double degrees) {
        return BigDecimal.valueOf(degrees).setScale(6, RoundingMode.HALF_UP);
    }

    /** Whole metres, at most MAX_ACCURACY_M; null when not given or not a distance. */
    static Integer accuracy(Double metres) {
        if (metres == null || !Double.isFinite(metres) || metres < 0) {
            return null;
        }
        return (int) Math.min(Math.round(metres), MAX_ACCURACY_M);
    }

    /** Great-circle distance in metres (haversine). */
    public static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = Math.toRadians(lat2 - lat1);
        double dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_M * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /**
     * The place of one check-in or check-out; null when there is nothing to say (no location and no
     * reason: a day from before locations were kept, or one set by hand).
     *
     * <p>The phone's own uncertainty counts in the person's favour, up to one more radius: someone
     * just inside the office with a vague fix is not flagged, someone far away is, however vague.
     */
    public static Place place(BigDecimal latitude, BigDecimal longitude, Integer accuracyMeters, String issue,
                              Office office) {
        if (REMOTE.equals(issue)) {
            return Place.REMOTE;
        }
        if (latitude == null || longitude == null) {
            return issue == null ? null : Place.NONE;
        }
        if (office == null) {
            return Place.NO_OFFICE;
        }
        double d = distanceMeters(latitude.doubleValue(), longitude.doubleValue(), office.latitude(), office.longitude());
        int slack = accuracyMeters == null ? 0 : Math.min(Math.max(accuracyMeters, 0), office.radiusMeters());
        return d - slack <= office.radiusMeters() ? Place.OFFICE : Place.OUTSIDE;
    }

    /** Whole metres from the office, or null without a location or an office. */
    public static Integer distanceFromOffice(BigDecimal latitude, BigDecimal longitude, Office office) {
        if (latitude == null || longitude == null || office == null) {
            return null;
        }
        return (int) Math.round(distanceMeters(latitude.doubleValue(), longitude.doubleValue(),
                office.latitude(), office.longitude()));
    }
}
