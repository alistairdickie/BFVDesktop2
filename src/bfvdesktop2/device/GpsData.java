package bfvdesktop2.device;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the GPS last reported, from the NMEA sentences the vario passes on: GGA
 * and RMC (time, and whether there is a fix), GSA (2D or 3D) and GSV (satellites).
 *
 * Times given to the methods are in milliseconds, from any clock that only goes forward.
 */
public final class GpsData {

    /** With nothing for this long, the GPS is taken to have stopped. It normally reports every second. */
    static final long STOPPED_MS = 5000;

    public enum Fix {
        UNKNOWN("-"), NONE("No fix"), TWO_D("2D fix"), THREE_D("3D fix");

        private final String label;

        Fix(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** @param signal its strength in dB-Hz, or -1 if the satellite is in view but not being received */
    public record Satellite(String system, int number, int signal) {
        @Override
        public String toString() {
            return system + " " + number;
        }
    }

    /** One complete set of GSV sentences: the satellites of one system, on one radio band. */
    private record Group(String system, int inView, List<Satellite> satellites, long received) {
    }

    private final Map<String, Group> groups = new HashMap<>();   // by talker and band
    private final List<Satellite> arriving = new ArrayList<>();  // the set being received
    private String arrivingFrom = "";
    private int parts;

    private boolean any;
    private long lastReceived;
    private Fix fix = Fix.UNKNOWN;
    private String time = "";
    private String fixTime; // the time when fix was last set by a GSA sentence

    /** Read one line. Anything that is not an undamaged GPS sentence is ignored. */
    public void accept(String line, long now) {
        int star = line.lastIndexOf('*');
        if (!line.startsWith("$G") && !line.startsWith("$BD") && !line.startsWith("$QZ") || star < 0) {
            return;
        }
        try {
            String body = line.substring(1, star);
            if (Integer.parseInt(line.substring(star + 1).trim(), 16) != LiveData.checksum(body)) {
                return;
            }
            String[] f = body.split(",", -1);
            if (f[0].length() != 5) {
                return;
            }
            any = true;
            lastReceived = now;
            switch (f[0].substring(2)) {
                case "GGA" -> {
                    time(f[1]);
                    noFixIf(f[6].equals("0"));
                }
                case "RMC" -> {
                    time(f[1]);
                    noFixIf(f[2].equals("V"));
                }
                case "GSA" -> fix(Integer.parseInt(f[2]));
                case "GSV" -> satellites(f, now);
                default -> {
                }
            }
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            // an incomplete sentence; the next one will do
        }
    }

    private void time(String hhmmss) {
        if (hhmmss.matches("\\d{6}.*")) {
            time = hhmmss.substring(0, 2) + ":" + hhmmss.substring(2, 4) + ":" + hhmmss.substring(4, 6);
        }
    }

    private void noFixIf(boolean none) {
        if (none) {
            fix = Fix.NONE;
        }
    }

    /** There can be one GSA sentence for each satellite system. The best of those for the same second counts. */
    private void fix(int mode) {
        Fix reported = switch (mode) {
            case 1 -> Fix.NONE;
            case 2 -> Fix.TWO_D;
            case 3 -> Fix.THREE_D;
            default -> Fix.UNKNOWN;
        };
        if (!time.equals(fixTime) || reported.compareTo(fix) > 0) {
            fix = reported;
            fixTime = time;
        }
    }

    /** Fields: sentences in the set, which one this is, satellites in view, then four for each satellite. */
    private void satellites(String[] f, long now) {
        int part = Integer.parseInt(f[2]);
        String band = (f.length - 4) % 4 == 1 ? f[f.length - 1] : ""; // newer receivers add this at the end
        String from = f[0].substring(0, 2) + band;
        if (part == 1) {
            arriving.clear();
            arrivingFrom = from;
            parts = 0;
        }
        if (part != parts + 1 || !from.equals(arrivingFrom)) {
            parts = -1; // one was lost, so wait for the next set
            return;
        }
        parts = part;
        String system = system(f[0].substring(0, 2));
        for (int i = 4; i + 3 < f.length; i += 4) {
            if (!f[i].isEmpty()) {
                arriving.add(new Satellite(system, Integer.parseInt(f[i]),
                        f[i + 3].isEmpty() ? -1 : Integer.parseInt(f[i + 3])));
            }
        }
        if (part == Integer.parseInt(f[1])) {
            groups.put(from, new Group(system, f[3].isEmpty() ? 0 : Integer.parseInt(f[3]), List.copyOf(arriving), now));
        }
    }

    private static String system(String talker) {
        return switch (talker) {
            case "GP" -> "GPS";
            case "GL" -> "GLONASS";
            case "GA" -> "Galileo";
            case "GB", "BD" -> "BeiDou";
            case "GQ", "QZ" -> "QZSS";
            case "GI" -> "NavIC";
            default -> "Satellite";
        };
    }

    /** True while GPS sentences are coming in. */
    public boolean isArriving(long now) {
        return any && now - lastReceived <= STOPPED_MS;
    }

    public Fix fix() {
        return fix;
    }

    /** UTC, as hh:mm:ss, or "" if not known. */
    public String time() {
        return time;
    }

    /** How many satellites are in view, or -1 if not reported. */
    public int inView(long now) {
        Map<String, Integer> bySystem = new HashMap<>();
        for (Group g : current(now)) {
            bySystem.merge(g.system(), g.inView(), Math::max); // a satellite can be on two bands
        }
        return bySystem.isEmpty() ? -1 : bySystem.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** The satellites in view, by system and number. */
    public Collection<Satellite> satellites(long now) {
        Map<Satellite, Satellite> best = new TreeMap<>(Comparator.comparing((Satellite s) -> !s.system().equals("GPS"))
                .thenComparing(Satellite::system).thenComparingInt(Satellite::number));
        for (Group g : current(now)) {
            for (Satellite s : g.satellites()) {
                best.merge(s, s, (a, b) -> a.signal() >= b.signal() ? a : b);
            }
        }
        return List.copyOf(best.values());
    }

    private Collection<Group> current(long now) {
        groups.values().removeIf(g -> now - g.received() > STOPPED_MS);
        return groups.values();
    }
}
