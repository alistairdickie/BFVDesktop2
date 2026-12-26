package bfvdesktop2;

import bfvdesktop2.ui.MainWindow;
import com.fazecast.jSerialComm.SerialPort;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Starts BFVDesktop2. */
public final class App {

    /** @param args "--check" to test that a packaged app has all it needs, then exit: code 0 if so */
    public static void main(String[] args) {
        boolean check = args.length > 0 && args[0].equals("--check");
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // the default look and feel is fine
            }
            if (check) {
                check();
            } else {
                new MainWindow().setVisible(true);
            }
        });
    }

    private static void check() {
        int code = 1;
        try {
            new MainWindow(); // not shown
            int ports = SerialPort.getCommPorts().length; // loads the serial library's own code
            System.out.println(AppInfo.NAME + " " + AppInfo.VERSION + " works here. Serial ports: " + ports);
            code = 0;
        } catch (Throwable e) {
            e.printStackTrace();
        }
        System.exit(code);
    }
}
