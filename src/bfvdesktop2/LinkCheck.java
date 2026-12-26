package bfvdesktop2;

import bfvdesktop2.device.Setting;
import bfvdesktop2.device.Settings;
import bfvdesktop2.device.Vario;
import bfvdesktop2.link.UsbPorts;

import javax.swing.SwingUtilities;

/**
 * Console check without the window: lists the USB ports, connects, and prints
 * the version and settings. Changes nothing on the vario.
 * Optional arguments: baud rate, then port name.
 */
public final class LinkCheck {

    private static final int WAIT_MS = 12000;

    private static Vario vario;
    private static int lines;

    public static void main(String[] args) throws Exception {
        int baud = args.length > 0 ? Integer.parseInt(args[0]) : 115200;
        String port = args.length > 1 ? args[1] : null;
        System.out.println("Ports: " + UsbPorts.list());

        SwingUtilities.invokeAndWait(() -> {
            vario = new Vario(new Vario.Listener() {
                private String last = "";

                @Override
                public void varioChanged() {
                    if (vario != null && !vario.status().equals(last)) {
                        last = vario.status();
                        System.out.println("Status: " + last);
                    }
                }

                @Override
                public void altitudeReceived() {
                }

                @Override
                public void lineReceived(String line) {
                    if (lines++ < 12) {
                        System.out.println("  < " + line);
                    }
                }

                @Override
                public void lineSent(String line) {
                    System.out.println("  > " + line);
                }
            });
            vario.connect(port, baud);
        });

        boolean[] done = {false};
        for (long end = System.currentTimeMillis() + WAIT_MS; !done[0] && System.currentTimeMillis() < end; ) {
            Thread.sleep(100);
            SwingUtilities.invokeAndWait(() -> done[0] = vario.settings() != null && vario.version() != null);
        }
        SwingUtilities.invokeAndWait(() -> {
            if (done[0]) {
                System.out.println("Firmware: " + vario.version());
                for (Setting s : Settings.ALL) {
                    String text = s.showRaw(vario.settings().values().get(s.code()));
                    System.out.printf("%s %-26s %s%n", s.code(), s.name(), text);
                }
            }
            System.out.println("Lines received: " + lines);
            vario.disconnect();
        });
        System.exit(done[0] ? 0 : 1);
    }
}
