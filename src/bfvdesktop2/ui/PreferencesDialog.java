package bfvdesktop2.ui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.AbstractTableModel;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Chooses the theme, shows what the app has saved on this computer, and deletes any of it. */
final class PreferencesDialog extends JDialog {

    /**
     * Something the app remembers.
     *
     * @param keys the preferences that hold it; it counts as saved if the first is
     * @param text shows the saved value
     */
    private record Item(String label, List<String> keys, Function<Preferences, String> text) {
    }

    private static final Item WINDOW = new Item("Window position, size and dividers", List.of("windowWidth",
            "windowHeight", "windowX", "windowY", "windowMaximized", "dividerSides", "dividerLevels"),
            p -> p.get("windowWidth", "?") + " x " + p.get("windowHeight", "?") + " at "
                    + p.get("windowX", "?") + ", " + p.get("windowY", "?")
                    + (p.getBoolean("windowMaximized", false) ? ", maximized" : ""));
    private static final List<Item> KNOWN = List.of(
            new Item("Theme", List.of("theme"), p -> Theme.saved(p).toString()),
            new Item("Check for updates", List.of(Updates.KEY), p -> Updates.allowed(p) ? "allowed" : "not allowed"),
            new Item("Port", List.of("port"),
                    p -> p.get("port", "").isEmpty() ? "Find Bluefly automatically" : p.get("port", "")),
            new Item("Baud rate", List.of("baud"), p -> p.get("baud", "")),
            new Item("Advanced port list", List.of("anyPort"), p -> p.getBoolean("anyPort", false) ? "on" : "off"),
            new Item("Time shown on the graph", List.of("graphSeconds"), p -> p.get("graphSeconds", "") + " seconds"),
            new Item("Folder for settings files", List.of("settingsDir"), p -> p.get("settingsDir", "")),
            new Item("Folder for IGC flights", List.of("igcDir"), p -> p.get("igcDir", "")),
            new Item("Firmware folder", List.of(FirmwareDialog.FOLDER_KEY),
                    p -> p.get(FirmwareDialog.FOLDER_KEY, "")),
            WINDOW);

    private final Preferences prefs;
    private final WindowLayout layout;
    private final Table model = new Table();
    private final JTable table = new JTable(model);
    private final JButton delete = new JButton("Delete selected");
    private final JButton deleteAll = new JButton("Delete all...");
    private final JLabel status = new JLabel(" ");
    private final JComboBox<Theme> theme = new JComboBox<>(Theme.values());
    private final JCheckBox updates = new JCheckBox("Check for a newer release when the app opens");
    private final JButton checkNow = new JButton("Check now");
    private final JLabel checked = Theme.style(new JLabel(), "muted");

    PreferencesDialog(JFrame owner, Preferences prefs, WindowLayout layout) {
        super(owner, "Preferences", true);
        this.prefs = prefs;
        this.layout = layout;
        table.getTableHeader().setReorderingAllowed(false);
        Theme.alignHeadings(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(230);
        table.getColumnModel().getColumn(1).setPreferredWidth(380);
        table.getSelectionModel().addListSelectionListener(e -> buttons());
        delete.addActionListener(e -> delete(Arrays.stream(table.getSelectedRows()).mapToObj(model.items::get).toList()));
        deleteAll.addActionListener(e -> askDeleteAll());
        JButton close = new JButton("Close");
        close.addActionListener(e -> setVisible(false));

        theme.setSelectedItem(Theme.saved(prefs));
        theme.setMaximumSize(theme.getPreferredSize());
        theme.addActionListener(e -> chooseTheme());

        updates.setToolTipText("Uses the internet to ask GitHub which release is the latest");
        updates.addActionListener(e -> {
            prefs.putBoolean(Updates.KEY, updates.isSelected());
            refresh();
        });
        checkNow.addActionListener(e -> {
            checkNow.setEnabled(false);
            checked.setText("Checking...");
            Updates.check(this, result -> {
                checkNow.setEnabled(true);
                checked.setText(result);
            });
        });

        JTextField place = new JTextField(place(prefs)); // so it can be copied
        place.setEditable(false);
        place.setBorder(BorderFactory.createEmptyBorder());
        place.setOpaque(false);
        JPanel saved = new JPanel(new BorderLayout(0, 4));
        saved.add(new JLabel("What the app has saved on this computer. Settings on the vario are not affected."),
                BorderLayout.NORTH);
        saved.add(SettingsPanel.row(new JLabel("Kept in: "), place), BorderLayout.SOUTH);
        JPanel top = new JPanel(new BorderLayout(0, 14));
        top.add(SettingsPanel.row(Theme.style(new JLabel("Theme"), "heading"), SettingsPanel.gap(),
                SettingsPanel.gap(), theme), BorderLayout.NORTH);
        top.add(SettingsPanel.row(Theme.style(new JLabel("Updates"), "heading"), SettingsPanel.gap(),
                SettingsPanel.gap(), updates, SettingsPanel.gap(), checkNow, SettingsPanel.gap(), checked,
                Box.createHorizontalGlue()), BorderLayout.CENTER);
        top.add(saved, BorderLayout.SOUTH);
        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.add(status, BorderLayout.NORTH);
        bottom.add(SettingsPanel.row(delete, SettingsPanel.gap(), deleteAll, Box.createHorizontalGlue(), close),
                BorderLayout.SOUTH);
        JPanel all = new JPanel(new BorderLayout(0, 8));
        all.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        all.add(top, BorderLayout.NORTH);
        all.add(new JScrollPane(table), BorderLayout.CENTER);
        all.add(bottom, BorderLayout.SOUTH);
        setContentPane(all);
        setSize(760, 520);
        getRootPane().setDefaultButton(close);
    }

    void open() {
        status.setText(" ");
        checked.setText("");
        refresh();
        setLocationRelativeTo(getOwner());
        setVisible(true);
    }

    private void chooseTheme() {
        Theme chosen = (Theme) theme.getSelectedItem();
        chosen.save(prefs);
        Theme.apply(chosen.isDark());
        refresh();
    }

    /** Where Java keeps preferences on this system. */
    private static String place(Preferences prefs) {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            return "Windows registry, HKEY_CURRENT_USER\\Software\\JavaSoft\\Prefs\\" + prefs.name();
        }
        String home = System.getProperty("user.home");
        return os.startsWith("mac") ? home + "/Library/Preferences/com.apple.java.util.prefs.plist"
                : home + "/.java/.userPrefs/" + prefs.name();
    }

    void refresh() {
        List<Item> items = new ArrayList<>();
        try {
            List<String> saved = new ArrayList<>(List.of(prefs.keys()));
            for (Item item : KNOWN) {
                if (saved.contains(item.keys().get(0))) {
                    items.add(item);
                }
                saved.removeAll(item.keys());
            }
            for (String key : saved) { // from another version of the app
                items.add(new Item(key, List.of(key), p -> p.get(key, "")));
            }
        } catch (BackingStoreException e) {
            status.setText("Cannot read the preferences: " + e.getMessage());
        }
        updates.setSelected(Updates.allowed(prefs));
        model.items = items;
        model.fireTableDataChanged();
        buttons();
    }

    private void buttons() {
        delete.setEnabled(table.getSelectedRowCount() > 0);
        deleteAll.setEnabled(!model.items.isEmpty());
    }

    private void askDeleteAll() {
        Object[] options = {"Delete all", "Cancel"};
        if (JOptionPane.showOptionDialog(this, "Delete everything the app has saved on this computer?", "Preferences",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[1]) == 0) {
            delete(List.copyOf(model.items));
        }
    }

    private void delete(List<Item> items) {
        for (Item item : items) {
            item.keys().forEach(prefs::remove);
            if (item == WINDOW) {
                layout.doNotSave();
            }
        }
        try {
            prefs.flush();
            status.setText("Deleted. The app uses its defaults for these the next time it starts.");
        } catch (BackingStoreException e) {
            status.setText("Cannot delete the preferences: " + e.getMessage());
        }
        refresh();
    }

    private final class Table extends AbstractTableModel {

        private List<Item> items = List.of();

        @Override
        public int getRowCount() {
            return items.size();
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return column == 0 ? "Preference" : "Saved value";
        }

        @Override
        public Object getValueAt(int row, int column) {
            Item item = items.get(row);
            return column == 0 ? item.label() : item.text().apply(prefs);
        }
    }
}
