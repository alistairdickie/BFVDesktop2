package bfvdesktop2;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Asks GitHub which release is the latest. It only follows the "latest release"
 * link, whose answer names the version, and sends nothing about the user or the vario.
 */
public final class UpdateCheck {

    private static final int TIMEOUT_MS = 10000;
    private static final Pattern RELEASE = Pattern.compile(".*/releases/tag/v(\\d+\\.\\d+\\.\\d+)");

    private UpdateCheck() {
    }

    /** The latest release's version, such as "2.1.0". Takes a moment, so do not call it from the Swing thread. */
    public static String latest() throws IOException {
        return latest(AppInfo.RELEASES_URL + "/latest");
    }

    static String latest(String address) throws IOException {
        HttpURLConnection link = (HttpURLConnection) URI.create(address).toURL().openConnection();
        try {
            link.setInstanceFollowRedirects(false); // where it leads is the answer
            link.setRequestMethod("HEAD");
            link.setRequestProperty("User-Agent", AppInfo.NAME);
            link.setConnectTimeout(TIMEOUT_MS);
            link.setReadTimeout(TIMEOUT_MS);
            int code = link.getResponseCode();
            String to = link.getHeaderField("Location");
            Matcher release = RELEASE.matcher(to == null ? "" : to);
            if (!release.matches()) {
                throw new IOException("GitHub did not name a release (code " + code + ")");
            }
            return release.group(1);
        } finally {
            link.disconnect();
        }
    }

    /** True if version a is later than version b. */
    public static boolean isNewer(String a, String b) {
        return Arrays.compare(numbers(a), numbers(b)) > 0;
    }

    private static int[] numbers(String version) {
        return Arrays.stream(version.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }

    /** The web address of the download for this computer. */
    public static String download(String version) {
        return download(version, System.getProperty("os.name"), System.getProperty("os.arch"),
                System.getProperty("jpackage.app-path") != null);
    }

    /** @param installed false if the app was started from its .jar. The file names are set in Package.java. */
    static String download(String version, String os, String processor, boolean installed) {
        String system = os.toLowerCase(Locale.ROOT);
        String ending = !installed ? ".jar" : system.startsWith("windows") ? "-windows.exe"
                : !system.startsWith("mac") ? "-linux.deb"
                : processor.equals("aarch64") ? "-mac-apple-silicon.dmg" : "-mac-intel.dmg";
        return AppInfo.RELEASES_URL + "/download/v" + version + "/" + AppInfo.NAME + "-" + version + ending;
    }
}
