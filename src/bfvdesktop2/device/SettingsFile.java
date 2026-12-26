package bfvdesktop2.device;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Settings saved as text, one per line: code=raw value. Lines starting with #
 * are comments.
 */
public final class SettingsFile {

    /** What a file holds, and a message for each line that could not be used. */
    public record Loaded(Map<String, String> values, List<String> problems) {
    }

    private SettingsFile() {
    }

    public static void save(Path file, FirmwareVersion version, SettingsReport report) throws IOException {
        Files.writeString(file, format(version, report), StandardCharsets.UTF_8);
    }

    public static Loaded load(Path file) throws IOException {
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    static String format(FirmwareVersion version, SettingsReport report) {
        StringBuilder b = new StringBuilder("# BFVDesktop2 settings\n# Vario: " + version + "\n");
        for (Setting s : Settings.ALL) {
            String raw = report.values().get(s.code());
            if (raw != null) {
                b.append("\n# ").append(s.name()).append(": ").append(s.showRaw(raw)).append('\n');
                b.append(s.code()).append('=').append(raw).append('\n');
            }
        }
        return b.toString();
    }

    static Loaded parse(String text) {
        Map<String, String> values = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (String line : text.split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            int equals = line.indexOf('=');
            Setting s = equals < 0 ? null : Settings.find(line.substring(0, equals).trim());
            if (s == null) {
                problems.add("Not a setting: " + (line.length() > 60 ? line.substring(0, 60) + "..." : line));
                continue;
            }
            try {
                values.put(s.code(), s.checkRaw(line.substring(equals + 1)));
            } catch (IllegalArgumentException e) {
                problems.add(e.getMessage());
            }
        }
        return new Loaded(values, problems);
    }
}
