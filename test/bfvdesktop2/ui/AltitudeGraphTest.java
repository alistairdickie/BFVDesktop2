package bfvdesktop2.ui;

import java.awt.image.BufferedImage;

/** Run main; it stops with an error if a check fails. */
public final class AltitudeGraphTest {

    public static void main(String[] args) {
        AltitudeGraph g = new AltitudeGraph();
        g.setSize(400, 300);
        g.setSeconds(60);
        check(g.shownCount() == 0, "empty");
        paint(g);

        feed(g, 1000, 0.2);
        check(Math.abs(g.shownCount() - 301) <= 1, "60 s at 5 a second, shown " + g.shownCount());
        g.setSeconds(10);
        check(Math.abs(g.shownCount() - 51) <= 1, "10 s at 5 a second");
        feed(g, 250, 0.02);
        check(Math.abs(g.shownCount() - 276) <= 1, "5 s at each rate, shown " + g.shownCount());

        feed(g, 40000, 0.02);
        g.setSeconds(AltitudeGraph.LONGEST_SECONDS);
        check(Math.abs(g.shownCount() - 30001) <= 1, "10 minutes at 50 a second, shown " + g.shownCount());
        long[] times = new long[40];
        for (int i = 0; i < times.length; i++) {
            long start = System.nanoTime();
            paint(g);
            times[i] = System.nanoTime() - start;
        }
        java.util.Arrays.sort(times, 20, 40); // the first half is warm-up
        long ms = times[30] / 1_000_000; // median of the rest
        check(ms < 50, "drawing the longest graph takes " + ms + " ms");
        g.clear();
        check(g.shownCount() == 0, "cleared");
        scrolls();
        System.out.println("AltitudeGraphTest passed (longest graph draws in " + ms + " ms)");
    }

    /** A step in altitude must move left by the same amount for every new reading. */
    private static void scrolls() {
        AltitudeGraph g = new AltitudeGraph();
        g.setSize(656, 300); // 600 pixels of graph for 60 s, so 2 pixels a reading
        for (int i = 0; i < 400; i++) {
            g.add(i < 390 ? 600 : 610, 0.2);
        }
        int before = edge(g);
        for (int i = 1; i <= 100; i++) {
            g.add(610, 0.2);
            check(before - edge(g) == 8 * i, "even scrolling after " + i);
        }
    }

    /** Where the raw line steps up, in quarter pixels: the leftmost raw-coloured point part way up. */
    private static int edge(AltitudeGraph g) {
        BufferedImage image = new BufferedImage(656 * 4, 300, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g2 = image.createGraphics();
        g2.scale(4, 1); // so the thin line covers whole pixels and keeps its colour
        g.paint(g2);
        for (int x = 60 * 4; x < 650 * 4; x++) {
            java.awt.Color c = new java.awt.Color(image.getRGB(x, 100));
            if (c.getRed() <= AltitudeGraph.RAW.getRed() + 5 && Math.abs(c.getRed() - c.getBlue()) < 10) {
                return x;
            }
        }
        throw new AssertionError("no step found");
    }

    private static void feed(AltitudeGraph g, int n, double interval) {
        for (int i = 0; i < n; i++) {
            g.add(600 + Math.sin(i / 50.0), interval);
        }
    }

    private static void paint(AltitudeGraph g) {
        g.paint(new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB).createGraphics());
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }
}
