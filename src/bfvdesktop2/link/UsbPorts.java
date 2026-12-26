package bfvdesktop2.link;

import com.fazecast.jSerialComm.SerialPort;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lists the serial ports: Blueflys on USB first, then other USB ports, any
 * others, and last Bluetooth.
 *
 * On Windows the list comes from the registry, not from jSerialComm. A paired
 * Bluetooth device can have the same COM number as the USB chip, and
 * jSerialComm 2.11.4 then reports only the Bluetooth one, which hides the vario.
 * Windows opens the USB one, so a Bluetooth port with the same number is left out.
 */
public final class UsbPorts {

    private static final String ACTIVE_PORTS = "HKLM\\HARDWARE\\DEVICEMAP\\SERIALCOMM";
    private static final String ENUM = "HKLM\\SYSTEM\\CurrentControlSet\\Enum\\";

    private static final Pattern VALUE = Pattern.compile("^\\s+(.+?)\\s+REG_SZ\\s+(\\S+)\\s*$");
    private static final Pattern TEXT_VALUE = Pattern.compile("^\\s+\\S+\\s+REG_SZ\\s+(.+?)\\s*$");
    private static final Pattern IDS =
            Pattern.compile("VID_([0-9A-F]{4})[+&]PID_([0-9A-F]{4})", Pattern.CASE_INSENSITIVE);

    private static final Pattern BLUETOOTH_ADDRESS =
            Pattern.compile("(?:Dev_|&)([0-9A-F]{12})(?:_|\\\\|$)", Pattern.CASE_INSENSITIVE);
    private static final String NO_ADDRESS = "000000000000"; // a port that waits for others to connect
    private static final String INCOMING = "Bluetooth (incoming)";

    private UsbPorts() {
    }

    public static List<UsbPort> list() {
        boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
        List<UsbPort> ports = windows ? listWindows() : listOther();
        ports.sort(Comparator.comparing((UsbPort p) -> !p.maybeBluefly())
                .thenComparing(UsbPort::bluetooth)
                .thenComparing(p -> p.vid() < 0)
                .thenComparing(p -> p.description().equals(INCOMING))
                .thenComparing(p -> p.name().length())
                .thenComparing(UsbPort::name));
        return ports;
    }

    private static List<UsbPort> listWindows() {
        String active = regQuery(ACTIVE_PORTS);
        if (!active.contains("REG_SZ")) {
            return new ArrayList<>();
        }
        return parseWindows(active,
                regQuery(ENUM + "FTDIBUS", "/s", "/v", "PortName"),
                regQuery(ENUM + "USB", "/s", "/v", "PortName"),
                regQuery(ENUM + "BTHENUM", "/s", "/v", "PortName"),
                regQuery(ENUM + "BTHENUM", "/s", "/v", "FriendlyName"));
    }

    /**
     * Combine the ports that exist now with the USB IDs Windows has on record.
     * The records also hold devices that are no longer plugged in, so they
     * never add a port by themselves. Each port name is listed once.
     */
    static List<UsbPort> parseWindows(String active, String ftdiRecords, String usbRecords,
                                      String bluetoothPorts, String bluetoothNames) {
        Map<String, int[]> ftdi = parseIds(ftdiRecords);
        Map<String, int[]> usb = parseIds(usbRecords);
        Map<String, String> devices = parseBluetooth(bluetoothPorts, bluetoothNames);
        Map<String, UsbPort> ports = new LinkedHashMap<>();
        for (String line : active.split("\\R")) {
            Matcher m = VALUE.matcher(line);
            if (!m.matches()) {
                continue;
            }
            String device = m.group(1);
            String name = m.group(2);
            if (device.contains("BthModem")) {
                String owner = devices.get(name);
                ports.putIfAbsent(name, UsbPort.overBluetooth(name, owner == null ? INCOMING : "Bluetooth: " + owner));
                continue;
            }
            int[] ids = (device.contains("VCP") ? ftdi : usb).get(name);
            int vid = ids == null ? -1 : ids[0];
            int pid = ids == null ? -1 : ids[1];
            ports.put(name, UsbPort.wired(name, vid, pid)); // in place of a Bluetooth one
        }
        return new ArrayList<>(ports.values());
    }

    /** Port name to the paired device it connects to. Several devices can have been given the same port name. */
    private static Map<String, String> parseBluetooth(String portRecords, String nameRecords) {
        Map<String, String> names = new HashMap<>(); // by address
        String address = null;
        for (String line : nameRecords.split("\\R")) {
            if (line.startsWith("HKEY")) {
                address = line.contains("\\Dev_") ? address(line) : null;
                continue;
            }
            Matcher m = TEXT_VALUE.matcher(line);
            if (address != null && m.matches()) {
                names.put(address, m.group(1));
            }
        }
        Map<String, String> devices = new HashMap<>();
        for (String line : portRecords.split("\\R")) {
            if (line.startsWith("HKEY")) {
                address = address(line);
                continue;
            }
            Matcher m = VALUE.matcher(line);
            if (address != null && !address.equals(NO_ADDRESS) && m.matches()) {
                devices.merge(m.group(2), names.getOrDefault(address, address), (a, b) -> a + " or " + b);
            }
        }
        return devices;
    }

    private static String address(String key) {
        Matcher m = BLUETOOTH_ADDRESS.matcher(key);
        return m.find() ? m.group(1).toUpperCase(Locale.ROOT) : null;
    }

    /** Port name to {vendor, product}, from "reg query ... /s /v PortName". */
    private static Map<String, int[]> parseIds(String records) {
        Map<String, int[]> found = new HashMap<>();
        int[] ids = null;
        for (String line : records.split("\\R")) {
            if (line.startsWith("HKEY")) {
                Matcher m = IDS.matcher(line);
                ids = m.find()
                        ? new int[]{Integer.parseInt(m.group(1), 16), Integer.parseInt(m.group(2), 16)}
                        : null;
                continue;
            }
            Matcher m = VALUE.matcher(line);
            if (ids != null && m.matches()) {
                found.put(m.group(2), ids);
            }
        }
        return found;
    }

    private static String regQuery(String key, String... options) {
        String root = System.getenv().getOrDefault("SystemRoot", "C:\\Windows");
        List<String> command = new ArrayList<>(List.of(root + "\\System32\\reg.exe", "query", key));
        command.addAll(List.of(options));
        try {
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            p.getOutputStream().close();
            return new String(p.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return "";
        }
    }

    private static List<UsbPort> listOther() {
        List<UsbPort> ports = new ArrayList<>();
        for (SerialPort p : SerialPort.getCommPorts()) {
            String text = p.getDescriptivePortName() + p.getPortDescription();
            if (text.contains("Bluetooth") || p.getSystemPortName().contains("rfcomm")) {
                ports.add(UsbPort.overBluetooth(p.getSystemPortName(), "Bluetooth"));
            } else {
                int vid = p.getVendorID() > 0 ? p.getVendorID() : -1;
                ports.add(UsbPort.wired(p.getSystemPortName(), vid, vid > 0 ? p.getProductID() : -1));
            }
        }
        return ports;
    }
}
