package bfvdesktop2.link;

/**
 * A serial port on this computer: USB, or in advanced mode any other kind.
 *
 * @param name        system name, e.g. "COM4"
 * @param description text for the port list
 * @param vid         USB vendor ID, or -1 if not known or not USB
 * @param pid         USB product ID, or -1 if not known
 * @param bluetooth   true if it is a Bluetooth link
 */
public record UsbPort(String name, String description, int vid, int pid, boolean bluetooth) {

    /** The FTDI chip used on every BlueFly. Other products use the same IDs. */
    public static final int BLUEFLY_VID = 0x0403;
    public static final int BLUEFLY_PID = 0x6015;

    /** True if the USB IDs match the BlueFly's chip. It is only probably a vario. */
    public boolean maybeBlueFly() {
        return vid == BLUEFLY_VID && pid == BLUEFLY_PID;
    }

    static UsbPort wired(String name, int vid, int pid) {
        return new UsbPort(name, describe(vid, pid), vid, pid, false);
    }

    static UsbPort overBluetooth(String name, String description) {
        return new UsbPort(name, description, -1, -1, true);
    }

    /** What to call a port that is not a BlueFly's own. */
    private static String describe(int vid, int pid) {
        if (vid < 0) {
            return "Serial port";
        }
        String chip = switch (vid) {
            case 0x0403 -> "FTDI";
            case 0x10C4 -> "CP210x";
            case 0x1A86 -> "CH340";
            case 0x067B -> "Prolific";
            default -> "USB serial";
        };
        return String.format("%s (%04X:%04X)", chip, vid, pid);
    }

    @Override
    public String toString() {
        return name + "  " + (maybeBlueFly() ? "BlueFly" : description);
    }
}
