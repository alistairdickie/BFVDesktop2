package bfvdesktop2.ui;

import bfvdesktop2.AppInfo;
import bfvdesktop2.device.FirmwareVersion;
import bfvdesktop2.device.Vario;
import bfvdesktop2.firmware.FirmwareFiles;
import bfvdesktop2.firmware.FirmwareImage;
import bfvdesktop2.firmware.FirmwareSession;
import bfvdesktop2.link.UsbPort;
import bfvdesktop2.link.UsbPorts;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRadioButton;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.filechooser.FileSystemView;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

/**
 * Updates a vario's firmware over USB, or saves a copy of it. For either, the
 * vario must be in firmware mode, which it can only enter as it starts.
 */
final class FirmwareDialog extends JDialog {

    static final String FOLDER_KEY = "firmwareFolder";
    private static final int DEFAULT_BAUD = 115200;
    private static final int BUTTON_BAUD = 38400; // the Button's default
    private static final int START_MS = 2500; // the bootloader waits 1 s before it starts the firmware
    private static final String TITLE = "Firmware";

    private enum State { OFF, WAITING, READY, WORKING }

    /** A choice in the firmware list: from the list, or if path is not null, a file the user opened. */
    private record Choice(FirmwareFiles.Entry entry, Path path) {
        String name() {
            return path == null ? entry.name() : path.getFileName().toString();
        }

        FirmwareVersion version() {
            return FirmwareVersion.fromFileName(name());
        }
    }

    private final Vario vario;
    private final Preferences prefs;
    private FirmwareFiles files; // for the folder in use
    private List<FirmwareFiles.Entry> entries = List.of();
    private boolean asking; // GitHub, for its list
    private Choice opened;

    private final JLabel varioLabel = new JLabel();
    private final JComboBox<UsbPort> portBox = new JComboBox<>();
    private final JButton mode = new JButton();
    private final JComboBox<Choice> firmwareBox = new JComboBox<>();
    private final JCheckBox allModels = new JCheckBox("Show firmware for other models");
    private final JButton open = new JButton("Open file...");
    private final JRadioButton online = new JRadioButton("BFVDesktop2 GitHub repository");
    private final JRadioButton local = new JRadioButton("Local folder");
    private final JLabel source = Theme.style(new JLabel(" "), "muted");
    private final JLabel folderLabel = new JLabel(" ");
    private final JButton change = new JButton("Change folder...");
    private final JButton update = new JButton("Update vario...");
    private final JButton copy = new JButton("Read firmware from vario and save locally...");
    private final JButton history = new JButton("Version history");
    private final JButton close = new JButton("Close");
    private final JLabel status = new JLabel(" ");
    private final JLabel detail = Theme.style(new JLabel(" "), "muted");
    private final JProgressBar bar = new JProgressBar();

    private State state = State.OFF;
    private FirmwareSession session;
    private FirmwareVersion version;  // of the vario this window is for, or null if not known
    private FirmwareVersion expected; // what was just written, until the vario reports a version
    private boolean reconnect;
    private String oldPort;
    private int baud = DEFAULT_BAUD;

    FirmwareDialog(JFrame owner, Vario vario, Preferences prefs) {
        super(owner, TITLE, true); // modal, so that nothing else can use the port
        this.vario = vario;
        this.prefs = prefs;
        mode.addActionListener(e -> {
            if (state == State.OFF) {
                startMode();
            } else {
                session.close();
            }
        });
        portBox.setPrototypeDisplayValue(new UsbPort("COM100", "Serial port (0000:0000)", -1, -1, false));
        firmwareBox.setRenderer(new ChoiceRenderer());
        firmwareBox.setMinimumSize(new Dimension(200, firmwareBox.getMinimumSize().height)); // not wider than the window
        firmwareBox.addActionListener(e -> buttons());
        allModels.addActionListener(e -> fillFirmware());
        open.addActionListener(e -> openFile());
        ButtonGroup sources = new ButtonGroup();
        sources.add(online);
        sources.add(local);
        online.addActionListener(e -> readOnline());
        local.addActionListener(e -> readLocal());
        change.addActionListener(e -> changeFolder());
        online.setToolTipText("List the firmware published on GitHub. What you use is downloaded into your firmware folder");
        local.setToolTipText("List the .hex files in your firmware folder. Needs no internet");
        open.setToolTipText("Choose a .hex file. Starts in your firmware folder");
        change.setToolTipText("Choose where firmware is listed from, downloaded to and saved");
        copy.setToolTipText("<html>Reads the firmware and settings now on the vario and saves them as a .hex file in your"
                + " firmware folder.<br>You can write that file back later. Nothing on the vario changes."
                + "<br>Start firmware mode first.");
        folderLabel.setMinimumSize(new Dimension(100, folderLabel.getMinimumSize().height)); // shortened if too long
        update.addActionListener(e -> updateVario());
        copy.addActionListener(e -> saveCopy());
        history.addActionListener(e -> showHistory());
        history.setToolTipText("See what changed in each firmware version. Opens GitHub in your web browser");
        close.addActionListener(e -> closeWindow());
        Theme.style(update, "primary");
        Theme.style(status, "heading");

        JPanel all = new JPanel();
        all.setLayout(new BoxLayout(all, BoxLayout.Y_AXIS));
        all.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        add(all, SettingsPanel.row(Theme.style(new JLabel("Vario"), "heading"), SettingsPanel.gap(), varioLabel,
                Box.createHorizontalGlue()), 8);
        add(all, SettingsPanel.row(new JLabel("USB port  "), portBox, SettingsPanel.gap(), mode), 20);
        add(all, SettingsPanel.row(Theme.style(new JLabel("Firmware to write"), "heading"),
                Box.createHorizontalGlue()), 8);
        add(all, SettingsPanel.row(new JLabel("List from  "), online, SettingsPanel.gap(), local, SettingsPanel.gap(),
                Box.createHorizontalGlue(), source), 6);
        add(all, SettingsPanel.row(firmwareBox, SettingsPanel.gap(), open), 6);
        add(all, SettingsPanel.row(allModels, Box.createHorizontalGlue()), 6);
        add(all, SettingsPanel.row(new JLabel("Firmware folder  "), folderLabel, SettingsPanel.gap(),
                Box.createHorizontalGlue(), change), 20);
        add(all, SettingsPanel.row(update, SettingsPanel.gap(), copy, Box.createHorizontalGlue()), 20);
        add(all, SettingsPanel.row(status, Box.createHorizontalGlue()), 4);
        detail.setVerticalAlignment(JLabel.TOP);
        detail.setPreferredSize(new Dimension(600, 3 * detail.getPreferredSize().height));
        add(all, detail, 8);
        add(all, bar, 0);
        JPanel top = new JPanel(new BorderLayout());
        top.add(all, BorderLayout.NORTH);
        JPanel bottom = SettingsPanel.row(history, Box.createHorizontalGlue(), close);
        bottom.setBorder(BorderFactory.createEmptyBorder(0, 16, 16, 16));
        top.add(bottom, BorderLayout.SOUTH);
        setContentPane(top);

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closeWindow();
            }
        });
        setSize(740, 540);
        setMinimumSize(new Dimension(660, 540));
    }

    private static void add(JPanel all, JComponent row, int below) {
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        all.add(row);
        all.add(Box.createVerticalStrut(below));
    }

    /** Show the window. If a vario is connected, offer to restart it in firmware mode. */
    void open() {
        prepare();
        setLocationRelativeTo(getOwner());
        if (vario.isConnected() && obstacle() == null) {
            SwingUtilities.invokeLater(this::startMode); // once the window shows
        }
        setVisible(true); // returns when it is closed
    }

    void prepare() {
        version = vario.isConnected() ? vario.version() : null;
        expected = null;
        opened = null;
        reconnect = false;
        baud = DEFAULT_BAUD;
        fillPorts();
        useFolder();
        bar.setValue(0);
        if (obstacle() != null) {
            say("Firmware mode is not possible with this connection", obstacle());
        } else {
            say("Not in firmware mode", "Start firmware mode to update the vario, or to read its firmware and save it.");
        }
        setState(State.OFF);
        if (Updates.allowed(prefs)) {
            online.setSelected(true);
            readOnline();
        }
    }

    /** The connection changed. After an update, this is how the new version is seen. */
    void varioChanged() {
        if (isVisible() && state == State.OFF && vario.isConnected() && vario.version() != null) {
            version = vario.version();
            if (expected != null) {
                say(version.equals(expected) ? "Updated" : "The vario reports a different version than the file",
                        "The vario now has firmware " + version + ".");
                expected = null;
            }
            fillFirmware();
        }
    }

    // Firmware mode

    /** Why the connected vario cannot enter firmware mode, or null. */
    private String obstacle() {
        FirmwareVersion v = vario.isConnected() ? vario.version() : null;
        if (v != null && !v.supported()) {
            return "This works only for hardware v22 to v26. Yours is " + v + ".";
        } else if (vario.isConnected() && vario.connectedTo().bluetooth()) {
            return "It does not work over Bluetooth. Disconnect, and connect the vario with a USB cable.";
        } else if (v != null && v.isTtlGps() && v.hasIgc() && vario.isOnUart1()) {
            return "It does not work through the TTL pins. Disconnect, and use the vario's own USB socket.";
        }
        return null;
    }

    private void startMode() {
        if (obstacle() != null) {
            say("Firmware mode is not possible with this connection", obstacle());
            return;
        }
        if (vario.isConnected() && !askRestart()) {
            return;
        }
        boolean on = vario.isConnected(); // it may have been unplugged meanwhile
        UsbPort port = on ? vario.connectedTo() : (UsbPort) portBox.getSelectedItem();
        if (port == null) {
            fillPorts();
            say("No USB port found", "Plug in the vario, then try again.");
            return;
        }
        if (vario.isActive()) {
            reconnect = true;
            oldPort = vario.port();
            baud = vario.baud();
        }
        vario.disconnect(); // frees the port
        setState(State.WAITING);
        if (on) {
            say("Restarting the vario...", version != null && version.isTtlGps() && !version.hasIgc()
                    ? "If nothing happens, check that you are connected to the UART3 pads. The TTL pins cannot be used."
                    : "If nothing happens, turn it off and on.");
        } else {
            say("Turn the vario on now", "If it is already on, turn it off and on. Leave the USB cable in.");
        }
        SessionListener listener = new SessionListener();
        session = new FirmwareSession(port.name(), baud, on, listener);
        listener.owner = session;
        session.start();
    }

    private boolean askRestart() {
        Object[] options = {"Restart in firmware mode", "Cancel"};
        return JOptionPane.showOptionDialog(this, SettingsPanel.message("The vario must restart to enter firmware mode. "
                        + "You can then update its firmware, or read it and save it.\n\nNothing on the vario changes until "
                        + "you choose to update. Closing the Firmware window starts it normally again."),
                "Restart the vario?", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options,
                options[0]) == 0;
    }

    private void ended(FirmwareSession.End how, String problem) {
        session = null;
        bar.setValue(how == FirmwareSession.End.UPDATED ? 100 : 0);
        setState(State.OFF);
        switch (how) {
            case UPDATED -> {
                say("Updated. The vario is starting...", "Its settings are back to their defaults.");
                if (!reconnect) {
                    reconnect = true;
                    oldPort = ((UsbPort) portBox.getSelectedItem()).name();
                }
                baud = expected != null && expected.model() == 8 ? BUTTON_BAUD : DEFAULT_BAUD; // one of the settings
            }
            case INCOMPLETE -> {
                say("The update did not finish", problem + " The vario should still be waiting: start firmware mode "
                        + "and update again.");
                reconnect = false; // there is no firmware to talk to
            }
            case FAILED -> say("Firmware mode ended", problem);
            case CLOSED -> say("Not in firmware mode", "The vario starts by itself.");
        }
        expected = how == FirmwareSession.End.UPDATED ? expected : null;
        if (reconnect) {
            Timer timer = new Timer(START_MS, e -> {
                if (reconnect && state == State.OFF && !vario.isActive()) {
                    reconnect = false;
                    vario.connect(oldPort, baud);
                }
            });
            timer.setRepeats(false);
            timer.start();
        }
    }

    /** False, with a message, while the vario's firmware is being read or written. */
    boolean mayQuit() {
        if (state == State.WORKING) {
            JOptionPane.showMessageDialog(this, "Wait until the vario is done. Leave it on and connected.", TITLE,
                    JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        return true;
    }

    private void closeWindow() {
        if (!mayQuit()) {
            return;
        }
        if (session != null) {
            session.close(); // ended() then connects as before
        }
        setVisible(false);
    }

    private void showHistory() {
        String address = version != null && version.hardware() == 26 ? AppInfo.BUTTON_HISTORY_URL
                : AppInfo.FIRMWARE_HISTORY_URL;
        try {
            Desktop.getDesktop().browse(URI.create(address));
        } catch (IOException | UnsupportedOperationException e) {
            JOptionPane.showMessageDialog(this, SettingsPanel.message("Cannot open the web browser. The page is at "
                    + address), TITLE, JOptionPane.WARNING_MESSAGE);
        }
    }

    // The two jobs

    private void updateVario() {
        Choice choice = (Choice) firmwareBox.getSelectedItem();
        if (choice == null || !confirm(choice)) {
            return;
        }
        if (state != State.READY) {
            return; // it left firmware mode while the question was open
        }
        FirmwareSession target = session;
        setState(State.WORKING);
        say("Getting the firmware...", choice.name());
        background(() -> FirmwareImage.read(choice.path() != null ? choice.path() : files.fetch(choice.entry())), image -> {
            if (session == target) {
                expected = choice.version();
                say("Writing the firmware", "Leave the vario on and connected.");
                target.update(image);
            }
        }, problem -> {
            if (session == target) {
                setState(State.READY);
                say("Cannot use " + choice.name(), problem + " Nothing was written.");
            }
        });
    }

    private boolean confirm(Choice choice) {
        FirmwareVersion v = choice.version();
        String warning = "";
        if (v == null) {
            warning = "The file's name does not say which vario it is for. Use it only if you are sure.\n\n";
        } else if (version == null) {
            warning = "Make sure your vario is a " + v.modelName() + " with hardware v" + v.hardware()
                    + ". The app cannot tell.\n\n";
        } else if (!v.fits(version)) {
            warning = "THIS FIRMWARE IS FOR ANOTHER VARIO. Yours is " + version + ". With the wrong firmware it "
                    + "may not work.\n\n";
        }
        String flights = version != null && version.hasIgc() || v != null && v.hasIgc()
                ? "\n\nDownload your flights first, and format the memory after the update. New flights may otherwise "
                        + "overwrite old ones." : "";
        Object[] options = {"Update", "Cancel"};
        return JOptionPane.showOptionDialog(this, SettingsPanel.message(warning + "Write " + choice.name()
                        + " to the vario?\n\nThe vario's settings go back to their defaults, unless this is a saved copy, "
                        + "which has its own." + flights), "Update the vario?", JOptionPane.DEFAULT_OPTION,
                warning.isEmpty() ? JOptionPane.QUESTION_MESSAGE : JOptionPane.WARNING_MESSAGE, null, options,
                options[1]) == 0;
    }

    private void saveCopy() {
        String about = version == null ? "" : " " + version.hardware() + "." + version.revision() + "." + version.minor();
        JFileChooser c = chooser();
        c.setSelectedFile(new File(c.getCurrentDirectory(), "Bluefly" + about + " copy " + LocalDate.now() + ".hex"));
        if (c.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path file = c.getSelectedFile().toPath();
        if (!file.toString().endsWith(".hex")) {
            file = Path.of(file + ".hex");
        }
        if (Files.exists(file) && JOptionPane.showConfirmDialog(this, "Replace " + file.getFileName() + "?", TITLE,
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        if (state == State.READY) { // still
            setState(State.WORKING);
            say("Reading the firmware", "Leave the vario on and connected.");
            session.copyTo(file);
        }
    }

    // The lists

    private void fillPorts() {
        // Not Bluetooth: it connects long after the bootloader has stopped listening.
        UsbPort[] ports = UsbPorts.list().stream().filter(p -> !p.bluetooth()).toArray(UsbPort[]::new);
        portBox.setModel(new DefaultComboBoxModel<>(ports)); // Blueflys come first
        if (vario.isConnected() && !vario.connectedTo().bluetooth()) {
            portBox.setSelectedItem(vario.connectedTo());
        }
    }

    /** List what fits the vario, newest first. The choice is kept if it is still there. */
    private void fillFirmware() {
        Choice old = (Choice) firmwareBox.getSelectedItem();
        List<Choice> choices = new ArrayList<>();
        for (FirmwareFiles.Entry entry : entries) {
            Choice choice = new Choice(entry, null);
            FirmwareVersion v = choice.version();
            if (version == null || allModels.isSelected() || v != null && v.fits(version)) {
                choices.add(choice);
            }
        }
        choices.sort(Comparator.comparingInt((Choice c) -> c.version() == null ? 0 : -c.version().minor() % 100)
                .thenComparing(Choice::name));
        if (opened != null) {
            choices.add(0, opened);
        }
        firmwareBox.setModel(new DefaultComboBoxModel<>(choices.toArray(new Choice[0])));
        Choice same = choices.stream().filter(c -> old != null && c.name().equals(old.name())).findFirst().orElse(null);
        // With an unknown vario or every model listed, the user must choose
        boolean choose = version == null || allModels.isSelected();
        firmwareBox.setSelectedItem(same != null ? same : choose || choices.isEmpty() ? null : choices.get(0));
        allModels.setEnabled(version != null);
        buttons();
    }

    private void readOnline() {
        asking = true;
        source.setText("Asking GitHub...");
        source.setToolTipText(null);
        buttons();
        background(files::online, list -> {
            asking = false;
            if (online.isSelected()) { // still
                entries = list;
                source.setText(list.isEmpty() ? "GitHub has no firmware yet" : "");
                fillFirmware();
            }
            buttons();
        }, problem -> {
            asking = false;
            if (online.isSelected()) {
                readLocal();
                source.setText("Could not get the list from GitHub");
                source.setToolTipText(problem);
            }
            buttons();
        });
    }

    private void readLocal() {
        local.setSelected(true);
        entries = files.local();
        source.setText(entries.isEmpty() ? "No firmware in your folder yet" : "");
        source.setToolTipText(null);
        fillFirmware();
    }

    /** List the local folder, which may have changed. */
    private void useFolder() {
        files = new FirmwareFiles(folder());
        folderLabel.setText(folder().toString());
        folderLabel.setToolTipText(folder().toString());
        readLocal();
    }

    private void changeFolder() {
        JFileChooser c = new JFileChooser(existingFolder());
        c.setDialogTitle("Choose the firmware folder");
        c.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (c.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            prefs.put(FOLDER_KEY, c.getSelectedFile().getPath());
            useFolder();
        }
    }

    private void openFile() {
        JFileChooser c = chooser();
        if (c.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            opened = new Choice(null, c.getSelectedFile().toPath());
            fillFirmware();
            firmwareBox.setSelectedItem(opened);
        }
    }

    private JFileChooser chooser() {
        JFileChooser c = new JFileChooser(existingFolder());
        c.setFileFilter(new FileNameExtensionFilter("Firmware (*.hex)", "hex"));
        return c;
    }

    /** The firmware folder, created if needed, as a file chooser cannot start in one that does not exist. */
    private File existingFolder() {
        try {
            Files.createDirectories(folder());
        } catch (IOException e) {
            return null; // e.g. on a drive that is not plugged in: start in the usual place
        }
        return folder().toFile();
    }

    /** Where firmware is listed from, downloaded to and saved. */
    private Path folder() {
        String chosen = prefs.get(FOLDER_KEY, "");
        if (!chosen.isEmpty()) {
            return Path.of(chosen);
        }
        Path project = Path.of("firmware updates").toAbsolutePath();
        return Files.isDirectory(project) ? project // when run from the source code
                : FileSystemView.getFileSystemView().getDefaultDirectory().toPath()
                        .resolve(Path.of(AppInfo.NAME, "firmware updates"));
    }

    private static <T> void background(Callable<T> work, Consumer<T> done, Consumer<String> failed) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                T result;
                try {
                    result = get();
                } catch (InterruptedException | ExecutionException e) {
                    Throwable cause = e.getCause();
                    failed.accept(cause instanceof IOException && cause.getMessage() != null
                            && cause.getMessage().endsWith(".") ? cause.getMessage() : "No answer from GitHub, or the file "
                            + "cannot be read (" + cause + ").");
                    return;
                }
                done.accept(result);
            }
        }.execute();
    }

    // What is shown

    private void say(String text, String more) {
        status.setText(text);
        detail.setText("<html>" + more.replace("&", "&amp;").replace("<", "&lt;")); // so that it wraps
    }

    private void setState(State now) {
        state = now;
        bar.setIndeterminate(now == State.WAITING);
        buttons();
    }

    private void buttons() {
        boolean idle = state != State.WORKING;
        varioLabel.setText(version == null ? "Version not known. Connect in the main window first to see it" : version.toString());
        mode.setText(state == State.WAITING ? "Cancel" : state == State.OFF ? "Start firmware mode" : "Leave firmware mode");
        mode.setEnabled(idle);
        portBox.setEnabled(state == State.OFF);
        firmwareBox.setEnabled(idle);
        allModels.setEnabled(idle && version != null);
        open.setEnabled(idle);
        online.setEnabled(idle && !asking);
        local.setEnabled(idle);
        change.setEnabled(idle);
        update.setEnabled(state == State.READY && firmwareBox.getSelectedItem() != null);
        copy.setEnabled(state == State.READY);
        close.setEnabled(idle);
    }

    private final class ChoiceRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
                                                      boolean focus) {
            String text = entries.isEmpty() ? "No list yet" : "Choose the firmware for your model";
            if (value instanceof Choice choice) {
                FirmwareVersion v = choice.version();
                text = choice.name() + (v == null ? "" : "   " + v.modelName() + ", hardware v" + v.hardware()
                        + (v.equals(version) ? ", same version as on the vario" : ""));
            }
            return super.getListCellRendererComponent(list, text, index, selected, focus);
        }
    }

    /** Passes session events to the Swing thread, and drops any from an old session. */
    private final class SessionListener implements FirmwareSession.Listener {
        private FirmwareSession owner; // set before the session starts
        private boolean copied;

        @Override
        public void ready() {
            onSwing(() -> {
                setState(State.READY);
                if (!copied) { // else leave the message that says where it is
                    say("In firmware mode", "Choose the firmware and update the vario, or read and save what it has.");
                }
                copied = false;
            });
        }

        @Override
        public void progress(String doing, int percent) {
            onSwing(() -> {
                status.setText(doing);
                bar.setValue(percent);
            });
        }

        @Override
        public void copied(Path file) {
            onSwing(() -> {
                copied = true;
                bar.setValue(100);
                say("Saved the vario's firmware and settings", file.toString());
                if (local.isSelected()) {
                    readLocal(); // to show it
                }
            });
        }

        @Override
        public void ended(FirmwareSession.End how, String problem) {
            onSwing(() -> FirmwareDialog.this.ended(how, problem));
        }

        private void onSwing(Runnable work) {
            SwingUtilities.invokeLater(() -> {
                if (owner == session) {
                    work.run();
                }
            });
        }
    }
}
