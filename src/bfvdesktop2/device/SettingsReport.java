package bfvdesktop2.device;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The settings as the vario reports them, code to raw text. It sends two lines:
 *
 * <pre>
 * BST BFK BFL ... BAM BPN
 * SET 13622 100 20 ... 0 "NKN"
 * </pre>
 *
 * The first SET number is a marker used by the firmware, not a setting.
 */
public record SettingsReport(Map<String, String> values) {

    /** Returns null if the lines do not belong together, e.g. one was cut short. */
    public static SettingsReport parse(String keysLine, String valuesLine) {
        List<String> keys = split(keysLine);
        List<String> values = split(valuesLine);
        if (keys.size() < 2 || !keys.get(0).equals("BST")
                || values.size() != keys.size() + 1 || !values.get(0).equals("SET")) {
            return null;
        }
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 1; i < keys.size(); i++) {
            map.put(keys.get(i), values.get(i + 1));
        }
        return new SettingsReport(Collections.unmodifiableMap(map));
    }

    /** The raw number for a code, or -1 if it is missing or not a number. */
    public int raw(String code) {
        try {
            return Integer.parseInt(values.getOrDefault(code, ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Split at spaces, keeping "quoted text" together and dropping its quotes. */
    private static List<String> split(String line) {
        List<String> parts = new ArrayList<>();
        int i = 0;
        while (i < line.length()) {
            if (line.charAt(i) == ' ') {
                i++;
                continue;
            }
            int end;
            if (line.charAt(i) == '"') {
                end = line.lastIndexOf('"'); // the name is last and may itself contain quotes
                if (end == i) {
                    end = line.length();
                }
                parts.add(line.substring(i + 1, end));
                i = end + 1;
            } else {
                end = line.indexOf(' ', i);
                if (end < 0) {
                    end = line.length();
                }
                parts.add(line.substring(i, end));
                i = end;
            }
        }
        return parts;
    }
}
