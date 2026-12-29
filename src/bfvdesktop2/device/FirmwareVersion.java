package bfvdesktop2.device;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The vario's version line, e.g. "BFV 22.2 479": hardware version 22,
 * revision 2, model 4 (the hundreds of 479), firmware 79.
 */
public record FirmwareVersion(int hardware, int revision, int minor) {

    private static final Pattern LINE = Pattern.compile("BFV (\\d{1,4})\\.(\\d{1,4}) (\\d{1,6})\\s*");

    /** In a file name, e.g. "BTH_USB_22.2.479.hex". */
    private static final Pattern IN_NAME = Pattern.compile("(?<![\\d.])(\\d{2})\\.(\\d)\\.(\\d{3})(?!\\d)");

    /** Which vario a firmware file is for, or null if its name does not say. */
    public static FirmwareVersion fromFileName(String name) {
        Matcher m = IN_NAME.matcher(name);
        return !m.find() ? null : new FirmwareVersion(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
    }

    /** True if firmware of this version is for the same hardware and model as the other. */
    public boolean fits(FirmwareVersion other) {
        return hardware == other.hardware && model() == other.model();
    }

    /** Returns null if the line is not a version line. */
    public static FirmwareVersion parse(String line) {
        Matcher m = LINE.matcher(line);
        if (!m.matches()) {
            return null;
        }
        return new FirmwareVersion(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)),
                Integer.parseInt(m.group(3)));
    }

    public boolean supported() {
        return hardware >= 22 && hardware <= 26;
    }

    public int model() {
        return minor / 100;
    }

    public String modelName() {
        return switch (model()) {
            case 2 -> "TTL GPS";
            case 3 -> "USB";
            case 4 -> "Bluetooth USB";
            case 5 -> "Bluetooth GPS IGC";
            case 6 -> "TTL GPS IGC";
            case 7 -> "Bluetooth audio emitter";
            case 8 -> "Button";
            default -> "unknown model";
        };
    }

    public boolean hasBluetooth() {
        return model() == 4 || model() == 5 || model() == 7;
    }

    /** True if the vario records flights and has the IGC commands. */
    public boolean hasIgc() {
        return model() == 5 || model() == 6;
    }

    public boolean isTtlGps() {
        return model() == 2 || model() == 6;
    }

    @Override
    public String toString() {
        return hardware + "." + revision + "." + minor + " (" + modelName() + ")";
    }
}
