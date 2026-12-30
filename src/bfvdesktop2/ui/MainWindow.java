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
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.prefs.Preferences;

/** The main window: the connection at the top, then commands, settings, live readings and the log. */
public final class MainWindow extends JFrame implements Vario.Listener {

    private static final String AUTO = "Find Bluefly automatically";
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
    private final JButton flightsButton = new JButton("IGC flights");
    private final JButton firmwareButton = new JButton("Firmware");
    private final JButton prefsButton = new JButton("Preferences");
    private final JButton helpButton = new JButton("Help");
    private final JLabel statusLabel = new JLabel();
    private final SettingsPanel settings;
    private final LivePanel live;
    private final GpsPanel gps;
    private final JSplitPane upper; // commands and settings | live readings and GPS
    private int dividerBefore = -1; // where it was, if it moved to make room for the GPS panel
    private int dividerMoved;
    private final CommandsPanel commands = new CommandsPanel(vario);
    private final LogPanel log = new LogPanel(vario);
    private final FlightsDialog flights;
    private final FirmwareDialog firmware;
    private final HelpDialog help;
    private final WindowLayout layout;
    private final PreferencesDialog preferences;
    private boolean opening;  // connecting by itself, as the app has just opened
    private boolean answered; // the vario has reported its version

    /** @param prefs where to keep the user's choices */
    public MainWindow(Preferences prefs) {
        super(AppInfo.NAME + " " + AppInfo.VERSION);
        this.prefs = prefs;
        settings = new SettingsPanel(vario, prefs);
        live = new LivePanel(vario, prefs);
        flights = new FlightsDialog(this, vario, prefs);
        firmware = new FirmwareDialog(this, vario, prefs);
        help = new HelpDialog(this);
        setIconImages(AppIcon.images());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        add(topPanel(), BorderLayout.NORTH);

        JPanel left = new JPanel(new BorderLayout(0, 12));
        left.add(commands, BorderLayout.NORTH);
        left.add(settings, BorderLayout.CENTER);
        left.setMinimumSize(new Dimension(420, 200));
        gps = new GpsPanel(vario, this::makeRoomForGps);
        JPanel right = new JPanel(new BorderLayout(12, 0));
        right.add(live, BorderLayout.CENTER);
        right.add(gps, BorderLayout.EAST);
        live.setMinimumSize(new Dimension(350, 200));
        upper = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        upper.setResizeWeight(0.5);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, upper, log);
        split.setResizeWeight(0.8);
        JPanel cards = new JPanel(new BorderLayout());
        cards.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        cards.add(split);
        add(cards, BorderLayout.CENTER);
        layout = new WindowLayout(this, prefs, upper, split);
        layout.restore(new Dimension(1280, 850));
        preferences = new PreferencesDialog(this, prefs, layout);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                connectAgain();
                Updates.opened(MainWindow.this, prefs);
            }

            @Override
            public void windowActivated(WindowEvent e) {
                matchComputer();
            }

            @Override
            public void windowClosing(WindowEvent e) {
                quit();
            }
        });
        // On a Mac, Quit in the menu and Cmd+Q do not close the window first
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
            Desktop.getDesktop().setQuitHandler((e, response) -> {
                if (firmware.mayQuit()) {
                    quit();
                } else {
                    response.cancelQuit();
                }
            });
        }
        varioChanged();
    }

    private void quit() {
        putDividerBack(); // save the layout without the GPS panel
        layout.save();
        vario.disconnect();
        dispose();
        System.exit(0);
    }

    /** Take room from the settings only if the live readings would be too narrow. */
    private void makeRoomForGps() {
        if (!gps.isVisible()) {
            putDividerBack();
            return;
        }
        int widest = upper.getWidth() - upper.getDividerSize();
        int location = Math.max(upper.getLeftComponent().getMinimumSize().width,
                widest - upper.getRightComponent().getMinimumSize().width);
        if (location < upper.getDividerLocation()) {
            dividerBefore = upper.getDividerLocation();
            dividerMoved = location;
            upper.setDividerLocation(location);
        }
    }

    /** Unless the user has moved it since. */
    private void putDividerBack() {
        if (dividerBefore >= 0 && upper.getDividerLocation() == dividerMoved) {
            upper.setDividerLocation(dividerBefore);
        }
        dividerBefore = -1;
    }

    /** The user may have switched the computer between light and dark while in another window. */
    private void matchComputer() {
        if (Theme.saved(prefs) == Theme.MATCH) {
            new Thread(() -> {
                boolean dark = Theme.MATCH.isDark();
                SwingUtilities.invokeLater(() -> {
                    if (Theme.saved(prefs) == Theme.MATCH) {
                        Theme.apply(dark);
                    }
                });
            }, "theme").start();
        }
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
        fixWidth(portBox, 235);
        portBox.setMinimumSize(new Dimension(130, portBox.getMinimumSize().height));
        fixWidth(baudBox, 100);
        baudBox.setEditable(true);
        baudBox.setSelectedItem(prefs.getInt("baud", DEFAULT_BAUD));
        baudBox.setToolTipText("Choose a rate or type your own");
        connectButton.addActionListener(e -> connectOrDisconnect());
        flightsButton.addActionListener(e -> flights.open());
        firmwareButton.addActionListener(e -> {
            opening = false;
            firmware.open();
        });
        firmwareButton.setToolTipText("Update the vario's firmware, or read it and save it");
        prefsButton.addActionListener(e -> preferences.open());
        prefsButton.setToolTipText("See or delete what the app has saved on this computer");
        helpButton.addActionListener(e -> help.setVisible(true));
        helpButton.setToolTipText("How to use the app, and its version");

        Theme.style(connectButton, "primary");
        JPanel row = SettingsPanel.row(new JLabel("USB port  "), portBox, anyPort, SettingsPanel.gap(),
                new JLabel("Baud  "), baudBox, SettingsPanel.gap(), connectButton,
                SettingsPanel.gap(), statusLabel, Box.createHorizontalGlue(), SettingsPanel.gap(), flightsButton, SettingsPanel.gap(),
                firmwareButton, SettingsPanel.gap(),
                prefsButton, SettingsPanel.gap(), helpButton);
        row.setBorder(BorderFactory.createEmptyBorder(11, 14, 11, 14));
        statusLabel.setIconTextGap(8);
        statusLabel.setMinimumSize(new Dimension(105, 18)); // cut short if there is no room; the tip has it all
        JPanel bar = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                g.setColor(Theme.color("card"));
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(Theme.color("line"));
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        bar.add(row);
        return bar;
    }

    private static void fixWidth(JComboBox<?> box, int width) {
        Dimension size = new Dimension(width, box.getPreferredSize().height);
        box.setPreferredSize(size);
        box.setMaximumSize(size);
    }

    /**
     * Refill the port list and select the named port. In advanced mode it lists
     * every port and keeps a typed one; otherwise only Blueflys, or else AUTO.
     */
    private void fillPorts(String select) {
        boolean any = anyPort.isSelected();
        portBox.setEditable(any);
        portBox.removeAllItems();
        portBox.addItem(AUTO);
        Object chosen = any && !select.isEmpty() ? select : AUTO;
        for (UsbPort p : UsbPorts.list()) {
            if (any || p.maybeBluefly()) {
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

    /** Try once to connect as last time. Nothing is saved until a vario has answered. */
    private void connectAgain() {
        int baud = parseBaud(String.valueOf(baudBox.getSelectedItem()));
        if (prefs.get("port", null) != null && baud > 0) {
            opening = true;
            String port = selectedPort();
            vario.connect(port.isEmpty() ? null : port, baud);
        }
    }

    /** If the vario is not there when the app opens, stop looking so that another port can be chosen. */
    private void giveUpOpening() {
        if (opening && vario.isActive() && !vario.isConnected()) {
            opening = false;
            vario.disconnect();
        }
    }

    /** Keep the port and speed that worked, for next time. Once only, as the user may then delete them. */
    private void rememberConnection() {
        boolean before = answered;
        answered = vario.isConnected() && vario.version() != null;
        if (answered && !before) {
            prefs.put("port", vario.port() == null ? "" : vario.port());
            prefs.putInt("baud", vario.baud());
            baudBox.setSelectedItem(vario.baud()); // it differs if the user changed the vario's speed
        }
    }

    private void connectOrDisconnect() {
        opening = false;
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
        if (vario.isConnected()) {
            opening = false;
        } else if (opening && vario.isActive() && !vario.status().equals(Vario.LOOKING)) {
            SwingUtilities.invokeLater(this::giveUpOpening); // the first try failed
        }
        rememberConnection();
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
        firmware.varioChanged();
    }

    /** A green light once the vario answers, with a few words beside it. */
    private void showStatus() {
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
