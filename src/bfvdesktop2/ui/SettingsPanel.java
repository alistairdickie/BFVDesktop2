package bfvdesktop2.ui;

import bfvdesktop2.AppInfo;
import bfvdesktop2.device.Setting;
import bfvdesktop2.device.Settings;
import bfvdesktop2.device.SettingsFile;
import bfvdesktop2.device.Vario;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.prefs.Preferences;

/** The settings table, with editing, settings files and Save to vario. */
final class SettingsPanel extends Card {

    private final Vario vario;
    private final Preferences prefs;
    private final SettingsTableModel model;
    private final TableRowSorter<SettingsTableModel> sorter;
    private final JTable table;
    private final JCheckBox changedOnly = new JCheckBox("Changed from default");
    private final JCheckBox advanced = new JCheckBox("Show advanced");
    private final JButton read = new JButton("Read again");
    private final JButton load = new JButton("Load file");
    private final JButton saveFile = new JButton("Save file");
    private final JButton saveToVario = new JButton("Save to vario");
    private final JLabel unsaved = new JLabel();
    private final JLabel firmware = new JLabel();

    SettingsPanel(Vario vario, Preferences prefs) {
        super(new BorderLayout(0, 8));
        this.vario = vario;
        this.prefs = prefs;
        model = new SettingsTableModel(vario, this::edited);
        sorter = new TableRowSorter<>(model);
        table = new SettingsTable();
        setUpTable();
        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);
        top.add(row(Theme.style(new JLabel("Settings"), "heading"), gap(), firmware,
                Box.createHorizontalGlue(), read), BorderLayout.NORTH);
        top.add(topRow(), BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.setOpaque(false);
        bottom.add(bottomRow(), BorderLayout.NORTH);
        bottom.add(simulatorRow(), BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
        filter();
    }

    private void setUpTable() {
        table.setRowSorter(sorter);
        for (int i = 0; i < model.getColumnCount(); i++) {
            sorter.setSortable(i, false);
        }
        table.getTableHeader().setReorderingAllowed(false);
        Theme.alignHeadings(table);
        table.putClientProperty("terminateEditOnFocusLost", true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF); // so it scrolls sideways when it does not fit
        int description = Settings.ALL.stream()
                .mapToInt(s -> table.getFontMetrics(table.getFont()).stringWidth(s.description())).max().orElse(0) + 24;
        int[] widths = {72, 185, 115, 105, description, 60};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.setDefaultRenderer(Object.class, new Renderer());
    }

    private JPanel topRow() {
        changedOnly.addActionListener(e -> filter());
        advanced.setToolTipText("Also show settings this model does not use, and numbers the vario keeps for itself");
        advanced.addActionListener(e -> {
            Theme.style(advanced, advanced.isSelected() ? "advanced" : null); // as the names of those settings
            filter();
        });
        return row(changedOnly, gap(), gap(), advanced, Box.createHorizontalGlue());
    }

    private JPanel simulatorRow() {
        JButton simulator = Theme.style(new JButton("Bluefly simulator"), "link");
        simulator.setToolTipText(AppInfo.SIMULATOR_URL);
        simulator.addActionListener(e -> HelpDialog.openPage(this, AppInfo.SIMULATOR_URL));
        JLabel text = Theme.style(new JLabel("Hear audio settings before you change them:"), "muted");
        text.setMinimumSize(new Dimension(20, 16)); // cut short if there is no room
        return row(text, simulator, Box.createHorizontalGlue());
    }

    private JPanel bottomRow() {
        read.addActionListener(e -> vario.readSettings());
        load.addActionListener(e -> loadFile());
        saveFile.addActionListener(e -> saveFile());
        saveToVario.addActionListener(e -> saveToVario());
        saveToVario.setToolTipText("The vario only stores its settings when it restarts or goes to sleep");
        Theme.style(unsaved, "warn");
        Theme.style(saveToVario, "primary");
        unsaved.setMinimumSize(new Dimension(20, 16)); // cut short if there is no room
        return row(load, gap(), saveFile, gap(), Box.createHorizontalGlue(), unsaved, gap(), saveToVario);
    }

    /** See-through, to go on a card. */
    static JPanel row(Component... parts) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.X_AXIS));
        for (Component c : parts) {
            if (c instanceof JCheckBox box) {
                box.setOpaque(false);
            }
            p.add(c);
        }
        return p;
    }

    static Component gap() {
        return Box.createHorizontalStrut(8);
    }

    /** Show the vario's present state. */
    void refresh() {
        boolean known = vario.isConnected() && vario.settings() != null;
        if (!known && table.isEditing()) {
            table.getCellEditor().cancelCellEditing();
        }
        boolean usable = known && vario.version() != null && vario.version().supported();
        firmware.setText("Firmware: " + (vario.version() == null ? "-" : vario.version()));
        firmware.setToolTipText(vario.version() == null ? null : firmware.getText());
        Theme.style(firmware, vario.version() == null ? "muted" : "firmware");
        firmware.setMinimumSize(new Dimension(80, firmware.getPreferredSize().height)); // cut short if there is no room
        read.setEnabled(vario.isConnected());
        load.setEnabled(usable);
        saveFile.setEnabled(known && vario.version() != null);
        saveToVario.setEnabled(usable && vario.isUnsaved());
        unsaved.setText(vario.isUnsaved() ? "In use, but not saved on the vario yet" : "");
        model.refresh();
        if (!table.isEditing()) {
            filter();
        }
    }

    private void filter() {
        sorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends SettingsTableModel, ? extends Integer> entry) {
                Setting s = model.setting(entry.getIdentifier());
                if (!advanced.isSelected() && !Settings.isEveryday(s, vario.version())) {
                    return false;
                }
                return !changedOnly.isSelected() || model.differsFromDefault(s);
            }
        });
    }

    private void edited(Setting s, String text) {
        String current = model.raw(s);
        if (current == null || text.equals(plain(s, current))) {
            return;
        }
        String raw;
        try {
            raw = s.parse(text);
        } catch (IllegalArgumentException e) {
            // after the table has finished with the edit
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, e.getMessage(),
                    s.name(), JOptionPane.WARNING_MESSAGE));
            return;
        }
        if (!raw.equals(current)) {
            SwingUtilities.invokeLater(() -> {
                Map<String, String> change = Map.of(s.code(), raw);
                if (confirmRisky(change)) {
                    vario.change(change);
                }
            });
        }
    }

    /** The value without its unit, as put in the editor. */
    private static String plain(Setting s, String raw) {
        return s.kind() == Setting.Kind.TEXT ? raw : s.show(Integer.parseInt(raw));
    }

    /** Warn about changes that could affect the connection or stored flights. */
    private boolean confirmRisky(Map<String, String> change) {
        StringBuilder text = new StringBuilder();
        if (change.containsKey("BRB")) {
            int baud = Setting.baud(Integer.parseInt(change.get("BRB")));
            text.append(vario.isOnUart1()
                    ? "UART1 is this connection. The app will reconnect at " + baud
                    + " baud. If that fails, choose that baud rate and connect again.\n\n"
                    : "This changes the speed of the vario's " + (vario.version().isTtlGps() ? "TTL" : "USB")
                    + " connection to " + baud + " baud. Use that speed the next time you connect that way.\n\n");
        }
        if ("8".equals(change.get("BOM"))) {
            text.append("Serial bridge mode stops the live output and passes everything sent over USB "
                    + "to the vario's other serial device (Bluetooth).\n\n");
        }
        if (change.containsKey("BSN") || change.containsKey("BFN")) {
            text.append("The vario keeps the IGC sector and file numbers itself. "
                    + "A wrong number can overwrite stored flights.\n\n");
        }
        if (text.isEmpty()) {
            return true;
        }
        return JOptionPane.showConfirmDialog(this, message(text + "Continue?"), "Check this change",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.OK_OPTION;
    }

    private void saveToVario() {
        if (JOptionPane.showConfirmDialog(this,
                message("Your changes are in use now, but the vario only stores them when it restarts "
                        + "or goes to sleep. If it loses power first, they are lost.\n\nRestart the vario now to save them?"),
                "Save to vario", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION) {
            vario.save();
        }
    }

    private JFileChooser chooser() {
        JFileChooser c = new JFileChooser(prefs.get("settingsDir", System.getProperty("user.home")));
        c.setFileFilter(new FileNameExtensionFilter("Bluefly settings (*.bfv)", "bfv"));
        return c;
    }

    private void saveFile() {
        JFileChooser c = chooser();
        c.setSelectedFile(new File("bluefly_" + vario.version().hardware() + "." + vario.version().revision() + ".bfv"));
        if (c.showSaveDialog(this) != JFileChooser.APPROVE_OPTION || vario.settings() == null) {
            return;
        }
        File file = c.getSelectedFile();
        if (!file.getName().contains(".")) {
            file = new File(file.getPath() + ".bfv");
        }
        if (file.exists() && JOptionPane.showConfirmDialog(this, "Replace " + file.getName() + "?",
                "Save file", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        prefs.put("settingsDir", file.getParent());
        try {
            SettingsFile.save(file.toPath(), vario.version(), vario.settings());
        } catch (IOException e) {
            problem("Cannot save " + file + ": " + e.getMessage());
        }
    }

    private void loadFile() {
        JFileChooser c = chooser();
        if (c.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        prefs.put("settingsDir", c.getSelectedFile().getParent());
        SettingsFile.Loaded loaded;
        try {
            loaded = SettingsFile.load(c.getSelectedFile().toPath());
        } catch (IOException e) {
            problem("Cannot read " + c.getSelectedFile() + ": " + e.getMessage());
            return;
        }
        if (vario.settings() == null || vario.version() == null) {
            return; // disconnected while choosing
        }
        Map<String, String> changes = changesFrom(loaded);
        StringBuilder text = new StringBuilder();
        changes.forEach((code, raw) -> {
            Setting s = Settings.find(code);
            text.append(s.name()).append(": ").append(s.showRaw(model.raw(s)))
                    .append("  ->  ").append(s.showRaw(raw)).append('\n');
        });
        if (changes.isEmpty()) {
            text.append("The vario already has these settings.\n");
        }
        if (!loaded.problems().isEmpty()) {
            text.append("\nNot used from the file:\n").append(String.join("\n", loaded.problems())).append('\n');
        }
        JTextArea area = new JTextArea(text.toString(), 18, 55);
        area.setEditable(false);
        area.setCaretPosition(0);
        if (changes.isEmpty()) {
            JOptionPane.showMessageDialog(this, new JScrollPane(area), "Load settings", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Object[] options = {"Send to vario", "Cancel"};
        if (JOptionPane.showOptionDialog(this, new JScrollPane(area), "Load settings: " + changes.size() + " to change",
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[1]) == 0
                && confirmRisky(changes)) {
            vario.change(changes);
        }
    }

    /** What the file would change. The vario's own IGC numbers are never loaded. */
    private Map<String, String> changesFrom(SettingsFile.Loaded loaded) {
        Map<String, String> changes = new LinkedHashMap<>();
        loaded.values().forEach((code, raw) -> {
            Setting s = Settings.find(code);
            String current = model.raw(s);
            if (current != null && !raw.equals(current) && !Settings.isBookkeeping(s)
                    && Settings.canChange(s, vario.version())) {
                changes.put(code, raw);
            }
        });
        return changes;
    }

    private void problem(String text) {
        JOptionPane.showMessageDialog(this, message(text), "BFVDesktop2", JOptionPane.ERROR_MESSAGE);
    }

    /** Text for a dialog, wrapped to a sensible width. */
    static Component message(String text) {
        String html = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
        return new JLabel("<html><body style='width: 300px'>" + html + "</body></html>");
    }

    /** Uses a drop-down or a text box to suit each setting. */
    private final class SettingsTable extends JTable {

        SettingsTable() {
            super(model);
        }

        /** Fill the space when there is room to spare. */
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return getParent() != null && getPreferredSize().width < getParent().getWidth();
        }

        @Override
        public TableCellEditor getCellEditor(int row, int column) {
            Setting s = model.setting(convertRowIndexToModel(row));
            String raw = model.raw(s);
            String shown = raw == null ? "" : plain(s, raw);
            DefaultCellEditor editor = switch (s.kind()) {
                case ON_OFF -> dropDown(shown, false, "on", "off");
                case CHOICE -> dropDown(shown, false, s.choices().toArray(new String[0]));
                case BAUD -> dropDown(shown, true, "9600", "19200", "38400", "57600", "115200");
                default -> new DefaultCellEditor(new JTextField()) {
                    @Override
                    public Component getTableCellEditorComponent(JTable t, Object v, boolean sel, int r, int c) {
                        JTextField f = (JTextField) super.getTableCellEditorComponent(t, shown, sel, r, c);
                        SwingUtilities.invokeLater(f::selectAll);
                        return f;
                    }
                };
            };
            editor.setClickCountToStart(1);
            return editor;
        }

        private DefaultCellEditor dropDown(String shown, boolean editable, String... items) {
            JComboBox<String> box = new JComboBox<>(items);
            box.setEditable(editable);
            return new DefaultCellEditor(box) {
                @Override
                public Component getTableCellEditorComponent(JTable t, Object v, boolean sel, int r, int c) {
                    return super.getTableCellEditorComponent(t, shown, sel, r, c);
                }
            };
        }

        @Override
        public String getToolTipText(java.awt.event.MouseEvent e) {
            int row = rowAtPoint(e.getPoint());
            if (row < 0) {
                return null;
            }
            Setting s = model.setting(convertRowIndexToModel(row));
            return s.name() + ": " + s.description() + ". " + s.limits();
        }
    }

    /** Shows a value on a coloured patch if it is not the default, is being sent, or was not accepted. */
    private final class Renderer extends DefaultTableCellRenderer {

        private String patch; // the theme colour, or null

        @Override
        protected void paintComponent(Graphics g) {
            if (patch != null) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(Theme.color(patch));
                int width = Math.min(getPreferredSize().width - 6, getWidth() - 3);
                g2.fillRoundRect(3, 3, width, getHeight() - 6, 12, 12);
                g2.dispose();
            }
            super.paintComponent(g);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus,
                                                       int row, int column) {
            super.getTableCellRendererComponent(t, value, selected, false, row, column);
            Setting s = model.setting(t.convertRowIndexToModel(row));
            boolean isValue = column == SettingsTableModel.VALUE;
            patch = !isValue ? null : vario.unconfirmed(s.code()) != null ? "sending" : vario.hasFailed(s.code()) ? "failed"
                    : model.differsFromDefault(s) ? "changed" : null;
            if (isValue && model.differsFromDefault(s)) {
                setFont(getFont().deriveFont(Font.BOLD));
            }
            boolean isAdvanced = column == SettingsTableModel.NAME && !Settings.isEveryday(s, vario.version());
            boolean strong = isValue || column == SettingsTableModel.NAME;
            setForeground(patch != null ? Theme.color(patch + "Text")
                    : isAdvanced ? Theme.color("advanced")
                    : selected ? t.getSelectionForeground() : strong ? t.getForeground() : Theme.color("muted"));
            setBackground(selected ? t.getSelectionBackground() : t.getBackground());
            setOpaque(patch == null); // otherwise painted above, under the patch
            return this;
        }
    }
}
