package bfvdesktop2.ui;

import bfvdesktop2.device.GpsData;
import bfvdesktop2.device.Vario;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.List;

/** The GPS fix, time and satellites. Only visible while GPS sentences are coming in. */
final class GpsPanel extends Card {

    private static final int REFRESH_MS = 250;
    private static final int WIDTH = 240;

    private final Vario vario;
    private final Runnable shownOrHidden;
    private final Reading fix = new Reading("Fix");
    private final Reading inView = new Reading("Satellites in view");
    private final Reading time = new Reading("UTC time");
    private final Signals signals = new Signals();

    /** @param shownOrHidden run after the panel appears or disappears */
    GpsPanel(Vario vario, Runnable shownOrHidden) {
        super(new BorderLayout(0, 10));
        this.vario = vario;
        this.shownOrHidden = shownOrHidden;
        JPanel values = new JPanel(new GridLayout(0, 1, 0, 6));
        values.setOpaque(false);
        values.add(fix);
        values.add(inView);
        values.add(time);
        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.setOpaque(false);
        top.add(Theme.style(new JLabel("GPS"), "heading"), BorderLayout.NORTH);
        top.add(values, BorderLayout.CENTER);
        top.add(Theme.style(new JLabel("Signal from each (dB-Hz)"), "caption"), BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(signals);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        add(scroll, BorderLayout.CENTER);
        setVisible(false);
        new Timer(REFRESH_MS, e -> refresh()).start();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WIDTH, super.getPreferredSize().height);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(WIDTH, 200);
    }

    void refresh() {
        GpsData gps = vario.gps();
        long now = Vario.now();
        boolean arriving = gps.isArriving(now);
        if (arriving) {
            fix.show(gps.fix().toString());
            fix.color(switch (gps.fix()) {
                case THREE_D -> Theme.color("climb");
                case NONE -> Theme.color("warn");
                default -> getForeground();
            });
            int count = gps.inView(now);
            inView.show(count < 0 ? "-" : String.valueOf(count));
            time.show(gps.time().isEmpty() ? "-" : gps.time());
            signals.show(List.copyOf(gps.satellites(now)));
        }
        if (arriving != isVisible()) {
            setVisible(arriving);
            shownOrHidden.run();
        }
    }

    /** A bar for each satellite. */
    private static final class Signals extends JComponent implements Scrollable {

        private static final int STRONGEST = 50; // dB-Hz, a full bar
        private static final int ROW = 20;

        private List<GpsData.Satellite> satellites = List.of();

        void show(List<GpsData.Satellite> now) {
            if (now.size() != satellites.size()) {
                revalidate();
            }
            if (!now.equals(satellites)) {
                satellites = now;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Object text = java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints");
            if (text instanceof java.util.Map<?, ?> hints) {
                g2.addRenderingHints(hints);
            }
            g2.setFont(new JLabel().getFont());
            FontMetrics m = g2.getFontMetrics();
            int left = m.stringWidth("GLONASS 88") + 8;
            int right = getWidth() - m.stringWidth("88") - 10;
            int baseline = (ROW + m.getAscent() - m.getDescent()) / 2;
            for (int i = 0; i < satellites.size(); i++) {
                GpsData.Satellite s = satellites.get(i);
                int y = i * ROW;
                boolean received = s.signal() >= 0;
                g2.setColor(Theme.color("muted"));
                g2.drawString(s.toString(), 0, y + baseline);
                g2.setColor(Theme.color("tile"));
                g2.fillRoundRect(left, y + ROW / 2 - 4, right - left, 8, 8, 8);
                if (received) {
                    g2.setColor(Theme.color("smooth"));
                    int length = (right - left) * Math.min(s.signal(), STRONGEST) / STRONGEST;
                    g2.fillRoundRect(left, y + ROW / 2 - 4, length, 8, 8, 8);
                    g2.setColor(getParent().getParent().getParent().getForeground());
                }
                String value = received ? String.valueOf(s.signal()) : "-";
                if (!received) {
                    g2.setColor(Theme.color("muted"));
                }
                g2.drawString(value, getWidth() - 4 - m.stringWidth(value), y + baseline);
            }
            g2.dispose();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(100, satellites.size() * ROW);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return new Dimension(100, ROW);
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return ROW;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(ROW, visible.height - ROW);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
