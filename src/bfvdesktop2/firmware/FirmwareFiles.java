package bfvdesktop2.firmware;

import bfvdesktop2.AppInfo;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The firmware files in the "firmware updates" folder on GitHub, and in a folder
 * on this computer. A file from GitHub is downloaded into that folder when it is
 * first needed.
 *
 * GitHub names each file's contents with a SHA-1. That shows whether the local
 * file is the one on GitHub, and whether a download arrived undamaged.
 */
public final class FirmwareFiles {

    private static final int TIMEOUT_MS = 10000;
    private static final int LARGEST = 1_000_000;
    // Names with nothing that could lead out of the folder
    private static final Pattern FILE = Pattern.compile(
            "\"name\"\\s*:\\s*\"([\\w.() -]+\\.hex)\".*?\"sha\"\\s*:\\s*\"([0-9a-f]{40})\"", Pattern.DOTALL);

    /** @param sha its SHA-1 on GitHub, or null if it was listed from the local folder */
    public record Entry(String name, String sha) {
    }

    private final String address;
    private final Path folder;

    public FirmwareFiles(Path folder) {
        this(AppInfo.REPOSITORY_API, folder);
    }

    FirmwareFiles(String address, Path folder) {
        this.address = address;
        this.folder = folder;
    }

    /** The files on GitHub now. Takes a moment, so do not call it from the Swing thread. */
    public List<Entry> online() throws IOException {
        String json = new String(get("/contents/firmware%20updates", "application/vnd.github+json"),
                StandardCharsets.UTF_8);
        List<Entry> found = new ArrayList<>();
        Matcher m = FILE.matcher(json);
        while (m.find()) {
            found.add(new Entry(m.group(1), m.group(2)));
        }
        return found;
    }

    /** The files in the local folder. */
    public List<Entry> local() {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(f -> f.getFileName().toString()).filter(name -> name.toLowerCase(Locale.ROOT).endsWith(".hex")).sorted()
                    .map(name -> new Entry(name, null)).toList();
        } catch (IOException e) {
            return List.of(); // no such folder yet
        }
    }

    /**
     * The file in the local folder, downloaded first if needed. Never replaces a different file that has the same
     * name. Do not call it from the Swing thread.
     */
    public Path fetch(Entry entry) throws IOException {
        Path file = folder.resolve(entry.name());
        if (entry.sha() == null) {
            return file;
        }
        if (Files.exists(file)) {
            if (sha(Files.readAllBytes(file)).equals(entry.sha())) {
                return file;
            }
            throw new IOException("Your firmware folder has a different file with this name. Rename or move it, or list "
                    + "the local folder to use it.");
        }
        byte[] bytes = get("/git/blobs/" + entry.sha(), "application/vnd.github.raw+json");
        if (!sha(bytes).equals(entry.sha())) {
            throw new IOException("The download was damaged. Try again.");
        }
        Files.createDirectories(folder);
        Path part = folder.resolve(entry.name() + ".part");
        Files.write(part, bytes);
        Files.move(part, file);
        return file;
    }

    /** The name Git gives to a file with these contents. */
    static String sha(byte[] bytes) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-1");
            sha.update(("blob " + bytes.length + "\0").getBytes(StandardCharsets.ISO_8859_1));
            return HexFormat.of().formatHex(sha.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
    }

    private byte[] get(String path, String type) throws IOException {
        HttpURLConnection link = (HttpURLConnection) URI.create(address + path).toURL().openConnection();
        try {
            link.setRequestProperty("User-Agent", AppInfo.NAME);
            link.setRequestProperty("Accept", type);
            link.setConnectTimeout(TIMEOUT_MS);
            link.setReadTimeout(TIMEOUT_MS);
            int code = link.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException(code == 404 ? "GitHub has no firmware there."
                        : code == 403 || code == 429 ? "GitHub is limiting requests. Try again in an hour."
                        : "GitHub answered with code " + code + ".");
            }
            try (InputStream in = link.getInputStream()) {
                byte[] bytes = in.readNBytes(LARGEST + 1);
                if (bytes.length > LARGEST) {
                    throw new IOException("GitHub sent more than expected.");
                }
                return bytes;
            }
        } finally {
            link.disconnect();
        }
    }
}
