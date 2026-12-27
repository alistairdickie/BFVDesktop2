package bfvdesktop2;

import bfvdesktop2.ui.MainWindow;
import bfvdesktop2.ui.Theme;
import com.fazecast.jSerialComm.SerialPort;

import javax.swing.SwingUtilities;
import java.security.KeyFactory;
import java.util.prefs.Preferences;

/** Starts BFVDesktop2. */
public final class App {

    /** @param args "--check" to test that a packaged app has all it needs, then exit: code 0 if so */
    public static void main(String[] args) {
        boolean check = args.length > 0 && args[0].equals("--check");
        System.setProperty("java.net.useSystemProxies", "true"); // for the update check
        Preferences prefs = Preferences.userRoot().node("bfvdesktop2");
        Theme.start(prefs);
        SwingUtilities.invokeLater(() -> {
            if (check) {
                check(prefs);
            } else {
                new MainWindow(prefs).setVisible(true);
            }
        });
    }

    private static void check(Preferences prefs) {
        int code = 1;
        try {
            new MainWindow(prefs); // not shown
            KeyFactory.getInstance("EC"); // needed for a secure connection to GitHub
            int ports = SerialPort.getCommPorts().length; // loads the serial library's own code
            System.out.println(AppInfo.NAME + " " + AppInfo.VERSION + " works here. Serial ports: " + ports);
            code = 0;
        } catch (Throwable e) {
            e.printStackTrace();
        }
        System.exit(code);
    }
}
