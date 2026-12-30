package bfvdesktop2.device;

import bfvdesktop2.device.Setting.Group;
import bfvdesktop2.device.Setting.Kind;

import java.util.List;

/** Every setting reported by firmware v22 to v26, in the order shown. */
public final class Settings {

    private static final int MAX = 65535;

    public static final List<Setting> ALL = List.of(
            whole("BDM", "startDelayMS", Group.GENERAL, 0, MAX, 0, "ms",
                    "Delay when starting"),
            whole("BTH", "secondsBluetoothWait", Group.GENERAL, 0, 10000, 180, "s",
                    "How long to wait for a Bluetooth connection after turning on"),
            whole("BHT", "heightSeconds", Group.GENERAL, 0, MAX, 3600, "s",
                    "Idle time before the vario goes to sleep"),
            whole("BHV", "heightSensitivityDm", Group.GENERAL, 0, MAX, 20, "dm",
                    "Height change that restarts the idle time"),
            onOff("BLD", "greenLED", Group.GENERAL, 0, "Flash the green LED with each beep"),
            onOff("BUP", "usePitot", Group.GENERAL, 0, "Experimental pitot sensor. Not used by v22 firmware"),
            onOff("BQS", "quietStart", Group.GENERAL, 0, "Silence the beeps at start-up"),

            decimal("BFL", "liftThreshold", Group.AUDIO, 100, 2, 0, 1000, 20, "m/s",
                    "Lift at which beeping starts"),
            decimal("BOL", "liftOffThreshold", Group.AUDIO, 100, 2, 0, 1000, 5, "m/s",
                    "Lift at which beeping stops"),
            whole("BFQ", "liftFreqBase", Group.AUDIO, 500, 2000, 1000, "Hz",
                    "Lift beep frequency at 0 m/s"),
            whole("BFI", "liftFreqIncrement", Group.AUDIO, 0, 1000, 100, "Hz",
                    "Rise in lift beep frequency for each 1 m/s"),
            decimal("BFS", "sinkThreshold", Group.AUDIO, 100, 2, 0, 1000, 200, "m/s",
                    "Sink at which the sink tone starts"),
            decimal("BOS", "sinkOffThreshold", Group.AUDIO, 100, 2, 0, 1000, 190, "m/s",
                    "Sink at which the sink tone stops"),
            whole("BSQ", "sinkFreqBase", Group.AUDIO, 250, 1000, 400, "Hz",
                    "Sink tone frequency at 0 m/s"),
            whole("BSI", "sinkFreqIncrement", Group.AUDIO, 0, 1000, 100, "Hz",
                    "Fall in sink tone frequency for each 1 m/s of sink"),
            decimal("BRM", "rateMultiplier", Group.AUDIO, 100, 2, 10, 1000, 100, "",
                    "Beep cadence. 0.5 beeps twice as fast as normal"),
            decimal("BSM", "speedMultiplier", Group.AUDIO, 100, 2, 10, 1000, 100, "",
                    "How cadence follows lift. 2.0 changes more slowly than normal"),
            decimal("BMP", "maxBeepDuration", Group.AUDIO, 100, 2, 10, 1000, 50, "s",
                    "Longest beep"),
            decimal("BDC", "beepDutyCycle", Group.AUDIO, 100, 2, 0, 200, 100, "",
                    "Beep length compared with the silence. 1.0 is 50%, 0.5 is 25%"),
            choice("BAM", "audioMode", Group.AUDIO, 0, "Beep pattern", "0 Default", "1 Vibration"),
            decimal("BVL", "volume", Group.AUDIO, 1000, 3, 1, 2000, 1000, "",
                    "Beep volume. 1.0 is loudest; 0.1 or 1.9 is about half as loud"),
            decimal("BTT", "toggleThreshold", Group.AUDIO, 100, 2, 0, 10000, 2000, "m/s",
                    "Lift or sink that turns the sound back on after the button turned it off"),
            decimal("BZT", "buzzerThreshold", Group.AUDIO, 100, 2, 0, 1000, 60, "m/s",
                    "How far below liftThreshold the buzzer starts"),
            onOff("BBZ", "useAudioBuzzer", Group.AUDIO, 0, "Use the buzzer"),
            onOff("BAC", "useAudioWhenConnected", Group.AUDIO, 1, "Sound on while Bluetooth is connected"),
            onOff("BAD", "useAudioWhenDisconnected", Group.AUDIO, 1, "Sound on while Bluetooth is not connected"),

            decimal("BFK", "positionNoise", Group.VARIO, 1000, 3, 10, 10000, 100, "",
                    "Kalman filter position noise"),
            new Setting("BQH", "outputQNH", Group.VARIO, Kind.QNH, 1, 0, 0, MAX, 21325, "Pa",
                    "QNH used for altitude in some output modes"),

            onOff("BFP", "isPrintPressure", Group.OUTPUT, 1, "Send the live output"),
            choice("BOM", "outputMode", Group.OUTPUT, 0, "Format of the live output",
                    "0 BlueFlyVario", "1 LK8EX1", "2 LX", "3 FlyNet", "4 None", "5 BFV", "6 BFX",
                    "8 Serial bridge"),
            whole("BOF", "outputFrequency", Group.OUTPUT, 1, 50, 1, "",
                    "One output every 20 ms x this number"),
            baud("BRB", "uart1BRG", 51, "UART1 speed. This is the USB connection, except on TTL models"),
            baud("BR2", "uart2BRG", 624, "UART2 speed (GPS)"),
            onOff("BPT", "uartPassthrough", Group.OUTPUT, 1, "Pass received data on to UART2 (GPS)"),
            onOff("BUR", "uart1Raw", Group.OUTPUT, 0, "Send GPS data raw instead of line by line"),

            whole("BGL", "gpsLogInterval", Group.GPS, 0, MAX, 1, "s",
                    "Time between IGC points. 0 stops recording"),
            whole("BSN", "igcSectorNumber", Group.GPS, 0, MAX, 0, "",
                    "Next IGC memory sector. Kept by the firmware (IGC models)"),
            whole("BFN", "igcFileNumber", Group.GPS, 0, MAX, 0, "",
                    "Next IGC file number. Kept by the firmware (IGC models)"),
            new Setting("BPN", "pilotName", Group.GPS, Kind.TEXT, 1, 0, 0, 55, 0, "",
                    "Pilot name in IGC files (IGC models)"));

    public static final String DEFAULT_PILOT_NAME = "NKN";

    private Settings() {
    }

    /** Returns null if there is no such setting. */
    public static Setting find(String code) {
        for (Setting s : ALL) {
            if (s.code().equals(code)) {
                return s;
            }
        }
        return null;
    }

    /** Numbers the firmware keeps for itself. Changing them can affect stored flights. */
    public static boolean isBookkeeping(Setting s) {
        return s.code().equals("BSN") || s.code().equals("BFN");
    }

    /** False for settings that are only of interest to an expert, or do nothing on this model. */
    public static boolean isEveryday(Setting s, FirmwareVersion v) {
        if (isBookkeeping(s) || s.code().equals("BUP")) {
            return false;
        }
        if (v == null) {
            return true;
        }
        return switch (s.code()) {
            case "BTH" -> v.hasBluetooth();
            case "BGL", "BPN" -> v.hasIgc();
            default -> true;
        };
    }

    /** False if this model's firmware ignores the command that changes the setting, or never reports the change. */
    public static boolean canChange(Setting s, FirmwareVersion v) {
        if (v.hardware() == 26 && s.code().equals("BFP")) {
            return false; // it turns its output on and off by itself
        }
        return v.hasIgc() || !(isBookkeeping(s) || s.code().equals("BPN"));
    }

    /** The firmware's default for this version and model. */
    public static int defaultRaw(Setting s, FirmwareVersion v) {
        if (v.hardware() == 26) {
            switch (s.code()) {
                case "BFS", "BOS": return 1000;
                case "BRM": return 50;
                case "BDC": return 10;
                default: break;
            }
        }
        return switch (s.code()) {
            case "BOM" -> v.hasBluetooth() ? 1 : 0;
            case "BOF" -> v.hasBluetooth() ? 5 : 1;
            case "BDM" -> v.isTtlGps() ? 12000 : 0;
            default -> s.defaultRaw();
        };
    }

    private static Setting whole(String code, String name, Group g, int min, int max, int dflt,
                                 String unit, String description) {
        return new Setting(code, name, g, Kind.WHOLE, 1, 0, min, max, dflt, unit, description);
    }

    private static Setting choice(String code, String name, Group g, int dflt, String description,
                                  String... choices) {
        return new Setting(code, name, g, Kind.CHOICE, 1, 0, 0, MAX, dflt, "", description, List.of(choices));
    }

    private static Setting baud(String code, String name, int dflt, String description) {
        return new Setting(code, name, Group.OUTPUT, Kind.BAUD, 1, 0, 1, MAX, dflt, "baud", description);
    }

    private static Setting decimal(String code, String name, Group g, int scale, int decimals,
                                   int min, int max, int dflt, String unit, String description) {
        return new Setting(code, name, g, Kind.DECIMAL, scale, decimals, min, max, dflt, unit, description);
    }

    private static Setting onOff(String code, String name, Group g, int dflt, String description) {
        return new Setting(code, name, g, Kind.ON_OFF, 1, 0, 0, 1, dflt, "", description);
    }
}
