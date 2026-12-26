package bfvdesktop2.device;

import java.util.List;

/**
 * A command the user can send.
 *
 * @param params  starting parameters, or null if it takes none
 * @param confirm question to ask first, or null
 */
public record Command(String code, String label, String params, String confirm) {

    public static final String RESTART = "RST";

    public static final List<Command> ALL = List.of(
            new Command("BVU", "Volume up (x2)", null, null),
            new Command("BVD", "Volume down (/2)", null, null),
            new Command("TMP", "Get temperature", null, null),
            new Command("BSD", "Play sound: Hz ms Hz ms ...", "800 500 400 500", null),
            new Command("BTN", "Simulate button press", null, null),
            new Command(RESTART, "Restart", null, null),
            new Command("RSX", "Restore default settings and restart", null,
                    "Replace every setting on the vario with its default, then restart it?"),
            new Command("SLP", "Sleep", null, null),
            new Command("SLX", "Sleep (no UART wake)", null, null),
            new Command("BSO", "Test lift, 0.1 m/s steps, 0 = off (v26)", "10", null));

    /** The line to send. */
    public String line(String typedParams) {
        return params == null || typedParams.isBlank() ? "$" + code + "*" : "$" + code + " " + typedParams.trim() + "*";
    }

    public boolean worksOn(FirmwareVersion v) {
        return !code.equals("BSO") || (v != null && v.hardware() == 26);
    }

    @Override
    public String toString() {
        return label;
    }
}
