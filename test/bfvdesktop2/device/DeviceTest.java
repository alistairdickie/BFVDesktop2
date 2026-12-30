package bfvdesktop2.device;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Run main; it stops with an error if a check fails. */
public final class DeviceTest {

    // from printSettings() and defaultSettings[] in BlueFlyVario_v22.X/settings.c
    private static final String KEYS = "BST BFK BFL BFP BAC BAD BTH BFQ BFI BSQ BSI BFS BOL BOS BRM BVL BOM BOF "
            + "BQH BRB BPT BUR BLD BR2 BHV BHT BBZ BZT BSM BUP BTT BDM BQS BGL BSN BFN BMP BDC BAM BPN";
    private static final String VALUES = "SET 13622 100 20 1 1 1 180 1000 100 400 100 200 5 190 100 1000 1 5 "
            + "21325 51 1 0 0 624 20 3600 0 60 100 0 2000 0 0 1 0 0 50 100 0 ";

    public static void main(String[] args) throws Exception {
        for (int model = 2; model <= 8; model++) { // as built by the firmware's settings.h
            check(FirmwareVersion.parse("BFV 22.1 " + model + "79").hasIgc() == (model == 5 || model == 6),
                    "IGC flights on model " + model);
        }
        FirmwareVersion v = FirmwareVersion.parse("BFV 22.2 479");
        check(v != null && v.supported() && v.model() == 4, "version");
        check(FirmwareVersion.parse("BFV 12") == null, "old version format");
        check(!FirmwareVersion.parse("BFV 12.1 38").supported(), "old version not supported");

        SettingsReport r = SettingsReport.parse(KEYS, VALUES + "\"NKN\"");
        check(r != null && r.values().size() == 39, "39 settings");
        Set<String> codes = new HashSet<>();
        for (Setting s : Settings.ALL) {
            check(codes.add(s.code()), "duplicate " + s.code());
            if (s.kind() != Setting.Kind.TEXT) {
                check(r.raw(s.code()) == Settings.defaultRaw(s, v), "default of " + s.code());
            }
        }
        check(codes.equals(r.values().keySet()), "app and firmware have the same settings");

        check(name(KEYS, VALUES + "\"Jo van Berg\"").equals("Jo van Berg"), "name with spaces");
        check(name(KEYS, VALUES + "\"\"").isEmpty(), "empty name");
        check(SettingsReport.parse(KEYS, "SET 13622 100 20") == null, "line cut short");

        check(show("BFL", 29).equals("0.29"), "decimal");
        check(show("BQH", 21325).equals("101325"), "QNH");
        check(show("BHT", 65535).equals("65535"), "above 32767");
        check(show("BFP", 0).equals("off"), "on/off");

        for (Setting x : Settings.ALL) { // everything shown can be typed back unchanged
            if (x.kind() != Setting.Kind.TEXT) {
                String raw = r.values().get(x.code());
                check(x.parse(x.show(Integer.parseInt(raw))).equals(raw), "round trip " + x.code());
                check(x.parse(x.showRaw(raw)).equals(raw), "round trip with unit " + x.code());
            }
        }
        check(parse("BFL", "0.29").equals("29"), "0.29 is not cut to 28");
        check(parse("BFL", "0,29").equals("29"), "decimal comma");
        check(parse("BRB", "115200").equals("51") && parse("BR2", "9600").equals("624"), "baud");
        check(parse("BOM", "8 Serial bridge").equals("8"), "choice");
        for (String bad : new String[]{"", "abc", "-1", "10.01", "NaN", "1e99"}) {
            check(refused("BFL", bad), "refuse " + bad);
        }
        check(refused("BOM", "7"), "mode 7 is not in the firmware");
        check(refused("BPN", "a*b") && refused("BPN", "x".repeat(56)) && !refused("BPN", "x".repeat(55)), "name");
        check(refused("BRB", "0") && refused("BFQ", "99999999999"), "out of range");

        SettingsFile.Loaded file = SettingsFile.parse(SettingsFile.format(v, r));
        check(file.values().equals(r.values()) && file.problems().isEmpty(), "settings file round trip");
        file = SettingsFile.parse("BFL=5000\nXYZ=1\nBFQ=900\r\n");
        check(file.problems().size() == 2 && file.values().equals(java.util.Map.of("BFQ", "900")), "bad file lines");

        javax.swing.SwingUtilities.invokeAndWait(DeviceTest::lostVersion);
        check(!Settings.canChange(Settings.find("BFP"), FirmwareVersion.parse("BFV 26.1 879")), "BFP on v26");
        ChangeTest.run();

        LiveData d = new LiveData();
        check(d.accept("$LK8EX1,93825,99999,-1,27.0,3.81,*0C"), "LK8EX1 from a real vario");
        check(near(d.altitude(), 643.6, 1) && near(d.vario(), -0.01, 1e-9) && near(d.volts(), 3.81, 1e-9), "LK8EX1 values");
        check(!d.accept("$LK8EX1,93826,99999,-1,27.0,3.81,*0C"), "bad checksum");
        climbs(0.02);
        climbs(0.1);
        climbs(0.2);
        d = new LiveData();
        check(d.accept("PRS 18BCD") && near(d.altitude(), 0, 0.01), "PRS at sea level");
        check(!d.accept("BAT 0ED8") && near(d.volts(), 3.8, 1e-9), "BAT");
        check(!d.accept("PRS") && !d.accept("$*") && !d.accept(""), "damaged lines");
        for (String body : new String[]{"BFV,101325,150,21.50,80,", "BFX,101325.00,150,21.50,80,,3.90,"}) {
            d = new LiveData();
            check(d.accept(sentence(body)) && near(d.vario(), 1.5, 1e-9) && d.percent() == 80, body);
        }
        check(near(d.volts(), 3.9, 1e-9), "BFX volts");
        check(d.accept(sentence("LXWP0,N,,812.5,-1.25,,,,,,,,")) && d.altitude() == 812.5, "LXWP0");

        gps();
        igc();
        System.out.println("DeviceTest passed");
    }

    private static void gps() {
        GpsData g = new GpsData();
        check(!g.isArriving(0), "no GPS yet");
        g.accept("PRS 18BCD", 0);
        g.accept(sentence("LK8EX1,93825,99999,-1,27.0,3.81,"), 0);
        g.accept("$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*00", 0);
        check(!g.isArriving(0), "vario output and damaged sentences are not GPS");

        g.accept("$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47", 1000); // a published example
        check(g.isArriving(1000) && g.time().equals("12:35:19") && g.inView(1000) == -1, "GGA");
        check(g.isArriving(6000) && !g.isArriving(6001), "GPS stopped");

        feed(g, 1000, "GNRMC,,V,,,,,,,,,,N", "GNGSA,A,1,,,,,,,,,,,,,,,");
        check(g.fix() == GpsData.Fix.NONE && g.time().equals("12:35:19"), "no fix");
        feed(g, 2000, "GNRMC,010203.000,A,,,,,,,271226,,,A", "GNGSA,A,2,05,,,,,,,,,,,,3.0,2.0,1.0");
        check(g.fix() == GpsData.Fix.TWO_D && g.time().equals("01:02:03"), "2D fix");
        feed(g, 3000, "GNGGA,010204.000,,,,,1,7,,,,,,,", "GPGSA,A,3,05,,,,,,,,,,,,2.0,1.0,1.0", "GLGSA,A,1,,,,,,,,,,,,,,");
        check(g.fix() == GpsData.Fix.THREE_D, "3D fix, though one system is not used");
        feed(g, 4000, "GNGGA,010205.000,,,,,0,0,,,,,,,");
        check(g.fix() == GpsData.Fix.NONE, "lost the fix");

        feed(g, 5000, "GPGSV,2,1,05,21,70,100,41,05,50,200,,07,10,300,18,09,05,010,22", "GPGSV,2,2,05,30,45,120,35",
                "GLGSV,1,1,01,65,40,050,28");
        check(g.inView(5000) == 6 && g.satellites(5000).size() == 6, "satellites of two systems");
        check(g.satellites(5000).iterator().next().equals(new GpsData.Satellite("GPS", 5, -1)), "in view, not received");
        check(g.satellites(5000).contains(new GpsData.Satellite("GPS", 21, 41))
                && g.satellites(5000).contains(new GpsData.Satellite("GLONASS", 65, 28)), "signals");
        feed(g, 6000, "GPGSV,2,1,08,01,70,100,10,02,50,200,10,03,10,300,10,04,05,010,10");
        feed(g, 6000, "GPGSV,3,3,09,30,45,120,35");
        check(g.inView(6000) == 6, "incomplete sets are ignored");
        feed(g, 9000, "GPGSV,1,1,00");
        check(g.inView(9000) == 1, "none in view of one system");
        check(g.inView(10001) == 0 && g.satellites(10001).isEmpty(), "a system that stopped being reported");
        feed(g, 11000, "GPGSV,1,1,01,21,70,100,41,1", "GPGSV,1,1,01,21,70,100,44,8");
        check(g.inView(11000) == 1 && g.satellites(11000).equals(java.util.List.of(new GpsData.Satellite("GPS", 21, 44))),
                "one satellite on two bands");
    }

    private static void feed(GpsData g, long now, String... bodies) {
        for (String body : bodies) {
            g.accept(sentence(body), now);
        }
    }

    private static String[] ended;

    private static void igc() throws Exception {
        IgcFlights igc = new IgcFlights(new IgcFlights.Listener() {
            @Override
            public void flightsChanged() {
            }

            @Override
            public void downloadProgress(long bytes) {
            }

            @Override
            public void downloadEnded(java.nio.file.Path file, String problem) {
                ended = new String[]{problem};
            }
        });
        igc.accept("$BFH,3,1,0,3,BFV261226_010203.igc*");
        igc.accept("$BFH,4,1,1,3,BFV261226_010203.igc*");
        igc.accept("$BFH,5,2,0,5,../x.igc*");
        igc.accept("$BFH,bad*");
        check(igc.flights().size() == 2 && igc.flights().get(0).sectors() == 2, "flights from sectors");
        check(!IgcFlights.fileName(igc.flights().get(1)).contains("/"), "safe file name");

        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("bfvtest");
        java.nio.file.Path file = dir.resolve("a.igc");
        igc.expectDownload(file);
        for (String line : new String[]{"noise", "$BFF,1*", "AXBF012", "$XCTOD,1*00", "B1", "$BFF,2,13*"}) {
            igc.accept(line);
        }
        check(ended[0] == null && java.nio.file.Files.readString(file).equals("AXBF012\r\nB1\r\n"), "download");
        java.nio.file.Path bad = dir.resolve("b.igc");
        igc.expectDownload(bad);
        for (String line : new String[]{"$BFF,1*", "B1", "$BFF,2,99*"}) {
            igc.accept(line);
        }
        check(ended[0] != null && !java.nio.file.Files.exists(bad), "short download is not kept");
        java.nio.file.Files.delete(file);
        java.nio.file.Files.delete(dir); // fails if a .part file was left behind
    }

    private static String sentence(String body) {
        return String.format("$%s*%02X", body, LiveData.checksum(body));
    }

    /** Pressure alone must give the climb rate, soon after it changes and with realistic noise. */
    private static void climbs(double interval) {
        LiveData d = new LiveData();
        d.configure(101325, interval, 0.1);
        java.util.Random random = new java.util.Random(1);
        double altitude = 600;
        for (double rate : new double[]{0, 2, -3, 0}) {
            double sum = 0;
            int n = 0;
            for (double t = 0; t < 20; t += interval) {
                altitude += rate * interval;
                double pascals = 101325 * Math.pow(1 - (altitude + random.nextGaussian() * 0.11) / 44301.59796, 1 / 0.190284);
                check(d.accept(String.format("PRS %X", Math.round(pascals))), "PRS");
                d.accept(sentence("GNRMC,010203.000,A,,,,,,,271226,,,A")); // GPS in between must not disturb it
                if (t >= 8) {
                    check(near(d.vario(), rate, 0.5), "climb " + rate + " every " + interval + " s: " + d.vario());
                    sum += d.vario();
                    n++;
                }
            }
            check(near(sum / n, rate, 0.05), "average climb " + rate + ": " + sum / n);
        }
        double before = d.altitude();
        d.configure(102325, interval, 0.1);
        d.accept("PRS 18000");
        d.accept("PRS 18000");
        check(d.altitude() != before && near(d.vario(), 0, 0.01), "a new QNH is not a climb");
        d.accept(sentence("BFV,101325,150,21.50,80,"));
        check(near(d.vario(), 1.5, 1e-9), "the vario's own climb rate is used if it sends one");
    }

    /** If the version line is damaged as the port opens, the app must ask again, not wait for ever. */
    private static void lostVersion() {
        Vario vario = new Vario(new Vario.Listener() {
            @Override
            public void varioChanged() {
            }

            @Override
            public void altitudeReceived() {
            }

            @Override
            public void lineReceived(String line) {
            }

            @Override
            public void lineSent(String line) {
            }
        });
        vario.readSettingsSoon();
        vario.handleLine("V 22.2 479");
        vario.handleLine(KEYS);
        vario.handleLine(VALUES + "\"NKN\"");
        check(vario.settings() != null && vario.version() == null && vario.isAsking(), "ask again for a lost version");
        vario.handleLine("BFV 22.2 479");
        vario.handleLine(KEYS);
        vario.handleLine(VALUES + "\"NKN\"");
        check(vario.version() != null && !vario.isAsking(), "stop asking once the version is known");
    }

    private static boolean near(double a, double b, double within) {
        return Math.abs(a - b) <= within;
    }

    private static String parse(String code, String typed) {
        return Settings.find(code).parse(typed);
    }

    private static boolean refused(String code, String typed) {
        try {
            parse(code, typed);
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static String name(String keys, String values) {
        return SettingsReport.parse(keys, values).values().get("BPN");
    }

    private static String show(String code, int raw) {
        List<Setting> found = Settings.ALL.stream().filter(s -> s.code().equals(code)).toList();
        return found.get(0).show(raw);
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
