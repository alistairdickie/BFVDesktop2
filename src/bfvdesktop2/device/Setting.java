package bfvdesktop2.device;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * One vario setting. The vario stores whole numbers from 0 to 65535 ("raw"
 * values, sent as text); this converts them to and from what the user sees.
 *
 * @param scale      DECIMAL only: raw value = shown value x scale
 * @param decimals   DECIMAL only: decimal places shown
 * @param min        lowest raw value
 * @param max        highest raw value, or the longest text
 * @param defaultRaw v22 default; see {@link Settings#defaultRaw}
 * @param choices    CHOICE only: each a raw value, a space and a label
 */
public record Setting(String code, String name, Group group, Kind kind, int scale, int decimals,
                      int min, int max, int defaultRaw, String unit, String description,
                      List<String> choices) {

    public enum Group { GENERAL, AUDIO, VARIO, OUTPUT, GPS }

    public enum Kind { WHOLE, DECIMAL, ON_OFF, CHOICE, BAUD, QNH, TEXT }

    /** QNH is stored less this many pascals. */
    private static final int QNH_OFFSET = 80000;
    /** Baud = this / (raw + 1). From the 24 MHz clock used by v22 to v26. */
    private static final int BAUD_CLOCK = 6_000_000;
    private static final int[] STANDARD_BAUDS =
            {1200, 2400, 4800, 9600, 19200, 38400, 57600, 115200, 230400, 460800, 921600};

    public Setting(String code, String name, Group group, Kind kind, int scale, int decimals,
                   int min, int max, int defaultRaw, String unit, String description) {
        this(code, name, group, kind, scale, decimals, min, max, defaultRaw, unit, description, List.of());
    }

    /** The value as shown to the user, without the unit. */
    public String show(int raw) {
        return switch (kind) {
            case DECIMAL -> String.format(Locale.ROOT, "%." + decimals + "f", raw / (double) scale);
            case ON_OFF -> raw == 0 ? "off" : "on";
            case QNH -> Integer.toString(raw + QNH_OFFSET);
            case BAUD -> Integer.toString(baud(raw));
            case CHOICE -> choices.stream().filter(c -> c.startsWith(raw + " ")).findFirst()
                    .orElse(Integer.toString(raw));
            case WHOLE, TEXT -> Integer.toString(raw);
        };
    }

    /** The raw text from the vario as shown to the user, with the unit. */
    public String showRaw(String raw) {
        if (kind == Kind.TEXT) {
            return raw;
        }
        try {
            String text = show(Integer.parseInt(raw));
            return unit.isEmpty() ? text : text + " " + unit;
        } catch (NumberFormatException e) {
            return "?";
        }
    }

    /**
     * Turn what the user typed into the raw text to send.
     *
     * @throws IllegalArgumentException with a message for the user
     */
    public String parse(String typed) {
        String text = typed.trim();
        if (kind == Kind.TEXT) {
            return checkRaw(text);
        }
        if (!unit.isEmpty() && text.endsWith(unit)) {
            text = text.substring(0, text.length() - unit.length()).trim();
        }
        long raw;
        try {
            raw = switch (kind) {
                case DECIMAL -> Math.round(finite(text) * scale);
                case QNH -> Long.parseLong(text) - QNH_OFFSET;
                case BAUD -> Math.round(BAUD_CLOCK / (double) Math.max(1, Long.parseLong(text))) - 1;
                case ON_OFF -> switch (text.toLowerCase(Locale.ROOT)) {
                    case "on", "1" -> 1;
                    case "off", "0" -> 0;
                    default -> throw new NumberFormatException();
                };
                case CHOICE -> Long.parseLong(text.split(" ")[0]);
                case WHOLE, TEXT -> Long.parseLong(text);
            };
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + ": \"" + typed + "\" is not a valid value. " + limits());
        }
        return checkRaw(Long.toString(raw));
    }

    private static double finite(String text) {
        double d = Double.parseDouble(text.replace(',', '.'));
        if (!Double.isFinite(d)) {
            throw new NumberFormatException();
        }
        return d;
    }

    /**
     * Check a raw value, e.g. from a file, and return it tidied.
     *
     * @throws IllegalArgumentException with a message for the user
     */
    public String checkRaw(String raw) {
        if (kind == Kind.TEXT) {
            // $ and * mark the start and end of a command; the vario does not check the length
            if (raw.length() > max || !StandardCharsets.US_ASCII.newEncoder().canEncode(raw)
                    || raw.chars().anyMatch(c -> c < ' ' || c == '$' || c == '*' || c == '"' || c == 127)) {
                throw new IllegalArgumentException(name + ": " + limits());
            }
            return raw.trim();
        }
        long n;
        try {
            n = Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + ": \"" + raw + "\" is not a number");
        }
        boolean known = kind != Kind.CHOICE || choices.stream().anyMatch(c -> c.startsWith(n + " "));
        if (n < min || n > max || !known) {
            throw new IllegalArgumentException(name + " is out of range. " + limits());
        }
        return Long.toString(n);
    }

    /** What may be entered, as a sentence. */
    public String limits() {
        return switch (kind) {
            case TEXT -> "Use up to " + max + " plain letters, digits and spaces, without $ * or \".";
            case ON_OFF -> "Use on or off.";
            case CHOICE -> "Use one of: " + String.join(", ", choices) + ".";
            case BAUD -> "Use a baud rate such as 9600 or 115200.";
            default -> "Use " + show(min) + " to " + show(max) + (unit.isEmpty() ? "" : " " + unit) + ".";
        };
    }

    /** Baud rate for a raw BRG value, as the standard rate if it is within 3% of one. */
    public static int baud(int raw) {
        double exact = BAUD_CLOCK / (raw + 1.0);
        for (int b : STANDARD_BAUDS) {
            if (Math.abs(exact - b) < 0.03 * b) {
                return b;
            }
        }
        return (int) Math.round(exact);
    }
}
