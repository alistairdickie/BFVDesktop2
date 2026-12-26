package bfvdesktop2.ui;

import bfvdesktop2.device.Vario;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.text.BadLocationException;
import java.awt.BorderLayout;

/** Everything sent and received, and a box for sending raw text. */
final class LogPanel extends Card {

    private static final int MAX_CHARS = 200_000;

    private final Vario vario;
    private final JTextArea log = new JTextArea();
    private final JCheckBox stream = new JCheckBox("Stream text", true);
    private final JTextField input = new JTextField();
    private final JButton send = new JButton("Send");

    LogPanel(Vario vario) {
        super(new BorderLayout(0, 8));
        this.vario = vario;
        log.setEditable(false);
        Theme.style(log, "monospaced");
        JMenuItem copy = new JMenuItem("Copy");
        copy.addActionListener(e -> log.copy());
        JPopupMenu menu = new JPopupMenu();
        menu.add(copy);
        log.setComponentPopupMenu(menu);
        JButton clear = new JButton("Clear");
        clear.addActionListener(e -> log.setText(""));
        input.setToolTipText("Sent exactly as typed. <CR> and <LF> send those characters, "
                + "a trailing < sends a line feed, and # starts bytes in hex");
        input.addActionListener(e -> send());
        send.addActionListener(e -> send());
        add(SettingsPanel.row(Theme.style(new JLabel("Serial log"), "heading"), Box.createHorizontalGlue(), stream,
                SettingsPanel.gap(), clear), BorderLayout.NORTH);
        add(new JScrollPane(log), BorderLayout.CENTER);
        add(SettingsPanel.row(new JLabel("Raw send  "), input, SettingsPanel.gap(), send), BorderLayout.SOUTH);
        refresh();
    }

    void refresh() {
        send.setEnabled(vario.isConnected());
    }

    private void send() {
        if (!vario.isConnected() || input.getText().isBlank()) {
            return;
        }
        try {
            vario.sendRaw(RawText.toBytes(input.getText()));
            sent(input.getText().trim());
        } catch (IllegalArgumentException e) {
            JOptionPane.showMessageDialog(this, "After #, use pairs of hex digits, such as #24 42 53.",
                    "Raw send", JOptionPane.WARNING_MESSAGE);
        }
    }

    void received(String line) {
        if (stream.isSelected()) {
            append(line);
        }
    }

    void sent(String line) {
        append("> " + line);
    }

    private void append(String line) {
        log.append(line + "\n");
        int length = log.getDocument().getLength();
        if (length > MAX_CHARS) {
            try {
                log.getDocument().remove(0, length - MAX_CHARS * 9 / 10);
            } catch (BadLocationException e) {
                log.setText("");
            }
        }
        if (log.getSelectionStart() == log.getSelectionEnd()) { // leave text being copied alone
            log.setCaretPosition(log.getDocument().getLength());
        }
    }
}
