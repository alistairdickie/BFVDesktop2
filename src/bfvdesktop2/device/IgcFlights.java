package bfvdesktop2.device;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The flights stored on an IGC vario: lists them and saves them to files.
 * Feed it every line received. It sends nothing itself.
 *
 * <pre>
 * $BFH,sector,file number,chunk,start sector,name*   one per memory sector in use
 * $BFF,1*   file text   $BFF,2,length*               one flight
 * </pre>
 */
public final class IgcFlights {

    public static final int SECTOR_BYTES = 4064;
    /** Typical bytes per second of flight, as used by the old app. */
    private static final double BYTES_PER_SECOND = 37.0;

    public static final class Flight {
        private final int number;
        private final int startSector;
        private final String name;
        private final Set<Integer> chunks = new HashSet<>();

        private Flight(int number, int startSector, String name) {
            this.number = number;
            this.startSector = startSector;
            this.name = name;
        }

        public int number() {
            return number;
        }

        public int startSector() {
            return startSector;
        }

        public String name() {
            return name;
        }

        public int sectors() {
            return chunks.size();
        }

        /** Approximate, h:mm. */
        public String duration() {
            long minutes = Math.round(((sectors() - 1) * SECTOR_BYTES + SECTOR_BYTES / 2.0) / BYTES_PER_SECOND / 60);
            return String.format("%d:%02d", minutes / 60, minutes % 60);
        }
    }

    public interface Listener {
        void flightsChanged();

        void downloadProgress(long bytes);

        /** problem is null if the file was saved. */
        void downloadEnded(Path file, String problem);
    }

    private final Listener listener;
    private final Map<Integer, Flight> flights = new LinkedHashMap<>(); // by start sector
    private Path target;       // non-null while a download is wanted
    private Path partFile;
    private OutputStream out;  // non-null between start and end of the file
    private long bytes;

    public IgcFlights(Listener listener) {
        this.listener = listener;
    }

    public List<Flight> flights() {
        return new ArrayList<>(flights.values());
    }

    public void clear() {
        flights.clear();
        listener.flightsChanged();
    }

    public boolean isDownloading() {
        return target != null;
    }

    /** Get ready for a flight. The caller then asks the vario for it. */
    public void expectDownload(Path file) {
        cancel(null);
        target = file;
        bytes = 0;
    }

    /** Give up on the current download, if any. */
    public void cancel(String problem) {
        if (target != null) {
            end(problem);
        }
    }

    public void accept(String line) {
        if (line.startsWith("$BFH,")) {
            header(line);
        } else if (line.startsWith("$BFF,1*") && target != null) {
            start();
        } else if (line.startsWith("$BFF,2,") && out != null) {
            finish(line);
        } else if (out != null && !line.startsWith("$")) {
            write(line);
        }
    }

    private void header(String line) {
        int star = line.lastIndexOf('*');
        String[] f = line.substring(0, star < 0 ? line.length() : star).split(",", 6);
        try {
            int startSector = Integer.parseInt(f[4]);
            flights.computeIfAbsent(startSector, s -> new Flight(Integer.parseInt(f[2]), s, f[5]))
                    .chunks.add(Integer.parseInt(f[3]));
            listener.flightsChanged();
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            // unreadable sector header; leave it out
        }
    }

    private void start() {
        try {
            partFile = target.resolveSibling(target.getFileName() + ".part");
            out = new java.io.BufferedOutputStream(Files.newOutputStream(partFile));
        } catch (IOException e) {
            end("Cannot write " + partFile);
        }
    }

    private void write(String line) {
        byte[] data = (line + "\r\n").getBytes(StandardCharsets.ISO_8859_1);
        try {
            out.write(data);
            bytes += data.length;
            listener.downloadProgress(bytes);
        } catch (IOException e) {
            end("Cannot write " + partFile);
        }
    }

    private void finish(String line) {
        long expected;
        try {
            expected = Long.parseLong(line.substring("$BFF,2,".length(), line.lastIndexOf('*')));
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            expected = -1;
        }
        end(expected == bytes ? null : "Received " + bytes + " bytes but the vario sent " + expected
                + ". The file was not saved. Try again.");
    }

    private void end(String problem) {
        Path file = target;
        target = null;
        String result = problem;
        try {
            if (out != null) {
                out.close();
            }
            if (result == null && partFile != null) {
                Files.move(partFile, file, StandardCopyOption.REPLACE_EXISTING);
            } else if (partFile != null) {
                Files.deleteIfExists(partFile);
            }
        } catch (IOException e) {
            result = "Cannot save " + file + ": " + e.getMessage();
        }
        out = null;
        partFile = null;
        listener.downloadEnded(file, result);
    }

    /** A flight's name made safe to use as a file name. */
    public static String fileName(Flight f) {
        String name = f.name().replaceAll("[^A-Za-z0-9_.-]", "_");
        return name.toLowerCase(java.util.Locale.ROOT).endsWith(".igc") && name.length() > 4
                ? name : "flight_" + f.number() + ".igc";
    }
}
