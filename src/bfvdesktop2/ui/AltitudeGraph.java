package bfvdesktop2.ui;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.Locale;

/**
 * Scrolling graph of altitude over the last few seconds or minutes, newest at
 * the right: as received, and smoothed.
 *
 * Readings are placed by the vario's own output interval, never by when they
 * arrive, because USB delivers them at uneven times.
 *
 * Between readings the graph glides: frame() moves its right edge along the
 * vario's clock at a steady speed, a little behind the newest reading so that
 * the next one arrives before it is needed.
 */
final class AltitudeGraph extends JComponent {

    static final int LONGEST_SECONDS = 600;
    static final String RAW = "raw"; // colours in the theme
    static final String SMOOTH = "smooth";

    private static final int CAPACITY = LONGEST_SECONDS * 50 + 100; // the vario sends at most 50 a second
    private static final int STATS_SAMPLES = 100;
    private static final double DAMPING = 0.05; // share of each new altitude in the smoothed one
    private static final double SMALLEST_RANGE = 1.0; // metres
    private static final double SPARE_SECONDS = 0.1; // how late a reading can be without a pause
    private static final double LOST_SECONDS = 1.5;  // too far from the readings to catch up smoothly
    private static final double NUDGE = 0.5;         // change in speed for each second out of place
    private static final double LEARN = 0.06;        // how fast it learns that the vario's clock differs
    private static final double EASE_SECONDS = 0.25; // for changes in the altitude scale
    private static final double SMALLEST_MOVE = 0.2; // pixels worth drawing again for
    private static final int LEFT = 55;
    private static final int BELOW = 20;

    private final double[] raw = new double[CAPACITY];
    private final double[] smooth = new double[CAPACITY];
    private final double[] times = new double[CAPACITY]; // seconds, on the vario's clock
    private int count; // altitudes received since clear()
    private int seconds = 60;

    private double edge = Double.NaN; // time at the right edge, or NaN for the newest reading
    private double behind;            // seconds from where the edge should have been at the last reading
    private double drift;             // learned difference in speed between the two clocks
    private double drawnEdge = Double.NaN;
    private double easing;            // seconds since the scale was last eased
    private double bottom = Double.NaN; // the altitude scale as shown
    private double range;
    private boolean settling;         // the scale is still changing

    AltitudeGraph() {
        setPreferredSize(new Dimension(420, 200));
        setMinimumSize(new Dimension(200, 120));
    }

    void clear() {
        count = 0;
        edge = Double.NaN;
        behind = 0;
        drift = 0;
        bottom = Double.NaN;
        repaint();
    }

    /** How much time to show. */
    void setSeconds(int seconds) {
        this.seconds = seconds;
        bottom = Double.NaN; // straight to the new scale
        repaint();
    }

    /** @param interval seconds since the reading before, from the vario's output frequency */
    void add(double altitude, double interval) {
        times[count % CAPACITY] = count == 0 ? 0 : ago(times, 0) + interval;
        smooth[count % CAPACITY] = count == 0 ? altitude : smoothed() * (1 - DAMPING) + altitude * DAMPING;
        raw[count % CAPACITY] = altitude;
        count++;
        if (!Double.isNaN(edge)) {
            behind = ago(times, 0) - interval - SPARE_SECONDS - edge;
            if (Math.abs(behind) > LOST_SECONDS + interval) {
                edge += behind;
                behind = 0;
            }
            drift = Math.clamp(drift + LEARN * behind * Math.min(interval, 1), -0.2, 0.2);
        }
    }

    /** Move on by the real time since the last frame. Draws only if there is something new to see. */
    void frame(double elapsed) {
        if (count == 0) {
            return;
        }
        double newest = ago(times, 0);
        if (Double.isNaN(edge)) {
            edge = newest;
        }
        double speed = Math.clamp(1 + drift + NUDGE * behind, 0.5, 1.5);
        edge = Math.min(newest, edge + elapsed * speed); // waits there if the readings stop
        easing += elapsed;
        double moved = Math.abs(edge - drawnEdge) * getWidth() / seconds;
        if (!(moved < SMALLEST_MOVE) || settling) {
            repaint();
        }
    }

    /** The time at the right edge, on the vario's clock. */
    double edge() {
        return Double.isNaN(edge) ? ago(times, 0) : edge;
    }

    /** NaN if there is none yet. */
    double smoothed() {
        return count == 0 ? Double.NaN : smooth[(count - 1) % CAPACITY];
    }

    /** Standard deviation of the last 100 altitudes, or NaN if there are too few. */
    double deviation() {
        int n = Math.min(count, STATS_SAMPLES);
        if (n < 2) {
            return Double.NaN;
        }
        double sum = 0;
        for (int k = 0; k < n; k++) {
            sum += ago(raw, k);
        }
        double mean = sum / n;
        double squares = 0;
        for (int k = 0; k < n; k++) {
            double d = ago(raw, k) - mean;
            squares += d * d;
        }
        return Math.sqrt(squares / (n - 1));
    }

    /** The value k readings before the newest. */
    private double ago(double[] data, int k) {
        return data[(count - 1 - k) % CAPACITY];
    }

    /** How many readings are on the graph now, with one more to reach the left edge. */
    int shownCount() {
        int n = Math.min(count, CAPACITY);
        for (int k = 0; k < n; k++) {
            if (edge() - ago(times, k) >= seconds) {
                return k + 1;
            }
        }
        return n;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // without this Java nudges points to whole pixels, so the line wobbles as it scrolls
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth() - LEFT - 1;
        int h = getHeight() - BELOW - 1;
        drawTimes(g2, w, h);
        int n = shownCount();
        if (n > 1) {
            double low = Double.MAX_VALUE;
            double high = -Double.MAX_VALUE;
            for (int k = 0; k < n; k++) {
                low = Math.min(low, Math.min(ago(raw, k), ago(smooth, k)));
                high = Math.max(high, Math.max(ago(raw, k), ago(smooth, k)));
            }
            easeScale(low, high, h);
            drawAltitudes(g2, w, h);
            g2.clipRect(LEFT, 0, w, h);
            drawLine(g2, raw, RAW, 1f, n, w, h);
            drawLine(g2, smooth, SMOOTH, 2f, n, w, h);
            drawnEdge = edge();
        }
        g2.dispose();
        Toolkit.getDefaultToolkit().sync(); // Linux can otherwise hold frames back
    }

    /** Move the altitude scale part of the way to fit what is shown, so that it does not jump. */
    private void easeScale(double low, double high, int h) {
        double newRange = Math.max(SMALLEST_RANGE, (high - low) * 1.1);
        double newBottom = (low + high - newRange) / 2;
        double left = Double.isNaN(bottom) || Double.isNaN(edge) ? 0 : Math.exp(-easing / EASE_SECONDS);
        easing = 0;
        bottom = left == 0 ? newBottom : newBottom + (bottom - newBottom) * left;
        range = newRange + (range - newRange) * left;
        double off = Math.abs(bottom - newBottom) + Math.abs(range - newRange);
        settling = off * h / range > SMALLEST_MOVE;
    }

    private void drawTimes(Graphics2D g2, int w, int h) {
        int step = seconds <= 10 ? 2 : seconds <= 30 ? 5 : seconds <= 60 ? 10 : seconds <= 120 ? 30
                : seconds <= 300 ? 60 : 120;
        FontMetrics fm = g2.getFontMetrics();
        while (step * w / seconds < fm.stringWidth("-0:00") + 12) {
            step *= 2; // the labels would touch
        }
        for (int t = 0; t <= seconds; t += step) {
            int x = LEFT + w - (int) Math.round(t * (double) w / seconds);
            g2.setColor(Theme.color("grid"));
            g2.drawLine(x, 0, x, h);
            g2.setColor(Theme.color("muted"));
            String text = t == 0 ? "now" : seconds < 120 ? "-" + t + " s"
                    : String.format("-%d:%02d", t / 60, t % 60);
            int width = fm.stringWidth(text);
            g2.drawString(text, Math.min(x - width / 2, getWidth() - width), h + fm.getAscent() + 3);
        }
    }

    private void drawAltitudes(Graphics2D g2, int w, int h) {
        double step = Math.pow(10, Math.floor(Math.log10(range)));
        if (range / step < 2) {
            step /= 5;
        } else if (range / step < 5) {
            step /= 2;
        }
        String format = step < 1 ? "%.1f m" : "%.0f m";
        for (double y = Math.ceil(bottom / step) * step; y < bottom + range; y += step) {
            float py = (float) (h - (y - bottom) / range * h);
            g2.setColor(Theme.color("grid"));
            g2.draw(new Line2D.Float(LEFT, py, LEFT + w, py));
            g2.setColor(Theme.color("muted"));
            String text = String.format(Locale.ROOT, format, y);
            if (py > 8 && py < h - 4) {
                g2.drawString(text, LEFT - 5 - g2.getFontMetrics().stringWidth(text), py + 4);
            }
        }
    }

    /** A light tint under the line, in themes that have one. */
    private static void fillBelow(Graphics2D g2, Path2D line, int h) {
        Color fill = Theme.color("graphFill");
        if (fill.getAlpha() > 0) {
            Path2D area = new Path2D.Double(line);
            area.lineTo(line.getCurrentPoint().getX(), h);
            area.lineTo(line.getBounds2D().getX(), h);
            area.closePath();
            g2.setColor(fill);
            g2.fill(area);
        }
    }

    private void drawLine(Graphics2D g2, double[] data, String color, float width, int n, int w, int h) {
        Path2D path = new Path2D.Double();
        // With several readings to a pixel, draw only the lowest and highest of each group.
        // Groups are fixed to the readings, so each keeps its shape as it scrolls.
        int group = Math.max(1, n / w);
        int first = count - n;
        for (int i = first; i < count; ) {
            int end = Math.min(count, (i / group + 1) * group);
            double min = Double.MAX_VALUE;
            double max = -Double.MAX_VALUE;
            double x = LEFT + w - (edge() - times[i % CAPACITY]) * w / seconds;
            for (int j = i; j < end; j++) {
                min = Math.min(min, data[j % CAPACITY]);
                max = Math.max(max, data[j % CAPACITY]);
            }
            double y = h - (min - bottom) / range * h;
            if (i == first) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
            if (max > min) {
                path.lineTo(x, h - (max - bottom) / range * h);
            }
            i = end;
        }
        if (color.equals(SMOOTH)) {
            fillBelow(g2, path, h);
        }
        g2.setColor(Theme.color(color));
        g2.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(path);
    }
}
