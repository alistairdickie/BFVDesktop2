package bfvdesktop2.link;

import com.fazecast.jSerialComm.SerialPort;
import com.fazecast.jSerialComm.SerialPortInvalidPortException;

import java.nio.charset.StandardCharsets;

/**
 * Holds one serial connection open and reopens it if it is lost. Received
 * bytes are split into lines for the listener; nothing here knows the protocol.
 *
 * A quiet vario is normal (output can be turned off), so silence is never
 * treated as a lost connection.
 *
 * Runs on its own thread, and listener calls come from that thread. Use a new
 * SerialLink for each connection.
 */
public final class SerialLink {

    private static final int RETRY_MS = 1000;
    private static final int READ_TIMEOUT_MS = 200;
    private static final int WRITE_TIMEOUT_MS = 500;
    private static final long BLUETOOTH_LINK_MS = 10_000;
    private static final int MAX_LINE = 1024;

    public enum State { SEARCHING, CONNECTED }

    public interface Listener {
        /** detail is a short text for the status line. port is null while searching. */
        void linkChanged(State state, UsbPort port, String detail);

        /** One received line, without the CR LF. */
        void lineReceived(String line);
    }

    private final String wantedPort;
    private final int baud;
    private final Listener listener;
    private final Object writeLock = new Object();
    private final Thread thread = new Thread(this::run, "serial-link");
    private volatile boolean running = true;
    private volatile boolean writeFailed;
    private volatile SerialPort port; // non-null while connected
    private String lastProblem;       // already reported, so retries do not repeat it

    /** @param wantedPort port name, or null for the first port that looks like a Bluefly */
    public SerialLink(String wantedPort, int baud, Listener listener) {
        this.wantedPort = wantedPort;
        this.baud = baud;
        this.listener = listener;
        thread.setDaemon(true);
    }

    public void start() {
        thread.start();
    }

    /** Close the port and wait briefly for the thread to end. */
    public void stop() {
        running = false;
        thread.interrupt();
        try {
            thread.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Send one line; CR LF is added. Returns false if it could not be sent. */
    public boolean sendLine(String line) {
        return sendBytes((line + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
    }

    /** Send bytes exactly as given. Returns false if they could not be sent. */
    public boolean sendBytes(byte[] bytes) {
        synchronized (writeLock) {
            SerialPort p = port;
            if (p == null) {
                return false;
            }
            if (p.writeBytes(bytes, bytes.length) != bytes.length) {
                writeFailed = true;
                return false;
            }
        }
        return true;
    }

    private void run() {
        while (running) {
            String problem;
            UsbPort found = findPort();
            if (found == null) {
                problem = wantedPort == null
                        ? "Bluefly not found. Is it plugged in?"
                        : wantedPort + " not found. Is it plugged in?";
            } else {
                problem = connect(found);
            }
            if (running && !problem.equals(lastProblem)) {
                listener.linkChanged(State.SEARCHING, null, problem);
                lastProblem = problem;
            }
            pause(RETRY_MS);
        }
    }

    private UsbPort findPort() {
        for (UsbPort p : UsbPorts.list()) {
            if (wantedPort == null ? p.maybeBluefly() : p.name().equalsIgnoreCase(wantedPort)) {
                return p;
            }
        }
        return null;
    }

    /** Open the port and read until it is lost. Returns why it is not connected. */
    private String connect(UsbPort found) {
        SerialPort p;
        try {
            p = SerialPort.getCommPort(found.name());
        } catch (SerialPortInvalidPortException e) {
            return "Cannot open " + found.name();
        }
        p.setComPortParameters(baud, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        p.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING | SerialPort.TIMEOUT_WRITE_BLOCKING,
                READ_TIMEOUT_MS, WRITE_TIMEOUT_MS);
        if (!p.openPort()) {
            return "Cannot open " + found.name() + " at " + baud + " baud. Is another program using it?";
        }
        if (found.bluetooth() && !awaitBluetooth(p)) {
            p.closePort();
            return "No answer from " + found + ". Is it turned on and in range?";
        }
        writeFailed = false;
        lastProblem = null;
        port = p;
        try {
            listener.linkChanged(State.CONNECTED, found, "Connected to " + found.name());
            readLines(p);
        } finally {
            synchronized (writeLock) {
                port = null;
                p.closePort();
            }
        }
        return "Connection to " + found.name() + " lost, reconnecting";
    }

    /**
     * Windows opens a Bluetooth port at once, even if the device is off, and only
     * then looks for it. Until it is found nothing can be sent.
     */
    private boolean awaitBluetooth(SerialPort p) {
        byte[] blankLine = {'\r', '\n'}; // the vario ignores it
        long end = System.nanoTime() + BLUETOOTH_LINK_MS * 1_000_000;
        while (running && p.isOpen() && System.nanoTime() < end) {
            if (p.bytesAvailable() > 0 || p.writeBytes(blankLine, 2) == 2) {
                return running;
            }
            pause(100);
        }
        return false;
    }

    private void readLines(SerialPort p) {
        byte[] buffer = new byte[512];
        StringBuilder line = new StringBuilder();
        while (running && !writeFailed) {
            int n = p.readBytes(buffer, buffer.length);
            if (n < 0 || !p.isOpen() || (n == 0 && p.bytesAvailable() < 0)) {
                return;
            }
            for (int i = 0; i < n; i++) {
                char c = (char) (buffer[i] & 0xFF);
                if (c == '\n' || c == '\r') {
                    if (!line.isEmpty()) {
                        listener.lineReceived(line.toString());
                        line.setLength(0);
                    }
                } else if (line.length() < MAX_LINE) {
                    line.append(c);
                }
            }
        }
    }

    private void pause(int ms) {
        if (!running) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            // stop() was called; the loop sees running == false
        }
    }
}
