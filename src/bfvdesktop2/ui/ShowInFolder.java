package bfvdesktop2.ui;

import javax.swing.SwingUtilities;
import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;

/** Shows a file in File Explorer, Finder or the Linux file manager. */
final class ShowInFolder {

    private ShowInFolder() {
    }

    /** @param failed called later on the Swing thread, with a message for the user */
    static void show(Path file, Consumer<String> failed) {
        new Thread(() -> { // it can take a while to open
            String problem = open(file.toAbsolutePath());
            if (problem != null) {
                SwingUtilities.invokeLater(() -> failed.accept(problem));
            }
        }, "show-in-folder").start();
    }

    /** Selects the file if the system can; otherwise just opens its folder. Returns null or the problem. */
    private static String open(Path file) {
        Path folder = file.getParent();
        if (!Files.isDirectory(folder)) {
            return "The folder " + folder + " is no longer there.";
        }
        try {
            boolean exists = Files.exists(file);
            if (exists && System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows")) {
                String root = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
                new ProcessBuilder(root + "\\explorer.exe", "/select,", "\"" + file + "\"").start();
                return null;
            }
            Desktop desktop = Desktop.getDesktop();
            if (exists && desktop.isSupported(Desktop.Action.BROWSE_FILE_DIR)) {
                desktop.browseFileDirectory(file.toFile());
            } else {
                desktop.open(folder.toFile());
            }
            return null;
        } catch (IOException | RuntimeException e) {
            return "Cannot open the folder. The file is " + file;
        }
    }
}
