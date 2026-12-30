package bfvdesktop2.device;

import bfvdesktop2.link.SerialLink;
import bfvdesktop2.link.UsbPort;

import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;

/**
 * The connected vario: its version, settings and live readings, and
 * everything sent to it.
 *
 * The vario does not acknowledge a changed setting. So after sending, this
 * asks for all the settings again ("$BST*") and compares. A setting that reads
 * back differently is sent again before it is reported as not accepted.
 *
 * Use from the Swing event thread. Listener calls are made on it too.
 */
public final class Vario {

    /** The status until the first try to connect succeeds or fails. */
    public static final String LOOKING = "Looking for the vario...";

    private static final String GET_SETTINGS = "$BST*";
    /**
     * A silent sound of 20 ms. The vario takes commands while it beeps, buzzes or
     * plays the sink tone, but does not answer $BST* until the sound stops, which
     * may be never. Playing another sound interrupts it, and then it answers.
     */
    private static final String INTERRUPT_SOUND = "$BSD 0 20*";
    private static final int MAX_RESENDS = 2;
    private static final String VOLUME = "BVL";
    private static final double OUTPUT_STEP = 0.02; // seconds for each 1 of outputFrequency
    private static final int ASK_EVERY_MS = 1500;
    private static final int MAX_ASKS = 4;
    /** What arrives just after a port opens can be damaged, so do not ask at once. */
    private static final int SETTLE_MS = 300;
    /** The vario's command buffer holds only 84 characters, so commands are spaced out. */
    private static final int SEND_EVERY_MS = 100;
    private static final String UART1_BAUD = "BRB";

    public interface Listener {
        /** The status text, version or settings changed. */
        void varioChanged();

        /** There is a new altitude in live(). */
        void altitudeReceived();

        void lineReceived(String line);

        void lineSent(String line);
    }

    private final Listener listener;
    private final Timer askTimer = new Timer(ASK_EVERY_MS, e -> ask());
    private final Timer sendTimer = new Timer(SEND_EVERY_MS, e -> sendNext());
    private final Deque<String> outgoing = new ArrayDeque<>();
    /** Changed settings not yet confirmed: code to the raw value sent. */
    private final Map<String, String> unconfirmed = new HashMap<>();
    /** Settings that did not read back as sent, even when sent again: code to the raw value sent. */
    private final Map<String, String> failed = new HashMap<>();

    private SerialLink link; // null when the user has disconnected
    private boolean connected;
    private UsbPort connectedTo; // null when not connected
    private boolean bluetooth;
    private boolean adapter; // connected through some other USB serial adapter, to the TTL pins
    private boolean receiving; // something has arrived since connecting
    private String port;
    private int baud;
    private int newBaud;     // speed to change to once everything is sent, or 0
    private boolean asking;
    private boolean askAfterSending;
    private int asks;
    private int resends;
    private boolean unsaved;
    private String status = "Not connected";
    private String keysLine;
    private FirmwareVersion version;
    private SettingsReport settings;
    private LiveData live = new LiveData();
    private GpsData gps = new GpsData();

    public Vario(Listener listener) {
        this.listener = listener;
    }

    /** @param port port name, or null to find the Bluefly by its USB ID */
    public void connect(String port, int baud) {
        disconnect();
        this.port = port;
        this.baud = baud;
        status = LOOKING;
        LinkListener linkListener = new LinkListener();
        link = new SerialLink(port, baud, linkListener);
        linkListener.owner = link;
        link.start();
        listener.varioChanged();
    }

    /** For tests: use a link that is already open. */
    void attach(SerialLink open) {
        link = open;
        connected = true;
    }

    public void disconnect() {
        SerialLink old = link;
        link = null;
        if (old != null) {
            old.stop();
        }
        connected = false;
        connectedTo = null;
        unsaved = false;
        status = "Not connected";
        forget();
        listener.varioChanged();
    }

    /** Ask the vario to report its settings. */
    public void readSettings() {
        if (connected) {
            asking = true;
            asks = 0;
            ask();
            askTimer.setInitialDelay(ASK_EVERY_MS);
            askTimer.restart();
        }
    }

    void readSettingsSoon() {
        asking = true;
        asks = 0;
        askTimer.setInitialDelay(SETTLE_MS);
        askTimer.restart();
    }

    /** Send new raw values, by code. They take effect at once, but see isUnsaved(). */
    public void change(Map<String, String> values) {
        if (!connected || values.isEmpty()) {
            return;
        }
        values.forEach((code, raw) -> {
            if (!code.equals(UART1_BAUD)) {
                changeOne(code, raw);
            }
        });
        String brg = values.get(UART1_BAUD); // last, as it can change the speed of this connection
        if (brg != null) {
            changeOne(UART1_BAUD, brg);
            if (isOnUart1()) {
                newBaud = Setting.baud(Integer.parseInt(brg));
            }
        }
        resends = 0;
        askAfterSending = true;
        status = "Sending " + (values.size() == 1 ? "1 setting" : values.size() + " settings") + "...";
        listener.varioChanged();
    }

    private void changeOne(String code, String raw) {
        unconfirmed.put(code, raw);
        failed.remove(code);
        unsaved = true;
        queue(setCommand(code, raw));
    }

    /** Send a command. readBack asks for the settings afterwards. */
    public void command(String line, boolean readBack) {
        if (connected) {
            queue(line);
            askAfterSending |= readBack;
        }
    }

    /** The volume commands change a setting, which is then not yet saved. */
    public void volume(String line) {
        unsaved |= connected;
        unconfirmed.remove(VOLUME); // this replaces it
        failed.remove(VOLUME);
        command(line, true);
        listener.varioChanged();
    }

    /** Make the vario keep its settings. It only does so when it restarts or sleeps. */
    public void save() {
        if (connected) {
            status = "Saving: the vario is restarting...";
            queue("$" + Command.RESTART + "*");
            listener.varioChanged();
        }
    }

    /** Send at once, before the port closes. */
    public void saveNow() {
        if (connected) {
            outgoing.clear();
            sendTimer.stop();
            link.sendLine("$" + Command.RESTART + "*");
        }
    }

    /** Send bytes exactly as given. */
    public void sendRaw(byte[] bytes) {
        if (connected) {
            link.sendBytes(bytes);
        }
    }

    /** True from connect() to disconnect(), including while searching. */
    public boolean isActive() {
        return link != null;
    }

    public boolean isConnected() {
        return connected;
    }

    /** True if settings are in use on the vario that it would lose without power. */
    public boolean isUnsaved() {
        return unsaved;
    }

    /**
     * True if this connection uses UART1, so that setting its speed changes it.
     * On TTL models UART1 is the TTL pins, and their own USB socket is separate.
     */
    public boolean isOnUart1() {
        return version != null && !bluetooth && (adapter || !version.isTtlGps());
    }

    /** True while waiting for the vario to report its version and settings. */
    boolean isAsking() {
        return asking;
    }

    /** The raw value sent but not yet confirmed, or null. */
    public String unconfirmed(String code) {
        return unconfirmed.get(code);
    }

    public boolean hasFailed(String code) {
        return failed.containsKey(code);
    }

    public String status() {
        return status;
    }

    /** The port asked for, or null to find the Bluefly by its USB ID. */
    public String port() {
        return port;
    }

    /** The port in use, or null when not connected. */
    public UsbPort connectedTo() {
        return connectedTo;
    }

    public int baud() {
        return baud;
    }

    /** Null until the vario has reported it. */
    public FirmwareVersion version() {
        return version;
    }

    /** Null until the vario has reported them. */
    public SettingsReport settings() {
        return settings;
    }

    public LiveData live() {
        return live;
    }

    public GpsData gps() {
        return gps;
    }

    /** The time to give to gps(). */
    public static long now() {
        return System.nanoTime() / 1_000_000;
    }

    /** Seconds between live readings, as set on the vario. */
    public double interval() {
        int setting = settings == null ? 0 : settings.raw("BOF");
        return setting > 0 ? setting * OUTPUT_STEP : LiveData.DEFAULT_INTERVAL;
    }

    private void forget() {
        askTimer.stop();
        sendTimer.stop();
        outgoing.clear();
        unconfirmed.clear();
        failed.clear();
        newBaud = 0;
        resends = 0;
        asking = false;
        askAfterSending = false;
        version = null;
        settings = null;
        keysLine = null;
        live = new LiveData();
        gps = new GpsData();
    }

    private void queue(String line) {
        outgoing.add(line);
        if (!sendTimer.isRunning()) {
            sendTimer.setInitialDelay(0);
            sendTimer.start();
        }
    }

    private void sendNext() {
        String line = outgoing.poll();
        if (line != null) {
            send(line);
            return;
        }
        sendTimer.stop();
        if (newBaud != 0) {
            changeSpeed();
        } else if (askAfterSending) {
            askAfterSending = false;
            readSettings();
        }
    }

    /** The vario now talks at a new speed, so open the port again to match. */
    private void changeSpeed() {
        int next = newBaud;
        boolean keepUnsaved = unsaved;
        connect(port, next);
        unsaved = keepUnsaved;
        listener.varioChanged();
    }

    private void send(String line) {
        if (link.sendLine(line)) {
            listener.lineSent(line);
        }
    }

    private void ask() {
        if (!asking || !connected) {
            askTimer.stop();
            return;
        }
        if (asks == MAX_ASKS) {
            askTimer.stop();
            asking = false;
            // no answer does not mean they were refused, so they stay unconfirmed
            status = !unconfirmed.isEmpty() ? "Sent, but the vario has not reported its settings. Try Read again"
                    : settings != null ? "The vario has stopped answering"
                    : receiving ? "Receiving at " + baud + " baud, but no Bluefly settings yet. If the live readings "
                    + "work, wait: TTL GPS models ignore commands for 60 seconds after turning on"
                    : "The port is open but no Bluefly is answering at " + baud
                    + " baud. Check that it is turned on, and the baud rate.";
            listener.varioChanged();
            return;
        }
        asks++;
        send(GET_SETTINGS);
        send(INTERRUPT_SOUND);
    }

    private void handleLink(SerialLink.State state, UsbPort found, String detail) {
        status = detail;
        connected = state == SerialLink.State.CONNECTED;
        connectedTo = connected ? found : null;
        bluetooth = connected && found.bluetooth();
        adapter = connected && !bluetooth && !found.maybeBluefly();
        receiving = false;
        forget();
        if (connected) {
            readSettingsSoon();
        }
        listener.varioChanged();
    }

    void handleLine(String line) {
        listener.lineReceived(line);
        receiving = true;
        if (line.startsWith("BFV ")) {
            FirmwareVersion v = FirmwareVersion.parse(line);
            if (v != null) {
                version = v;
                listener.varioChanged();
            }
        } else if (line.startsWith("BST ")) {
            keysLine = line;
        } else if (line.startsWith("SET ") && keysLine != null) {
            SettingsReport report = SettingsReport.parse(keysLine, line);
            keysLine = null;
            if (report != null) {
                handleSettings(report);
            }
        } else if (line.startsWith("U1RX enabled")) {
            if (settings == null) {
                readSettings(); // a TTL GPS model now accepts commands
            }
        } else if (line.startsWith("Bluefly Power On")) {
            unsaved = false; // it restarted, so what it reports next is what it saved
            unconfirmed.clear();
            failed.clear();
            listener.varioChanged();
        } else {
            gps.accept(line, now());
            double qnh = settings != null && settings.raw("BQH") > 0
                    ? settings.raw("BQH") + 80000 : LiveData.STANDARD_QNH;
            double noise = settings != null && settings.raw("BFK") > 0
                    ? settings.raw("BFK") / 1000.0 : LiveData.DEFAULT_NOISE;
            live.configure(qnh, interval(), noise);
            if (live.accept(line)) {
                listener.altitudeReceived();
            }
        }
    }

    private void handleSettings(SettingsReport report) {
        settings = report;
        boolean waiting = !unconfirmed.isEmpty();
        unconfirmed.entrySet().removeIf(e -> e.getValue().equals(report.values().get(e.getKey())));
        failed.entrySet().removeIf(e -> e.getValue().equals(report.values().get(e.getKey())));
        if (version == null && asking) {
            listener.varioChanged(); // the version line before these was lost, so let askTimer ask again
            return;
        }
        if (outgoing.isEmpty() && !askAfterSending) { // otherwise it may not have had every change yet
            asking = false;
            askTimer.stop();
            if (unconfirmed.isEmpty()) {
                status = !failed.isEmpty() ? notAccepted()
                        : waiting ? "Changed, and confirmed by the vario" : connectedStatus(report);
            } else if (resends < MAX_RESENDS) {
                resend();
            } else {
                failed.putAll(unconfirmed);
                unconfirmed.clear();
                status = notAccepted();
            }
        }
        listener.varioChanged();
    }

    /** The changes were lost on the way, or this report was made before they arrived. */
    private void resend() {
        resends++;
        unconfirmed.forEach((code, raw) -> queue(setCommand(code, raw)));
        askAfterSending = true;
        status = "Sending again: " + String.join(", ", new TreeSet<>(unconfirmed.keySet()));
    }

    private String notAccepted() {
        return "The vario did not accept: " + String.join(", ", new TreeSet<>(failed.keySet()));
    }

    private static String setCommand(String code, String raw) {
        return "$" + code + " " + raw + "*";
    }

    private String connectedStatus(SettingsReport report) {
        return version == null || version.supported()
                ? "Connected. " + report.values().size() + " settings read"
                : "Connected, but this app supports firmware v22 to v26 only";
    }

    /** Passes link events to the Swing thread, and drops any from an old connection. */
    private final class LinkListener implements SerialLink.Listener {
        private SerialLink owner; // set before the link starts

        @Override
        public void linkChanged(SerialLink.State state, UsbPort port, String detail) {
            onSwing(() -> handleLink(state, port, detail));
        }

        @Override
        public void lineReceived(String line) {
            onSwing(() -> handleLine(line));
        }

        private void onSwing(Runnable work) {
            SwingUtilities.invokeLater(() -> {
                if (owner == link) {
                    work.run();
                }
            });
        }
    }
}
