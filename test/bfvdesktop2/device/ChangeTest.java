package bfvdesktop2.device;

import bfvdesktop2.link.SerialLink;

import javax.swing.SwingUtilities;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Changes settings on a stand-in for a vario. Run from DeviceTest. */
final class ChangeTest {

    private static final int WAIT_MS = 12000;

    private ChangeTest() {
    }

    static void run() throws Exception {
        Map<String, String> file = Map.of("BBZ", "1", "BZT", "100", "BFL", "50", "BOL", "50", "BFQ", "1100");

        // with these the buzzer never stops, even when the vario is still
        FakeVario buzzing = new FakeVario();
        buzzing.buzzing = true;
        Vario v = change(buzzing, file);
        check(buzzing.settings.entrySet().containsAll(file.entrySet()), "the vario has the settings");
        check(result(v, file).equals("{}") && v.status().contains("confirmed"), "buzzing: " + v.status() + result(v, file));

        FakeVario losing = new FakeVario();
        losing.lose.add("BFQ");
        v = change(losing, file);
        check(result(v, file).equals("{}") && v.status().contains("confirmed"), "lost once: " + v.status());

        FakeVario refusing = new FakeVario();
        refusing.refuse = "BFQ";
        v = change(refusing, file);
        check(result(v, file).equals("{BFQ=red}") && v.status().endsWith("accept: BFQ"), "refused: " + v.status());
        refusing.refuse = "";
        refusing.settings.put("BFQ", "1100");
        SwingUtilities.invokeAndWait(v::readSettings);
        await(v);
        check(result(v, file).equals("{}"), "red goes once the vario reports the value");

        FakeVario silent = new FakeVario();
        silent.silent = true;
        v = change(silent, file);
        check(!result(v, file).contains("red") && result(v, file).contains("yellow"), "no answer is not a refusal");
        silent.silent = false;
        SwingUtilities.invokeAndWait(v::readSettings);
        await(v);
        check(result(v, file).equals("{}"), "Read again confirms them");
    }

    private static Vario change(FakeVario fake, Map<String, String> values) throws Exception {
        Vario v = new Vario(new Vario.Listener() {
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
        fake.app = v;
        SwingUtilities.invokeAndWait(() -> {
            v.attach(fake);
            v.handleLine("BFV 22.2 479");
            v.change(values);
        });
        await(v);
        return v;
    }

    /** Wait until it has stopped sending and asking. */
    private static void await(Vario v) throws Exception {
        int idle = 0;
        for (long end = System.currentTimeMillis() + WAIT_MS; idle < 4 && System.currentTimeMillis() < end; ) {
            Thread.sleep(100);
            boolean[] busy = {false};
            SwingUtilities.invokeAndWait(() -> busy[0] = v.isAsking() || v.status().startsWith("Sending"));
            idle = busy[0] ? 0 : idle + 1;
        }
        check(idle == 4, "never finished: " + v.status());
    }

    /** The colours of the settings, leaving out those with none. */
    private static String result(Vario v, Map<String, String> values) {
        Map<String, String> colours = new TreeMap<>();
        for (String code : values.keySet()) {
            if (v.unconfirmed(code) != null) {
                colours.put(code, "yellow");
            } else if (v.hasFailed(code)) {
                colours.put(code, "red");
            }
        }
        return colours.toString();
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    /** Behaves as doTasks() and bluefly_main_loop() in the firmware do: no report until the sound stops. */
    private static final class FakeVario extends SerialLink {
        final Map<String, String> settings = new LinkedHashMap<>();
        final Set<String> lose = new HashSet<>(); // the first command for each is lost
        String refuse = "";
        boolean buzzing;
        boolean silent;
        Vario app;
        private boolean reportDue;

        FakeVario() {
            super(null, 115200, null);
            for (Setting s : Settings.ALL) {
                settings.put(s.code(), s.kind() == Setting.Kind.TEXT ? "NKN" : Integer.toString(s.defaultRaw()));
            }
        }

        @Override
        public boolean sendLine(String line) {
            String code = line.substring(1, 4);
            if (code.equals("BST")) {
                reportDue = true;
            } else if (settings.containsKey(code) && !lose.remove(code) && !code.equals(refuse)) {
                settings.put(code, line.substring(5, line.length() - 1));
            }
            if (reportDue && !silent && (!buzzing || code.equals("BSD"))) {
                reportDue = false;
                String keys = "BST " + String.join(" ", settings.keySet());
                String values = "SET 13622 " + String.join(" ", settings.values());
                SwingUtilities.invokeLater(() -> {
                    app.handleLine(keys);
                    app.handleLine(values);
                });
            }
            return true;
        }
    }
}
