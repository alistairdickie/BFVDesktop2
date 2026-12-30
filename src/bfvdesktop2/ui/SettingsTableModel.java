package bfvdesktop2.ui;

import bfvdesktop2.device.FirmwareVersion;
import bfvdesktop2.device.Setting;
import bfvdesktop2.device.Settings;
import bfvdesktop2.device.Vario;

import javax.swing.table.AbstractTableModel;
import java.util.Locale;
import java.util.function.BiConsumer;

/** Every setting, with the vario's value and the default. Only the value can be edited. */
final class SettingsTableModel extends AbstractTableModel {

    static final int NAME = 1;
    static final int VALUE = 2;
    private static final String[] COLUMNS = {"Group", "Setting", "Value", "Default", "Description", "Code"};

    private final Vario vario;
    private final BiConsumer<Setting, String> onEdit;

    /** @param onEdit called with the setting and the text the user entered */
    SettingsTableModel(Vario vario, BiConsumer<Setting, String> onEdit) {
        this.vario = vario;
        this.onEdit = onEdit;
    }

    void refresh() {
        fireTableRowsUpdated(0, getRowCount() - 1);
    }

    Setting setting(int row) {
        return Settings.ALL.get(row);
    }

    /** The raw value being sent, else the vario's own, or null if it is not known. */
    String raw(Setting s) {
        String sending = vario.unconfirmed(s.code());
        if (sending != null) {
            return sending;
        }
        return vario.settings() == null ? null : vario.settings().values().get(s.code());
    }

    /** Null until the version is known. */
    String defaultRaw(Setting s) {
        FirmwareVersion v = vario.version();
        if (v == null) {
            return null;
        }
        return s.kind() == Setting.Kind.TEXT ? Settings.DEFAULT_PILOT_NAME
                : Integer.toString(Settings.defaultRaw(s, v));
    }

    boolean differsFromDefault(Setting s) {
        String raw = raw(s);
        String dflt = defaultRaw(s);
        return raw != null && dflt != null && !raw.equals(dflt) && !Settings.isBookkeeping(s);
    }

    @Override
    public int getRowCount() {
        return Settings.ALL.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public boolean isCellEditable(int row, int column) {
        Setting s = setting(row);
        return column == VALUE && vario.isConnected() && raw(s) != null
                && vario.version() != null && vario.version().supported()
                && Settings.canChange(s, vario.version());
    }

    @Override
    public Object getValueAt(int row, int column) {
        Setting s = setting(row);
        return switch (column) {
            case 0 -> groupName(s.group());
            case NAME -> s.name();
            case VALUE -> raw(s) == null ? "" : s.showRaw(raw(s));
            case 3 -> defaultRaw(s) == null ? "" : s.showRaw(defaultRaw(s));
            case 4 -> s.description();
            default -> s.code();
        };
    }

    @Override
    public void setValueAt(Object value, int row, int column) {
        onEdit.accept(setting(row), String.valueOf(value));
    }

    private static String groupName(Setting.Group g) {
        return g == Setting.Group.GPS ? "GPS"
                : g.name().charAt(0) + g.name().substring(1).toLowerCase(Locale.ROOT);
    }
}
