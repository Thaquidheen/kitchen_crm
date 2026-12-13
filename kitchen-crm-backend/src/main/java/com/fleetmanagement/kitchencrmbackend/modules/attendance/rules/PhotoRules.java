package com.fleetmanagement.kitchencrmbackend.modules.attendance.rules;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/**
 * The photo sent with a check-in or check-out. Like the location it never holds a check-in up:
 * without a usable photo the check-in counts and the reason is kept instead, so the register can
 * show who checked in without one.
 */
public final class PhotoRules {

    /** The camera is blocked for the site or the browser. */
    public static final String DENIED = "DENIED";
    /** No camera, or another app is using it. */
    public static final String UNAVAILABLE = "UNAVAILABLE";
    /** The browser's camera question was not answered. */
    public static final String TIMEOUT = "TIMEOUT";
    /** The browser cannot use a camera at all. */
    public static final String UNSUPPORTED = "UNSUPPORTED";
    /** Neither a photo nor a reason came: a screen from before photos were asked for. */
    public static final String NOT_SENT = "NOT_SENT";
    /** Something came that is not a JPEG of a sensible size. */
    public static final String INVALID = "INVALID";

    /** The reasons a screen may send; anything else it sends is taken as UNAVAILABLE. */
    private static final Set<String> SENT_REASONS = Set.of(DENIED, UNAVAILABLE, TIMEOUT, UNSUPPORTED);

    /** The screens send about 50 KB (640 pixels on the long side). */
    public static final int MAX_BYTES = 500 * 1024;
    public static final int MIN_SIDE = 100;
    public static final int MAX_SIDE = 2000;

    private PhotoRules() {
    }

    /** What is stored for one check-in or check-out: a photo, or the reason there is none. */
    public record Shot(byte[] image, String issue) {
        public boolean taken() {
            return image != null;
        }
    }

    /** Reads what the screen sent: base64, with or without the "data:image/jpeg;base64," in front. Never refuses. */
    public static Shot read(String photo, String issue) {
        if (photo == null || photo.isBlank()) {
            return new Shot(null, reason(issue));
        }
        byte[] image = decode(photo.trim());
        return image != null && isPhoto(image) ? new Shot(image, null) : new Shot(null, INVALID);
    }

    private static String reason(String issue) {
        if (issue == null || issue.isBlank()) {
            return NOT_SENT;
        }
        String r = issue.trim().toUpperCase(Locale.ROOT);
        return SENT_REASONS.contains(r) ? r : UNAVAILABLE;
    }

    private static byte[] decode(String photo) {
        int from = 0;
        if (photo.startsWith("data:")) {
            from = photo.indexOf(',') + 1;
            if (from == 0) {
                return null;
            }
        }
        // Base64 is four characters for three bytes: refused by its length, before decoding it.
        if (photo.length() - from > (MAX_BYTES + 2) / 3 * 4) {
            return null;
        }
        try {
            byte[] image = Base64.getDecoder().decode(photo.substring(from));
            return image.length > MAX_BYTES ? null : image;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** A JPEG by its first bytes and its header, of a sensible width and height. */
    static boolean isPhoto(byte[] b) {
        if (b.length < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8 || (b[2] & 0xFF) != 0xFF) {
            return false;
        }
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("jpeg");
        if (!readers.hasNext()) {
            return false;
        }
        ImageReader reader = readers.next();
        // In memory: ImageIO's own stream goes through a temporary file, and a full disk would make every photo bad.
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(b))) {
            reader.setInput(in, true, true);
            return sensible(reader.getWidth(0)) && sensible(reader.getHeight(0));
        } catch (IOException | RuntimeException e) {
            return false;
        } finally {
            reader.dispose();
        }
    }

    private static boolean sensible(int side) {
        return side >= MIN_SIDE && side <= MAX_SIDE;
    }
}
