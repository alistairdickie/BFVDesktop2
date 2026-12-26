package bfvdesktop2;

import java.awt.GraphicsEnvironment;
import javax.swing.JOptionPane;

/**
 * Starts the app from the .jar, or explains why it cannot. Package.java builds
 * this one class for Java 8, so that an old Java can run it and show the
 * message. Keep to Java 8 here, and do not refer to the app's other classes.
 */
public final class Launcher {

    private static final int NEEDED = 21;

    public static void main(String[] args) throws Exception {
        String version = System.getProperty("java.specification.version"); // "1.8" for Java 8, then "9", "10"...
        int java = Integer.parseInt(version.startsWith("1.") ? version.substring(2) : version);
        if (java >= NEEDED) {
            Class.forName("bfvdesktop2.App").getMethod("main", String[].class).invoke(null, (Object) args);
            return;
        }
        String message = "BFVDesktop2 needs Java " + NEEDED + " or later, but this file was opened with Java " + java
                + ".\n\nThe Windows, Mac and Linux downloads have the right Java built in:\n"
                + "https://github.com/alistairdickie/BFVDesktop2/releases";
        System.err.println(message);
        if (!GraphicsEnvironment.isHeadless()) {
            JOptionPane.showMessageDialog(null, message, "BFVDesktop2", JOptionPane.WARNING_MESSAGE);
        }
        System.exit(1);
    }
}
