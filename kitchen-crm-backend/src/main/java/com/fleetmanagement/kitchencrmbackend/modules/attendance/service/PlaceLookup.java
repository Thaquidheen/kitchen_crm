package com.fleetmanagement.kitchencrmbackend.modules.attendance.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Turns a check-in's position into a place in words ("MG Road, Ernakulam, Kochi, Kerala, India")
 * with OpenStreetMap's Nominatim service, which is free for light use like ours (a few dozen
 * lookups a day) on its conditions: one request at a time, at least a second apart, a User-Agent
 * naming the application, and "© OpenStreetMap contributors" wherever the names are shown
 * ({@link #ATTRIBUTION}). Nothing about the person is sent: only the coordinates.
 *
 * <p>Never in the way of a check-in: lookups run in the background ({@link AttendancePlaces}), a
 * position already looked up is answered from memory, and after a failure or a refusal the service
 * is left alone for five minutes rather than hammered. Off when the address is blank
 * (ATTENDANCE_PLACES_URL=''): check-ins then show their badge and map link, no name.
 */
@Service
public class PlaceLookup {

    private static final Logger log = LoggerFactory.getLogger(PlaceLookup.class);

    /** What the screens and the Excel file have to say next to a place name. */
    public static final String ATTRIBUTION = "Place names © OpenStreetMap contributors";
    /** Names the application, as Nominatim asks; never anyone's contact details. */
    static final String USER_AGENT = "kitchen-crm-attendance/1.0";
    /** The column's width (V170). */
    static final int MAX_LENGTH = 255;
    static final int CACHE_SIZE = 500;
    /** Nominatim's limit is one request a second; a little more, to be on the safe side. */
    static final long MIN_GAP_MILLIS = 1100;
    static final long PAUSE_MILLIS = 5 * 60_000;
    /**
     * The whole exchange, headers and body, is given this long. HttpRequest's own timeout covers the
     * wait for the headers only; a body that then never ends would hold the worker thread for good.
     */
    static final long TOTAL_TIMEOUT_MILLIS = 5000;
    /** A position looked up that has no place (open sea, an error answer): not asked again. */
    private static final String NOTHING = "";
    private static final ObjectMapper JSON = new ObjectMapper();

    /** One HTTP GET; the seam the tests replace. */
    interface Fetch {
        Response get(URI uri) throws IOException, InterruptedException;
    }

    record Response(int status, String body) {
    }

    private final String url;
    private final Fetch fetch;
    private final long minGapMillis;
    private final long pauseMillis;
    private final Map<String, String> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > CACHE_SIZE;
        }
    };
    private long lastCallAtNanos;
    private volatile long pausedUntilMillis;

    @Autowired
    public PlaceLookup(@Value("${app.attendance.places-url:}") String url) {
        this(url, httpFetch(), MIN_GAP_MILLIS, PAUSE_MILLIS);
    }

    PlaceLookup(String url, Fetch fetch, long minGapMillis, long pauseMillis) {
        this.url = url == null ? "" : url.trim();
        this.fetch = fetch;
        this.minGapMillis = minGapMillis;
        this.pauseMillis = pauseMillis;
    }

    private static Fetch httpFetch() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(1500))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        return uri -> {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofMillis(3000))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .header("Accept-Language", "en")
                    .GET()
                    .build();
            CompletableFuture<HttpResponse<String>> call = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
            try {
                HttpResponse<String> response = call.get(TOTAL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
                return new Response(response.statusCode(), response.body());
            } catch (TimeoutException e) {
                call.cancel(true);
                throw new IOException("no complete answer within " + TOTAL_TIMEOUT_MILLIS + " ms");
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof IOException io) {
                    throw io;
                }
                throw new IOException(cause);
            }
        };
    }

    /** False when turned off (blank address): nothing is ever looked up. */
    public boolean enabled() {
        return !url.isEmpty();
    }

    /** True while the service is being left alone after a failure. */
    public boolean paused() {
        return System.currentTimeMillis() < pausedUntilMillis;
    }

    /**
     * The place in words for a position, or null when there is none to be had now: turned off,
     * paused after a failure, the service answered with an error, or it knows no place there.
     * Never throws. One lookup at a time and at least a second apart, so call it from a background
     * thread, never while someone waits.
     */
    public synchronized String lookup(BigDecimal latitude, BigDecimal longitude) {
        if (!enabled() || latitude == null || longitude == null) {
            return null;
        }
        String key = key(latitude, longitude);
        String known = cache.get(key);
        if (known != null) {
            return known.isEmpty() ? null : known;
        }
        if (paused()) {
            return null;
        }
        try {
            pace();
            Response response = fetch.get(uri(latitude, longitude));
            if (response.status() == 200) {
                String place = placeFrom(response.body());
                cache.put(key, place == null ? NOTHING : place);
                return place;
            }
            // 429 (too many), 5xx, anything unexpected: leave the service alone for a while.
            log.warn("Place lookup answered {}; not asking again for {} minutes", response.status(), pauseMillis / 60_000);
            pause();
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException | RuntimeException e) {
            log.warn("Place lookup failed ({}); not asking again for {} minutes", e.toString(), pauseMillis / 60_000);
            pause();
            return null;
        }
    }

    private void pause() {
        pausedUntilMillis = System.currentTimeMillis() + pauseMillis;
    }

    /** Waits until a second has passed since the last request. */
    private void pace() throws InterruptedException {
        if (lastCallAtNanos != 0) {
            long sinceMillis = (System.nanoTime() - lastCallAtNanos) / 1_000_000;
            if (sinceMillis < minGapMillis) {
                Thread.sleep(minGapMillis - sinceMillis);
            }
        }
        lastCallAtNanos = System.nanoTime();
    }

    /** Four decimals (about 11 m): the same spot asked twice is answered once. */
    static String key(BigDecimal latitude, BigDecimal longitude) {
        return latitude.setScale(4, RoundingMode.HALF_UP).toPlainString() + ","
                + longitude.setScale(4, RoundingMode.HALF_UP).toPlainString();
    }

    URI uri(BigDecimal latitude, BigDecimal longitude) {
        String query = "format=jsonv2&zoom=17&addressdetails=1"
                + "&lat=" + latitude.setScale(6, RoundingMode.HALF_UP).toPlainString()
                + "&lon=" + longitude.setScale(6, RoundingMode.HALF_UP).toPlainString();
        return URI.create(url + (url.contains("?") ? "&" : "?") + query);
    }

    /**
     * A Nominatim answer as a short place: the road, the neighbourhood or suburb, the town or city,
     * the state and the country, whichever it knows, without repeats ("Dubai, Dubai"). Falls back to
     * its full display name. Null for an error answer or one that names nothing. At most 255
     * characters.
     */
    static String placeFrom(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        JsonNode root;
        try {
            root = JSON.readTree(json);
        } catch (IOException e) {
            return null;
        }
        if (root == null || !root.isObject() || root.has("error")) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        JsonNode address = root.get("address");
        if (address != null && address.isObject()) {
            add(parts, first(address, "road", "pedestrian", "footway", "path", "residential"));
            add(parts, first(address, "neighbourhood", "suburb", "quarter", "hamlet", "city_district"));
            add(parts, first(address, "village", "town", "city", "municipality"));
            add(parts, first(address, "state", "region", "province"));
            add(parts, first(address, "country"));
        }
        String place = parts.isEmpty() ? text(root.get("display_name")) : String.join(", ", parts);
        if (place == null || place.isBlank()) {
            return null;
        }
        place = place.trim();
        return place.length() <= MAX_LENGTH ? place : place.substring(0, MAX_LENGTH - 1).trim() + "…";
    }

    private static String first(JsonNode address, String... keys) {
        for (String k : keys) {
            String v = text(address.get(k));
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static void add(List<String> parts, String part) {
        if (part == null) {
            return;
        }
        for (String p : parts) {
            if (p.equalsIgnoreCase(part)) {
                return;
            }
        }
        parts.add(part);
    }

    private static String text(JsonNode node) {
        return node == null || !node.isTextual() ? null : node.asText();
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "PlaceLookup[%s, cached=%d]", enabled() ? url : "off", cache.size());
    }
}
