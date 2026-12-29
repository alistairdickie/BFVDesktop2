package bfvdesktop2.firmware;

import bfvdesktop2.device.FirmwareVersion;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

/** Checks the firmware files and their download. Needs no vario and no internet. Run it from the project folder. */
public final class FirmwareTest {

    private static final Path PUBLISHED = Path.of("firmware updates");

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("firmware");
        try {
            published();
            damaged(temp);
            savedCopy(temp);
            packets();
            names();
            download(temp.resolve("local"));
        } finally {
            try (Stream<Path> all = Files.walk(temp)) {
                all.sorted((a, b) -> b.compareTo(a)).forEach(p -> p.toFile().delete());
            }
        }
        System.out.println("FirmwareTest passed");
    }

    /** Every file in "firmware updates" can be used by the app. */
    private static void published() throws IOException {
        List<Path> files;
        try (Stream<Path> all = Files.list(PUBLISHED)) {
            files = all.filter(f -> f.toString().endsWith(".hex")
                    && !f.toString().contains(" copy ")).toList(); // copies saved from a vario are not published
        }
        check(!files.isEmpty(), "there is firmware");
        String history = Files.readString(PUBLISHED.resolve("VERSION_HISTORY.md"));
        String button = Files.readString(PUBLISHED.resolve("VERSION_HISTORY_BUTTON.md")); // numbered separately
        for (Path f : files) {
            List<Integer> pages = FirmwareImage.read(f).pages();
            check(pages.get(0) == 0 && pages.get(pages.size() - 1) == FirmwareImage.PAGES - 1, "pages of " + f);
            FirmwareVersion v = FirmwareVersion.fromFileName(f.getFileName().toString());
            check(v != null && v.supported(), "name of " + f);
            check((v.model() == 8 ? button : history).contains("\n## " + v.minor() % 100 + " ("), "no version history for " + f);
            check(loads(f, v.minor()), "the version inside is not the one in the name of " + f);
            check(!holdsBootloader(f), "the bootloader must not be published, but it is in " + f);
        }
    }

    /** True if the firmware has an instruction that loads this number, as it does to print its version. */
    private static boolean loads(Path file, int number) throws IOException {
        FirmwareImage image = FirmwareImage.read(file);
        for (int page : image.pages()) {
            byte[] b = image.page(page);
            for (int i = 0; i < b.length - 3; i += 2) {
                if (b[i] == (byte) 0x80 && b[i + 1] == 0x30 // li a0, number
                        && (b[i + 2] & 0xFF | (b[i + 3] & 0xFF) << 8) == number) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean holdsBootloader(Path file) throws IOException {
        boolean mainFlash = false;
        for (String line : Files.readAllLines(file)) {
            if (line.startsWith("04", 7)) {
                mainFlash = line.startsWith("1D00", 9);
            } else if (mainFlash && line.startsWith("00", 7)
                    && Integer.parseInt(line.substring(3, 7), 16) >= FirmwareImage.BOOTLOADER) {
                return true;
            }
        }
        return false;
    }

    private static void damaged(Path temp) throws IOException {
        List<String> lines = Files.readAllLines(published("BTH_USB_23.1.478.hex"));
        Path file = temp.resolve("damaged.hex");
        Files.write(file, lines.subList(0, lines.size() - 1));
        check(fails(file), "incomplete file");
        String line = lines.get(200);
        lines.set(200, line.substring(0, 12) + (line.charAt(12) == '0' ? '1' : '0') + line.substring(13));
        Files.write(file, lines);
        check(fails(file), "changed digit");
    }

    /** A copy read from a vario gives back the same firmware, settings included. */
    private static void savedCopy(Path temp) throws IOException {
        FirmwareImage image = FirmwareImage.read(published("BTH_USB_23.1.478.hex"));
        byte[] flash = new byte[FirmwareImage.BOOTLOADER];
        for (int page = 0; page < FirmwareImage.PAGES; page++) {
            System.arraycopy(image.page(page), 0, flash, page * FirmwareImage.PAGE, FirmwareImage.PAGE);
        }
        flash[0x6000] = 0x35; // a setting
        Path file = temp.resolve("copy.hex");
        FirmwareImage.save(flash, file);
        FirmwareImage copy = FirmwareImage.read(file);
        check(copy.pages().size() == FirmwareImage.PAGES, "a copy has every page");
        for (int page = 0; page < FirmwareImage.PAGES; page++) {
            check(Arrays.equals(copy.page(page), Arrays.copyOfRange(flash, page * FirmwareImage.PAGE,
                    (page + 1) * FirmwareImage.PAGE)), "copied page " + page);
        }
    }

    private static void packets() {
        check(hex(Bootloader.packet(0x01, 0x1000, new byte[0])).equals("0010000101ee"), "erase");
        check(hex(Bootloader.packet(0x41, 0x6000, new byte[0])).equals("00600041015e"), "read");
        for (int address : new int[]{0x1001, FirmwareImage.BOOTLOADER, -256}) {
            try {
                Bootloader.packet(0x01, address, new byte[0]);
            } catch (IllegalArgumentException e) {
                continue;
            }
            throw new AssertionError("accepted address " + address);
        }
    }

    private static void names() {
        FirmwareVersion v = FirmwareVersion.fromFileName("USB_TTL_GPS_IGC_22.2.678.hex");
        check(v.equals(FirmwareVersion.parse("BFV 22.2 678")), "version in a name");
        check(FirmwareVersion.fromFileName("Bluefly 22.2.479 copy 2026-12-29.hex").minor() == 479, "name of a copy");
        check(FirmwareVersion.fromFileName("firmware.hex") == null, "name without a version");
        check(v.fits(FirmwareVersion.parse("BFV 22.2 661")), "older firmware, same vario");
        check(!v.fits(FirmwareVersion.parse("BFV 23.1 678")), "other hardware");
        check(!v.fits(FirmwareVersion.parse("BFV 22.2 578")), "other model");
    }

    private static void download(Path folder) throws IOException {
        byte[] file = Files.readAllBytes(published("TTL_GPS_22.2.278.hex"));
        String sha = FirmwareFiles.sha(file);
        check(FirmwareFiles.sha("hello\n".getBytes(StandardCharsets.US_ASCII))
                .equals("ce013625030ba8dba906f756967f9e9ca394464a"), "Git's name for a file");
        String wrong = "0".repeat(40);
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        serve(server, "/contents/", ("[{\"name\":\"README.md\",\"sha\":\"" + wrong + "\"},{\"name\":\"A_22.2.278.hex\","
                + "\"path\":\"firmware updates/A_22.2.278.hex\",\"sha\":\"" + sha + "\"},"
                + "{\"name\":\"../B.hex\",\"sha\":\"" + sha + "\"}]").getBytes(StandardCharsets.UTF_8));
        serve(server, "/git/blobs/", file);
        server.start();
        FirmwareFiles files = new FirmwareFiles("http://127.0.0.1:" + server.getAddress().getPort(), folder);
        List<FirmwareFiles.Entry> found;
        try {
            check(files.local().isEmpty(), "nothing in the folder yet");
            found = files.online();
            check(found.equals(List.of(new FirmwareFiles.Entry("A_22.2.278.hex", sha))), "list: " + found);
            check(Arrays.equals(Files.readAllBytes(files.fetch(found.get(0))), file), "download");
            try {
                files.fetch(new FirmwareFiles.Entry("C.hex", wrong));
                throw new AssertionError("accepted a damaged download");
            } catch (IOException e) {
                check(files.local().size() == 1, "damaged download not kept");
            }
        } finally {
            server.stop(0);
        }
        check(Files.exists(files.fetch(found.get(0))), "used again without the internet");
        check(Files.exists(files.fetch(files.local().get(0))), "used from the local list");
        Path own = folder.resolve("A_22.2.278.hex");
        Files.writeString(own, "my own build");
        try {
            files.fetch(found.get(0));
            throw new AssertionError("used a different file with the same name");
        } catch (IOException e) {
            check(Files.readString(own).equals("my own build"), "a different file is not replaced");
        }
    }

    private static void serve(HttpServer server, String path, byte[] answer) {
        server.createContext(path, e -> {
            e.sendResponseHeaders(200, answer.length);
            e.getResponseBody().write(answer);
            e.close();
        });
    }

    private static Path published(String name) {
        return PUBLISHED.resolve(name);
    }

    private static boolean fails(Path file) {
        try {
            FirmwareImage.read(file);
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
