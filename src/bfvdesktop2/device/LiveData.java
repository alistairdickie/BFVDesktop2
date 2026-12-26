package bfvdesktop2.device;

/**
 * Live readings, from whichever output mode the vario is using. Each is NaN
 * until received.
 */
public final class LiveData {

    /** Standard pressure, used until the vario's own QNH is known. */
    public static final double STANDARD_QNH = 101325;

    private double pressure = Double.NaN;
    private double altitude = Double.NaN;
    private double vario = Double.NaN;
    private double temperature = Double.NaN;
    private double volts = Double.NaN;
    private double percent = Double.NaN;

    /**
     * Read one line from the vario.
     *
     * @param qnh pascals, used to turn pressure into altitude
     * @return true if it held a new altitude
     */
    public boolean accept(String line, double qnh) {
        try {
            return line.startsWith("$") ? acceptSentence(line, qnh) : acceptPlain(line, qnh);
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            return false; // a damaged line; the next one will do
        }
    }

    private boolean acceptPlain(String line, double qnh) {
        String[] f = line.trim().split(" ");
        switch (f[0]) {
            case "PRS", "_PRS":
                return pressure(Integer.parseInt(f[1], 16), qnh);
            case "PRX":
                return pressure(Double.parseDouble(f[1]), qnh);
            case "TMP":
                temperature = Integer.parseInt(f[1]) / 10.0;
                return false;
            case "BAT":
                volts = Integer.parseInt(f[1], 16) / 1000.0;
                return false;
            case "_BAT": // 0 to 9, A = full
                percent = Integer.parseInt(f[1], 16) * 10;
                return false;
            default:
                return false;
        }
    }

    private boolean acceptSentence(String line, double qnh) {
        int star = line.lastIndexOf('*');
        if (star < 0 || Integer.parseInt(line.substring(star + 1).trim(), 16) != checksum(line.substring(1, star))) {
            return false;
        }
        String[] f = line.substring(1, star).split(",", -1);
        switch (f[0]) {
            case "LK8EX1": // pressure, altitude, vario cm/s, temperature, battery
                vario = Double.parseDouble(f[3]) / 100;
                temperature = Double.parseDouble(f[4]);
                double battery = Double.parseDouble(f[5]);
                if (battery >= 1000) {
                    percent = battery - 1000;
                } else if (battery != 999) { // 999 = none
                    volts = battery;
                }
                return pressure(Double.parseDouble(f[1]), qnh);
            case "BFV", "BFX": // pressure, vario cm/s, temperature, battery %, [pitot, volts]
                vario = Double.parseDouble(f[2]) / 100;
                temperature = Double.parseDouble(f[3]);
                percent = Double.parseDouble(f[4]);
                if (f[0].equals("BFX") && !f[6].isEmpty()) {
                    volts = Double.parseDouble(f[6]);
                }
                return pressure(Double.parseDouble(f[1]), qnh);
            case "LXWP0": // logger, airspeed, altitude, vario m/s
                vario = Double.parseDouble(f[4]);
                altitude = Double.parseDouble(f[3]);
                return true;
            case "XCTOD": // battery %, temperature
                percent = Double.parseDouble(f[1]);
                temperature = Double.parseDouble(f[2]);
                return false;
            default:
                return false;
        }
    }

    private boolean pressure(double pascals, double qnh) {
        if (pascals < 1000 || pascals > 200000) {
            return false;
        }
        pressure = pascals;
        // ICAO standard atmosphere, the same formula as the firmware
        altitude = 44301.59796 * (1 - Math.pow(pascals / qnh, 0.190284));
        return true;
    }

    /** XOR of every character between $ and *. */
    static int checksum(String body) {
        int sum = 0;
        for (int i = 0; i < body.length(); i++) {
            sum ^= body.charAt(i);
        }
        return sum & 0xFF;
    }

    /** Pascals. */
    public double pressure() {
        return pressure;
    }

    /** Metres. */
    public double altitude() {
        return altitude;
    }

    /** Metres per second. */
    public double vario() {
        return vario;
    }

    /** Degrees Celsius. */
    public double temperature() {
        return temperature;
    }

    public double volts() {
        return volts;
    }

    public double percent() {
        return percent;
    }
}
