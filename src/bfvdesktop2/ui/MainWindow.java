package bfvdesktop2.ui;

import bfvdesktop2.AppInfo;
import bfvdesktop2.device.FirmwareVersion;
import bfvdesktop2.device.Vario;
import bfvdesktop2.link.UsbPort;
import bfvdesktop2.link.UsbPorts;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.prefs.Preferences;

/** The main window: the connection at the top, then settings, live readings, commands and the log. */
public final class MainWindow extends JFrame implements Vario.Listener {

    private static final String AUTO = "Find BlueFly automatically";
    private static final Integer[] BAUD_RATES = {9600, 19200, 38400, 57600, 115200};
    private static final int DEFAULT_BAUD = 115200;
    private static final int LOWEST_CUSTOM_BAUD = 300;      // the USB chip's range
    private static final int HIGHEST_CUSTOM_BAUD = 3000000;

    private final Preferences prefs;
    private final Vario vario = new Vario(this);

    private final JComboBox<Object> portBox = new JComboBox<>(); // AUTO or a UsbPort
    private final JCheckBox anyPort = new JCheckBox("Advanced");
    private final JComboBox<Integer> baudBox = new JComboBox<>(BAUD_RATES);
    private final JButton connectButton = new JButton("Connect");
    private final JButton flightsButton = new JButton("IGC flights...");
    private final JButton prefsButton = new JButton("Preferences...");
    private final JButton helpButton = new JButton("Help");
    private final JLabel statusLabel = new JLabel();
    private final SettingsPanel settings;
    private final LivePanel live;
    private final CommandsPanel commands = new CommandsPanel(vario);
    private final LogPanel log = new LogPanel(vario);
    private final FlightsDialog flights;
    private final HelpDialog help;
    private final WindowLayout layout;
    private final PreferencesDialog preferences;

    public MainWindow() {
        this(Preferences.userRoot().node("bfvdesktop2"));
    }

    /** @param prefs where to keep the user's choices */
    MainWindow(Preferences prefs) {
        super(AppInfo.NAME + " " + AppInfo.VERSION);
        this.prefs = prefs;
        settings = new SettingsPanel(vario, prefs);
        live = new LivePanel(vario, prefs);
        flights = new FlightsDialog(this, vario, prefs);
        help = new HelpDialog(this);
        setIconImages(AppIcon.images());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        add(topPanel(), BorderLayout.NORTH);

        JPanel right = new JPanel(new BorderLayout());
        right.add(live, BorderLayout.CENTER);
        right.add(commands, BorderLayout.SOUTH);
        right.setMinimumSize(new Dimension(420, 200));
        JSplitPane upper = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, settings, right);
        upper.setResizeWeight(0.5);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, upper, log);
        split.setResizeWeight(0.8);
        add(split, BorderLayout.CENTER);
        layout = new WindowLayout(this, prefs, upper, split);
        layout.restore(new Dimension(1280, 850));
        preferences = new PreferencesDialog(this, prefs, layout);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                layout.save();
                vario.disconnect();
                dispose();
                System.exit(0);
            }
        });
        varioChanged();
    }

    private JPanel topPanel() {
        anyPort.setSelected(prefs.getBoolean("anyPort", false));
        anyPort.setToolTipText("Choose or type any port, such as Bluetooth or a USB serial adapter wired to a TTL vario");
        anyPort.addActionListener(e -> {
            String port = selectedPort();
            prefs.putBoolean("anyPort", anyPort.isSelected());
            fillPorts(port);
        });
        fillPorts(prefs.get("port", ""));
        portBox.addPopupMenuListener(new PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                fillPorts(selectedPort());
            }

            @Override
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
            }

            @Override
            public void popupMenuCanceled(PopupMenuEvent e) {
            }
        });
        fixWidth(portBox, 230);
        fixWidth(baudBox, 100);
        baudBox.setEditable(true);
        baudBox.setSelectedItem(prefs.getInt("baud", DEFAULT_BAUD));
        baudBox.setToolTipText("Choose a rate or type your own");
        connectButton.addActionListener(e -> connectOrDisconnect());
        flightsButton.addActionListener(e -> flights.open());
        prefsButton.addActionListener(e -> showPreferences());
        prefsButton.setToolTipText("See or delete what the app has saved on this computer");
        helpButton.addActionListener(e -> help.setVisible(true));
        helpButton.setToolTipText("How to use the app, and its version");

        JPanel row = SettingsPanel.row(new JLabel("USB port: "), portBox, anyPort, SettingsPanel.gap(),
                new JLabel("Baud: "), baudBox, SettingsPanel.gap(), connectButton,
                SettingsPanel.gap(), statusLabel, Box.createHorizontalGlue(), SettingsPanel.gap(), flightsButton, SettingsPanel.gap(),
                prefsButton, SettingsPanel.gap(), helpButton);
        row.setBorder(BorderFactory.createEmptyBorder(8, 8, 6, 8));
        statusLabel.setIconTextGap(6);
        statusLabel.setMinimumSize(new Dimension(20, 16)); // cut short if there is no room; the tip has it all
        return row;
    }

    private void showPreferences() {
        preferences.open();
    }

    private static void fixWidth(JComboBox<?> box, int width) {
        Dimension size = new Dimension(width, box.getPreferredSize().height);
        box.setPreferredSize(size);
        box.setMaximumSize(size);
    }

    /**
     * Refill the port list and select the named port. In advanced mode it lists
     * every port and keeps a typed one; otherwise only BlueFlys, or else AUTO.
     */
    private void fillPorts(String select) {
        boolean any = anyPort.isSelected();
        portBox.setEditable(any);
        portBox.removeAllItems();
        portBox.addItem(AUTO);
        Object chosen = any && !select.isEmpty() ? select : AUTO;
        for (UsbPort p : UsbPorts.list()) {
            if (any || p.maybeBlueFly()) {
                portBox.addItem(p);
                if (p.name().equalsIgnoreCase(select)) {
                    chosen = p;
                }
            }
        }
        portBox.setSelectedItem(chosen);
    }

    /** The chosen port's name, or "" for AUTO. */
    private String selectedPort() {
        Object item = portBox.isEditable() ? portBox.getEditor().getItem() : portBox.getSelectedItem();
        if (item instanceof UsbPort p) {
            return p.name();
        }
        String text = String.valueOf(item).trim();
        return item == null || text.equals(AUTO) ? "" : text.split("\\s+")[0];
    }

    private void connectOrDisconnect() {
        if (vario.isActive()) {
            if (readyToDisconnect()) {
                vario.disconnect();
            }
            return;
        }
        int baud = parseBaud(String.valueOf(baudBox.getEditor().getItem()));
        if (baud < 0) {
            JOptionPane.showMessageDialog(this, "The baud rate must be a whole number from "
                    + LOWEST_CUSTOM_BAUD + " to " + HIGHEST_CUSTOM_BAUD + ".",
                    "Baud rate", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String port = selectedPort();
        prefs.put("port", port);
        prefs.putInt("baud", baud);
        vario.connect(port.isEmpty() ? null : port, baud);
    }

    /** Offer to save settings the vario would lose without power. False to stay connected. */
    private boolean readyToDisconnect() {
        if (!vario.isConnected() || !vario.isUnsaved()) {
            return true;
        }
        Object[] options = {"Save (restarts the vario)", "Do not save", "Cancel"};
        int choice = JOptionPane.showOptionDialog(this, SettingsPanel.message("The vario is using changed settings "
                        + "that it has not saved. It saves them when it restarts or goes to sleep, but loses them "
                        + "if it loses power first."), "Save settings to the vario?",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (choice == 0) {
            vario.saveNow();
        }
        return choice == 0 || choice == 1;
    }

    /** Returns -1 if the text is not a usable baud rate. */
    static int parseBaud(String text) {
        try {
            int baud = Integer.parseInt(text.trim());
            return baud >= LOWEST_CUSTOM_BAUD && baud <= HIGHEST_CUSTOM_BAUD ? baud : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public void varioChanged() {
        boolean active = vario.isActive();
        connectButton.setText(active ? "Disconnect" : "Connect");
        portBox.setEnabled(!active);
        anyPort.setEnabled(!active);
        baudBox.setEnabled(!active);
        FirmwareVersion version = vario.isConnected() ? vario.version() : null;
        flightsButton.setEnabled(version != null && version.hasIgc());
        flightsButton.setToolTipText(version == null ? "For models that record flights: Bluetooth GPS IGC and TTL GPS IGC"
                : version.hasIgc() ? "List and download the flights stored on the vario"
                : "This model (" + version.modelName() + ") does not record flights");
        showStatus();
        settings.refresh();
        commands.refresh();
        log.refresh();
        flights.varioChanged();
    }

    /** A green light once the vario answers, with a few words beside it. */
    private void showStatus() {
        boolean answered = vario.isConnected() && vario.version() != null;
        String text = vario.status();
        if (text.startsWith("Connected")) {
            text = answered ? "Connected" : "Connecting...";
        }
        statusLabel.setIcon(answered ? StatusLight.ON : StatusLight.OFF);
        statusLabel.setText(text);
        statusLabel.setToolTipText(vario.status());
    }

    @Override
    public void altitudeReceived() {
        live.altitudeReceived();
    }

    @Override
    public void lineReceived(String line) {
        log.received(line);
        flights.accept(line);
    }

    @Override
    public void lineSent(String line) {
        log.sent(line);
    }
}
