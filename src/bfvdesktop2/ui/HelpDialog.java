package bfvdesktop2.ui;

import bfvdesktop2.AppInfo;

import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import javax.swing.event.HyperlinkEvent;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** The app's version and the help page, help.html, which links to the README and BlueFlyVario.com. */
final class HelpDialog extends JDialog {

    private static final Path LOCAL_README = Path.of("README.md"); // when run from the project folder

    HelpDialog(JFrame owner) {
        super(owner, AppInfo.NAME + " help");
        JLabel version = new JLabel(AppInfo.NAME + " version " + AppInfo.VERSION
                + ", released " + AppInfo.RELEASED);
        Theme.style(version, "heading");
        version.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        add(version, BorderLayout.NORTH);

        JEditorPane page = new JEditorPane();
        page.setEditable(false);
        page.setContentType("text/html");
        page.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true); // use the font below
        page.setFont(UIManager.getFont("defaultFont"));
        page.setBorder(BorderFactory.createEmptyBorder(4, 12, 12, 12));
        page.setText(helpText());
        page.setCaretPosition(0);
        page.addHyperlinkListener(e -> {
            if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED) {
                if (e.getURL() != null) {
                    openPage(this, e.getURL().toString());
                } else {
                    openReadme(); // its link is not a web address
                }
            }
        });
        add(new JScrollPane(page), BorderLayout.CENTER);
        setSize(640, 640);
        setLocationRelativeTo(owner);
    }

    static String helpText() {
        try (InputStream in = HelpDialog.class.getResourceAsStream("help.html")) {
            return in == null ? "The help page is missing." : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "The help page cannot be read.";
        }
    }

    static void openPage(Component parent, String address) {
        try {
            Desktop.getDesktop().browse(URI.create(address));
        } catch (IOException | RuntimeException e) {
            JOptionPane.showMessageDialog(parent, SettingsPanel.message("Cannot open the web browser. The page is at "
                    + address), AppInfo.NAME, JOptionPane.WARNING_MESSAGE);
        }
    }

    private void openReadme() {
        try {
            if (!AppInfo.README_URL.isEmpty()) {
                Desktop.getDesktop().browse(URI.create(AppInfo.README_URL));
            } else {
                JTextArea text = new JTextArea(Files.readString(LOCAL_README), 30, 80);
                text.setEditable(false);
                text.setLineWrap(true);
                text.setWrapStyleWord(true);
                text.setCaretPosition(0);
                JOptionPane.showMessageDialog(this, new JScrollPane(text), "README", JOptionPane.PLAIN_MESSAGE);
            }
        } catch (IOException | RuntimeException e) {
            JOptionPane.showMessageDialog(this, SettingsPanel.message("Cannot open the README. "
                    + AppInfo.README_URL), "README", JOptionPane.WARNING_MESSAGE);
        }
    }
}
