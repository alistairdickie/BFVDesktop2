package bfvdesktop2;

import bfvdesktop2.ui.MainWindow;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Starts BFVDesktop2. */
public final class App {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // the default look and feel is fine
            }
            new MainWindow().setVisible(true);
        });
    }
}
