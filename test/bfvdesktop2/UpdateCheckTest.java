package bfvdesktop2;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;

/** Checks the update check against a small web server on this computer. Uses no internet. */
public final class UpdateCheckTest {

    public static void main(String[] args) throws Exception {
        check(UpdateCheck.isNewer("2.1.10", "2.1.9") && UpdateCheck.isNewer("3.0.0", "2.9.9"), "newer");
        check(!UpdateCheck.isNewer("2.1.1", "2.1.1") && !UpdateCheck.isNewer("2.1.1", "2.2.0"), "not newer");

        String at = "https://github.com/alistairdickie/BFVDesktop2/releases/download/v2.3.4/BFVDesktop2-2.3.4";
        check(UpdateCheck.download("2.3.4", "Windows 11", "amd64", true).equals(at + "-windows.exe"), "Windows");
        check(UpdateCheck.download("2.3.4", "Mac OS X", "aarch64", true).equals(at + "-mac-apple-silicon.dmg"), "Mac");
        check(UpdateCheck.download("2.3.4", "Mac OS X", "x86_64", true).equals(at + "-mac-intel.dmg"), "Intel Mac");
        check(UpdateCheck.download("2.3.4", "Linux", "amd64", true).equals(at + "-linux.deb"), "Linux");
        check(UpdateCheck.download("2.3.4", "Linux", "amd64", false).equals(at + ".jar"), "jar");

        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        String here = "http://127.0.0.1:" + server.getAddress().getPort();
        redirect(server, "/latest", here + "/releases/tag/v2.3.4");
        redirect(server, "/none", here + "/releases"); // what GitHub does when nothing is released
        redirect(server, "/odd", here + "/releases/tag/v2.3.4-beta");
        server.start();
        try {
            check(UpdateCheck.latest(here + "/latest").equals("2.3.4"), "latest release");
            for (String bad : new String[]{"/none", "/odd", "/missing"}) {
                check(fails(here + bad), bad);
            }
        } finally {
            server.stop(0);
        }
        check(fails(here + "/latest"), "no connection");
        System.out.println("UpdateCheckTest passed");
    }

    private static void redirect(HttpServer server, String path, String to) {
        server.createContext(path, e -> {
            e.getResponseHeaders().add("Location", to);
            e.sendResponseHeaders(302, -1);
            e.close();
        });
    }

    private static boolean fails(String address) {
        try {
            UpdateCheck.latest(address);
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
