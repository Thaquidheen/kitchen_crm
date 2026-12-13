package com.fleetmanagement.kitchencrmbackend.modules.attendance;

import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PhotoRules;
import com.fleetmanagement.kitchencrmbackend.modules.attendance.rules.PhotoRules.Shot;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What is kept of the photo a screen sends with a check-in. */
class PhotoRulesTest {

    private static byte[] image(String format, int width, int height) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String base64(byte[] b) {
        return Base64.getEncoder().encodeToString(b);
    }

    @Test
    void aJpegIsKeptAsItCame() {
        byte[] jpeg = image("jpg", 480, 640);
        Shot plain = PhotoRules.read(base64(jpeg), null);
        assertTrue(plain.taken());
        assertArrayEquals(jpeg, plain.image());
        assertNull(plain.issue());
        // as a canvas gives it; a reason sent along with a photo means nothing
        Shot dataUrl = PhotoRules.read("data:image/jpeg;base64," + base64(jpeg), "DENIED");
        assertArrayEquals(jpeg, dataUrl.image());
        assertNull(dataUrl.issue());
    }

    @Test
    void withoutAPhotoTheReasonIsKept() {
        assertEquals("DENIED", PhotoRules.read(null, "denied").issue());
        assertEquals("TIMEOUT", PhotoRules.read("  ", " TIMEOUT ").issue());
        assertEquals("UNAVAILABLE", PhotoRules.read(null, "<b>whatever</b>").issue());
        // the server's own words are not taken from a screen
        assertEquals("UNAVAILABLE", PhotoRules.read(null, "INVALID").issue());
        assertEquals("NOT_SENT", PhotoRules.read(null, null).issue());
        assertNull(PhotoRules.read(null, null).image());
    }

    @Test
    void anythingThatIsNotASensibleJpegIsInvalid() {
        byte[] jpeg = image("jpg", 480, 640);
        for (String bad : new String[]{
                "not base64 !!", "data:image/jpeg;base64", "data:image/jpeg;base64,",
                base64("<html><script>alert(1)</script></html>".getBytes()),
                base64(image("png", 480, 640)),
                base64(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0}),
                base64(Arrays.copyOf(jpeg, 20)),
                base64(image("jpg", 20, 20)),
                base64(image("jpg", 2400, 300))}) {
            Shot shot = PhotoRules.read(bad, null);
            assertNull(shot.image(), bad.substring(0, Math.min(40, bad.length())));
            assertEquals("INVALID", shot.issue());
        }
    }

    @Test
    void aPhotoOverTheLimitIsInvalid() {
        byte[] jpeg = image("jpg", 480, 640);
        // trailing bytes after the picture do not stop it being read, so only the size decides
        assertTrue(PhotoRules.read(base64(Arrays.copyOf(jpeg, PhotoRules.MAX_BYTES)), null).taken());
        assertEquals("INVALID", PhotoRules.read(base64(Arrays.copyOf(jpeg, PhotoRules.MAX_BYTES + 1)), null).issue());
        assertEquals("INVALID", PhotoRules.read("A".repeat(4_000_000), null).issue());
    }
}
