package bfvdesktop2.ui;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Text typed in the raw send box, with the old app's rules: sent exactly as
 * typed, except that {@code <CR>} and {@code <LF>} become those characters, a
 * trailing {@code <} becomes a line feed, and # starts bytes in hex.
 */
final class RawText {

    private RawText() {
    }

    /** @throws IllegalArgumentException if the hex is not valid */
    static byte[] toBytes(String typed) {
        String text = typed.trim();
        if (text.startsWith("#")) {
            return HexFormat.of().parseHex(text.substring(1).replace(" ", ""));
        }
        if (text.endsWith("<") && text.length() > 1) {
            text = text.substring(0, text.length() - 1) + "\n";
        }
        return text.replace("<CR>", "\r").replace("<LF>", "\n").getBytes(StandardCharsets.ISO_8859_1);
    }
}
