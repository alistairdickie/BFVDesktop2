package bfvdesktop2.ui;

import bfvdesktop2.AppInfo;
import bfvdesktop2.UpdateCheck;

import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

/** Offers newer releases of the app. It uses the internet only if the user has allowed it, or asks it to check. */
final class Updates {

    static final String KEY = "checkUpdates";
    private static final String TITLE = "Check for updates";

    private Updates() {
    }

    static boolean allowed(Preferences prefs) {
        return prefs.getBoolean(KEY, false);
    }

    /** Call when the app opens. The first time, it asks whether it may check. */
    static void opened(Component owner, Preferences prefs) {
        if (prefs.get(KEY, null) == null) {
            Object[] options = {"Allow", "Don't allow"};
            int choice = JOptionPane.showOptionDialog(owner, SettingsPanel.message("May BFVDesktop2 use the internet to "
                            + "check for a newer release each time it opens?\n\nIt only asks GitHub which release is the "
                            + "latest. It sends nothing about you or your vario. You can change this in Preferences."),
                    TITLE, JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
            if (choice != 0 && choice != 1) {
                return; // closed without choosing, so ask again next time
            }
            prefs.putBoolean(KEY, choice == 0);
        }
        if (allowed(prefs)) {
            check(owner, result -> {
            });
        }
    }

    /** Check now, and offer a newer release if there is one. The result is a few words to show. */
    static void check(Component owner, Consumer<String> result) {
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws IOException {
                return UpdateCheck.latest();
            }

            @Override
            protected void done() {
                try {
                    String latest = get();
                    boolean newer = UpdateCheck.isNewer(latest, AppInfo.VERSION);
                    result.accept(newer ? "Version " + latest + " is available" : "You have the latest release");
                    if (newer) {
                        offer(owner, latest);
                    }
                } catch (InterruptedException | ExecutionException e) {
                    result.accept("Could not get an answer from GitHub");
                }
            }
        }.execute();
    }

    private static void offer(Component owner, String version) {
        Object[] options = {"Download", "Not now"};
        int choice = JOptionPane.showOptionDialog(owner, SettingsPanel.message("Version " + version + " of BFVDesktop2 is "
                        + "available. You have " + AppInfo.VERSION + ".\n\nDownload opens your web browser. When it has "
                        + "finished, close this app and open the downloaded file."),
                "A newer release is available", JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null,
                options, options[0]);
        if (choice == 0) {
            String address = UpdateCheck.download(version);
            try {
                Desktop.getDesktop().browse(URI.create(address));
            } catch (IOException | RuntimeException e) {
                JOptionPane.showMessageDialog(owner, SettingsPanel.message("Cannot open the web browser. The download is at "
                        + address), TITLE, JOptionPane.WARNING_MESSAGE);
            }
        }
    }
}
