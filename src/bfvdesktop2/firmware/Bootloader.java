package bfvdesktop2.firmware;

import com.fazecast.jSerialComm.SerialPort;
import com.fazecast.jSerialComm.SerialPortInvalidPortException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.function.BooleanSupplier;

/**
 * Talks to the ds30 bootloader (version 5.1.2) of a Bluefly with a PIC32MM0064GPM028.
 *
 * The bootloader listens for only 200 ms after the vario starts. Once it has
 * answered, it gives up and starts the firmware if it hears nothing for 1 s, so
 * callers must not pause between calls.
 *
 * A packet is: address (3 bytes, high first), command, count, data, checksum.
 * All its bytes add up to 0. Every packet is answered with one byte.
 */
final class Bootloader implements AutoCloseable {

    private static final int BAUD = 115200;
    private static final int HELLO = 0xC1;
    private static final int HELLO_EVERY_MS = 100; // the 200 ms window must not be missed
    private static final int QUIET_MS = 50;
    private static final int REPLY_MS = 3000;
    private static final int TRIES = 3;

    /** Device 971, version 5.1.2, bootloader in the last 3 pages, 3 pages long; then OK. */
    private static final byte[] IDENTITY = {(byte) 0xCB, (byte) 0xC5, (byte) 0x92, 4, 3, 0, 3, 0, 'K'};

    private static final int ERASE_PAGE = 0x01;
    private static final int WRITE_ROW = 0x02;
    private static final int READ_ROW = 0x41;
    private static final int FINISHED = 0x80;

    private static final int OK = 'K';
    private static final int BAD_CHECKSUM = 'N';
    private static final int VERIFY_FAILED = 'V';
    private static final int PROTECTED = 'P';
    private static final int UNKNOWN_COMMAND = 'U';

    private static final int SETTLE_MS = 50;

    private final SerialPort port;

    /** @param baud the speed the firmware is using, if restart() is to be called */
    Bootloader(String portName, int baud) throws IOException {
        try {
            port = SerialPort.getCommPort(portName);
        } catch (SerialPortInvalidPortException e) {
            throw new IOException("Cannot open " + portName + ".");
        }
        port.setComPortParameters(baud, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        port.setFlowControl(SerialPort.FLOW_CONTROL_DISABLED);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING | SerialPort.TIMEOUT_WRITE_BLOCKING, 100, 1000);
        if (!port.openPort()) {
            throw new IOException("Cannot open " + portName + ". Is another program using it?");
        }
    }

    @Override
    public void close() {
        port.closePort();
    }

    /** Ask the firmware to restart, which starts the bootloader. Then call awaitStart(). */
    void restart() throws IOException {
        send("$RST*\r\n".getBytes(StandardCharsets.ISO_8859_1));
        sleep(SETTLE_MS); // let the last of it leave at the old speed
    }

    /**
     * Wait until the bootloader answers. Returns false if cancelled.
     *
     * A hello that arrives after the answer would make the bootloader leave, so
     * none is sent while bytes are coming in.
     */
    boolean awaitStart(BooleanSupplier cancelled) throws IOException {
        if (port.getBaudRate() != BAUD && !port.setBaudRate(BAUD)) {
            throw new IOException("Cannot use this port at " + BAUD + " baud.");
        }
        byte[] last = new byte[IDENTITY.length];
        long sent = System.nanoTime() - HELLO_EVERY_MS * 1_000_000L;
        long received = sent;
        while (!cancelled.getAsBoolean()) {
            int waiting = port.bytesAvailable();
            if (waiting < 0) {
                throw new IOException("The port was lost. Is the cable still plugged in?");
            }
            if (waiting > 0) {
                byte[] in = new byte[waiting];
                int n = port.readBytes(in, waiting);
                for (int i = 0; i < n; i++) {
                    System.arraycopy(last, 1, last, 0, last.length - 1);
                    last[last.length - 1] = in[i];
                    if (Arrays.equals(last, IDENTITY)) {
                        return true;
                    }
                }
                received = System.nanoTime();
            } else if (msSince(sent) >= HELLO_EVERY_MS && msSince(received) >= QUIET_MS) {
                send(new byte[]{(byte) HELLO});
                sent = System.nanoTime();
            }
            sleep(2);
        }
        return false;
    }

    /** Erase a page and write it. The bootloader compares each row with what it received. */
    void writePage(int page, byte[] data) throws IOException {
        int start = page * FirmwareImage.PAGE;
        for (int attempt = 1; ; attempt++) {
            int reply = command(ERASE_PAGE, start, new byte[0]); // done with the next write
            for (int at = 0; reply == OK && at < data.length; at += FirmwareImage.ROW) {
                reply = command(WRITE_ROW, start + at, Arrays.copyOfRange(data, at, at + FirmwareImage.ROW));
            }
            if (reply == OK) {
                return;
            }
            if (reply != VERIFY_FAILED || attempt == TRIES) {
                throw new IOException(String.format("Writing page %d failed: %s.", page, describe(reply)));
            }
        }
    }

    /** Call at least every second when there is nothing else to do, or the bootloader starts the firmware. */
    void keepListening() throws IOException {
        readRow(0, new byte[FirmwareImage.ROW], 0);
    }

    byte[] readPage(int page) throws IOException {
        byte[] data = new byte[FirmwareImage.PAGE];
        for (int at = 0; at < data.length; at += FirmwareImage.ROW) {
            readRow(page * FirmwareImage.PAGE + at, data, at);
        }
        return data;
    }

    private void readRow(int address, byte[] into, int at) throws IOException {
        for (int attempt = 1; ; attempt++) {
            send(packet(READ_ROW, address, new byte[0]));
            byte[] first = receive(1);
            if (first[0] == BAD_CHECKSUM && onlyByte()) {
                if (attempt < TRIES) {
                    continue;
                }
                throw new IOException("Reading failed: " + describe(BAD_CHECKSUM) + ".");
            }
            byte[] rest = receive(FirmwareImage.ROW); // the other data bytes, then OK
            if (rest[FirmwareImage.ROW - 1] != OK) {
                throw new IOException("Reading failed: " + describe(rest[FirmwareImage.ROW - 1] & 0xFF) + ".");
            }
            into[at] = first[0];
            System.arraycopy(rest, 0, into, at + 1, FirmwareImage.ROW - 1);
            return;
        }
    }

    /** A row can start with the same value as an error reply, but then more bytes follow. */
    private boolean onlyByte() {
        long start = System.nanoTime();
        while (msSince(start) < 100) {
            if (port.bytesAvailable() > 0) {
                return false;
            }
            sleep(2);
        }
        return true;
    }

    /** Tell the bootloader that writing is done. The firmware starts about 1 s later. */
    void finish() throws IOException {
        int reply = command(FINISHED, 0, new byte[0]);
        if (reply != OK && reply != UNKNOWN_COMMAND) { // 5.1.2 does not know it, and ds30's own program ignores that
            throw new IOException("Finishing failed: " + describe(reply) + ".");
        }
    }

    private int command(int command, int address, byte[] data) throws IOException {
        byte[] packet = packet(command, address, data);
        for (int attempt = 1; ; attempt++) {
            send(packet);
            int reply = receive(1)[0] & 0xFF;
            if (reply != BAD_CHECKSUM || attempt == TRIES) {
                return reply;
            }
        }
    }

    static byte[] packet(int command, int address, byte[] data) {
        // The bootloader does not check this itself: an odd address would write to boot flash.
        if (address < 0 || address >= FirmwareImage.BOOTLOADER || address % FirmwareImage.ROW != 0) {
            throw new IllegalArgumentException("Not an address for firmware: " + address);
        }
        if (data.length != (command == WRITE_ROW ? FirmwareImage.ROW : 0)) {
            throw new IllegalArgumentException("Wrong data length: " + data.length);
        }
        byte[] packet = new byte[6 + data.length];
        packet[0] = (byte) (address >> 16);
        packet[1] = (byte) (address >> 8);
        packet[2] = (byte) address;
        packet[3] = (byte) command;
        packet[4] = (byte) (data.length / 4 + 1); // in words, plus the checksum
        System.arraycopy(data, 0, packet, 5, data.length);
        int sum = 0;
        for (byte b : packet) {
            sum += b;
        }
        packet[packet.length - 1] = (byte) -sum;
        return packet;
    }

    private void send(byte[] bytes) throws IOException {
        if (port.writeBytes(bytes, bytes.length) != bytes.length) {
            throw new IOException("Could not send to the vario. Is the cable still plugged in?");
        }
    }

    private byte[] receive(int count) throws IOException {
        byte[] in = new byte[count];
        int have = 0;
        long start = System.nanoTime();
        while (have < count) {
            int n = port.readBytes(in, count - have, have);
            if (n < 0) {
                throw new IOException("The port was lost. Is the cable still plugged in?");
            }
            have += n;
            if (n == 0 && msSince(start) > REPLY_MS) {
                throw new IOException("No answer from the bootloader (" + have + " of " + count + " bytes"
                        + (have > 0 ? ", last " + HexFormat.of().toHexDigits(in[have - 1]) : "") + ").");
            }
        }
        return in;
    }

    private static String describe(int reply) {
        return switch (reply) {
            case BAD_CHECKSUM -> "the data was damaged on the way " + TRIES + " times";
            case VERIFY_FAILED -> "the flash does not hold what was written";
            case PROTECTED -> "the bootloader refused to overwrite itself";
            case UNKNOWN_COMMAND -> "the bootloader does not know the command";
            default -> String.format("unexpected answer %02X", reply);
        };
    }

    private static long msSince(long nanoTime) {
        return (System.nanoTime() - nanoTime) / 1_000_000;
    }

    private static void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
