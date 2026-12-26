package bfvdesktop2.link;

import java.util.List;

/** Run main; it stops with an error if a check fails. */
public final class UsbPortsTest {

    public static void main(String[] args) {
        // COM4 is both Bluetooth and USB; COM5 and COM3 are remembered but not plugged in
        String active = """
                HKEY_LOCAL_MACHINE\\HARDWARE\\DEVICEMAP\\SERIALCOMM
                    \\Device\\BthModem88    REG_SZ    COM4
                    \\Device\\BthModem19    REG_SZ    COM5
                    \\Device\\Serial0    REG_SZ    COM1
                    \\Device\\VCP0    REG_SZ    COM4
                """;
        String ftdi = """
                HKEY_LOCAL_MACHINE\\SYSTEM\\Enum\\FTDIBUS\\VID_0403+PID_6015+5&24&0&8\\0000\\Device Parameters
                    PortName    REG_SZ    COM5

                HKEY_LOCAL_MACHINE\\SYSTEM\\Enum\\FTDIBUS\\VID_0403+PID_6015+6&cb&0&1\\0000\\Device Parameters
                    PortName    REG_SZ    COM4
                """;
        String usb = """
                HKEY_LOCAL_MACHINE\\SYSTEM\\Enum\\USB\\VID_0483&PID_5740\\388B\\Device Parameters
                    PortName    REG_SZ    COM3
                """;
        String serial = "HKEY_LOCAL_MACHINE\\SYSTEM\\Enum\\BTHENUM\\{00001101-0000-1000-8000-00805f9b34fb}_";
        String bluetooth = serial + """
                VID&00010039_PID&5056\\7&1&0&0000000000A1_C00000000\\Device Parameters
                    PortName    REG_SZ    COM9
                """ + serial + """
                VID&00010039_PID&5056\\7&1&0&0000000000A2_C00000000\\Device Parameters
                    PortName    REG_SZ    COM9
                """ + serial + """
                VID&00010039_PID&5056\\7&1&0&0000000000A3_C00000000\\Device Parameters
                    PortName    REG_SZ    COM4
                """ + serial + """
                LOCALMFG&0000\\7&1&0&000000000000_00000000\\Device Parameters
                    PortName    REG_SZ    COM5
                """;
        String names = """
                HKEY_LOCAL_MACHINE\\SYSTEM\\Enum\\BTHENUM\\Dev_0000000000A1\\7&2&0&BluetoothDevice_0000000000A1
                    FriendlyName    REG_SZ    My Bluefly
                """ + serial + """
                VID&00010039_PID&5056\\7&1&0&0000000000A2_C00000000
                    FriendlyName    REG_SZ    Standard Serial over Bluetooth link (COM9)
                """;
        List<UsbPort> ports = UsbPorts.parseWindows(active + "    \\Device\\BthModem1    REG_SZ    COM9\n"
                + "    \\Device\\BthModem2    REG_SZ    COM9\n", ftdi, usb, bluetooth, names);
        List<String> shown = ports.stream().map(UsbPort::toString).sorted().toList();
        check(shown.equals(List.of("COM1  Serial port", "COM4  Bluefly", "COM5  Bluetooth (incoming)",
                "COM9  Bluetooth: My Bluefly or 0000000000A2")), "each port once, USB before Bluetooth: " + shown);
        ports = ports.stream().filter(UsbPort::maybeBluefly).toList();
        check(ports.size() == 1, "one Bluefly");
        check(ports.get(0).name().equals("COM4") && ports.get(0).maybeBluefly(), "COM4 is a Bluefly");

        ports = UsbPorts.parseWindows("    \\Device\\USBSER000    REG_SZ    COM3\n", ftdi, usb, "", "");
        check(ports.size() == 1 && !ports.get(0).maybeBluefly(), "another USB device is not a Bluefly");
        ports = UsbPorts.parseWindows("    \\Device\\Serial2    REG_SZ    COM7\n", "", """
                HKEY_LOCAL_MACHINE\\SYSTEM\\Enum\\USB\\VID_1A86&PID_7523\\5&1\\Device Parameters
                    PortName    REG_SZ    COM7
                """, "", "");
        check(ports.get(0).toString().equals("COM7  CH340 (1A86:7523)"), "adapter: " + ports);
        check(UsbPorts.parseWindows("", "", "", "", "").isEmpty(), "no ports");
        System.out.println("UsbPortsTest passed");
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
