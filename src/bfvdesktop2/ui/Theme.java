package bfvdesktop2.ui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;

/** The app's two themes. Their colours are in the .properties files beside this one. */
public enum Theme {

    MATCH("Match my computer"),
    DAYLIGHT("Daylight"),
    NIGHT("Night");

    private static final String KEY = "theme";

    private final String label;

    Theme(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }

    static Theme saved(Preferences prefs) {
        String name = prefs.get(KEY, "");
        for (Theme t : values()) {
            if (t.name().equalsIgnoreCase(name)) {
                return t;
            }
        }
        return MATCH;
    }

    void save(Preferences prefs) {
        prefs.put(KEY, name().toLowerCase(Locale.ROOT));
    }

    /** Call before making any window, and before Java starts its graphics. */
    public static void start(Preferences prefs) {
        boolean dark = saved(prefs).isDark();
        // the Mac's title bar, which can only be set now
        System.setProperty("apple.awt.application.appearance", dark ? "NSAppearanceNameDarkAqua" : "NSAppearanceNameAqua");
        apply(dark);
    }

    /** Use the theme now, in every open window. */
    static void apply(boolean dark) {
        if (UIManager.getLookAndFeel() instanceof FlatLaf now && now.isDark() == dark) {
            return;
        }
        FlatLaf.registerCustomDefaultsSource("bfvdesktop2.ui");
        if (dark) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }
        FlatLaf.updateUI();
    }

    /** One of the BFV colours in the .properties files. */
    static Color color(String name) {
        Color c = UIManager.getColor("BFV." + name);
        return c == null ? Color.GRAY : c;
    }

    /** Give a component one of the styles in FlatLaf.properties. */
    static <C extends JComponent> C style(C component, String style) {
        component.putClientProperty("FlatLaf.styleClass", style);
        return component;
    }

    /** Column headings line up with the text below them. */
    static void alignHeadings(JTable table) {
        if (table.getTableHeader().getDefaultRenderer() instanceof JLabel heading) {
            heading.setHorizontalAlignment(SwingConstants.LEADING);
        }
    }

    /** May take a moment for MATCH, which asks the system. */
    boolean isDark() {
        return this == NIGHT || this == MATCH && systemIsDark();
    }

    private static boolean systemIsDark() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            return answer(System.getenv().getOrDefault("SystemRoot", "C:\\Windows") + "\\System32\\reg.exe", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "/v", "AppsUseLightTheme")
                    .matches("(?s).*\\s0x0\\s.*");
        }
        return os.startsWith("mac") ? answer("defaults", "read", "-g", "AppleInterfaceStyle").contains("Dark")
                : answer("gsettings", "get", "org.gnome.desktop.interface", "color-scheme").contains("dark");
    }

    /** What a command prints, or "" if it fails. */
    private static String answer(String... command) {
        try {
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            p.getOutputStream().close();
            if (!p.waitFor(2, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return "";
            }
            return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return ""; // no such command here
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "";
        }
    }
}
