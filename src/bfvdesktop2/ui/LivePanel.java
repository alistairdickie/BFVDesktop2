package bfvdesktop2.ui;

import bfvdesktop2.device.LiveData;
import bfvdesktop2.device.Vario;

import javax.swing.Box;
import javax.swing.Icon;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.Locale;
import java.util.prefs.Preferences;

/** Live readings and the altitude graph. */
final class LivePanel extends Card {

    private static final int REFRESH_MS = 100; // the numbers
    private static final int FRAME_MS = 15;    // the graph
    private static final double CLIMBING = 0.1; // m/s, enough to show in green
    private static final double FEET_PER_METRE = 3.2808399;

    /** A length of time to show on the graph. */
    private record Span(int seconds) {
        @Override
        public String toString() {
            return seconds < 60 ? seconds + " seconds" : seconds == 60 ? "1 minute" : seconds / 60 + " minutes";
        }
    }

    private static final Span[] SPANS = {new Span(10), new Span(30), new Span(60), new Span(120), new Span(300),
            new Span(AltitudeGraph.LONGEST_SECONDS)};
    private static final int DEFAULT_SECONDS = 60;

    private final Vario vario;
    private final JComboBox<Span> span = new JComboBox<>(SPANS);
    private final JLabel rate = new JLabel();
    private final AltitudeGraph graph = new AltitudeGraph();
    private final Reading altitude = new Reading("Altitude");
    private final Reading climb = new Reading("Vario");
    private final Reading deviation = new Reading("Std dev"); // of the altitude
    private final Reading pressure = new Reading("Pressure");
    private final Reading temperature = new Reading("Temperature");
    private final Reading battery = new Reading("Battery");
    private long lastFrame = System.nanoTime();
    private LiveData shown; // changes with each connection

    LivePanel(Vario vario, Preferences prefs) {
        super(new BorderLayout(0, 10));
        this.vario = vario;
        JPanel values = new JPanel(new GridBagLayout());
        values.setOpaque(false);
        Reading[] readings = {altitude, climb, deviation, pressure, temperature, battery};
        GridBagConstraints place = new GridBagConstraints();
        place.fill = GridBagConstraints.HORIZONTAL;
        for (int i = 0; i < readings.length; i++) {
            place.gridx = i % 3;
            place.gridy = i / 3;
            place.weightx = place.gridx == 0 ? 1.3 : 1; // altitude is the longest
            place.insets = new Insets(place.gridy == 0 ? 0 : 6, place.gridx == 0 ? 0 : 6, 0, 0);
            values.add(readings[i], place);
        }
        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.setOpaque(false);
        top.add(SettingsPanel.row(Theme.style(new JLabel("Live readings"), "heading"), Box.createHorizontalGlue(),
                key("Raw", AltitudeGraph.RAW), SettingsPanel.gap(), SettingsPanel.gap(),
                key("Smoothed", AltitudeGraph.SMOOTH)), BorderLayout.NORTH);
        top.add(values, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(graph, BorderLayout.CENTER);
        add(graphRow(prefs), BorderLayout.SOUTH);
        new Timer(REFRESH_MS, e -> refresh()).start();
        new Timer(FRAME_MS, e -> frame()).start();
        refresh();
    }

    private JPanel graphRow(Preferences prefs) {
        Span saved = new Span(prefs.getInt("graphSeconds", DEFAULT_SECONDS));
        span.setSelectedItem(java.util.List.of(SPANS).contains(saved) ? saved : new Span(DEFAULT_SECONDS));
        graph.setSeconds(((Span) span.getSelectedItem()).seconds());
        span.addActionListener(e -> {
            int seconds = ((Span) span.getSelectedItem()).seconds();
            graph.setSeconds(seconds);
            prefs.putInt("graphSeconds", seconds);
        });
        span.setMaximumSize(new Dimension(130, span.getPreferredSize().height));
        rate.setToolTipText("From the vario's outputFrequency setting");
        return SettingsPanel.row(new JLabel("Show last  "), span, SettingsPanel.gap(), Theme.style(rate, "muted"),
                Box.createHorizontalGlue());
    }

    /** The name of a line on the graph, beside a sample of it. */
    private static JLabel key(String text, String color) {
        JLabel l = Theme.style(new JLabel(text), "muted");
        l.setIconTextGap(6);
        l.setIcon(new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                g.setColor(Theme.color(color));
                g.fillRect(x, y, getIconWidth(), getIconHeight());
            }

            @Override
            public int getIconWidth() {
                return 14;
            }

            @Override
            public int getIconHeight() {
                return 3;
            }
        });
        return l;
    }

    /** A tile with a name, a value and its unit, all on one line to leave room for the graph. */
    private static final class Reading extends JPanel {

        private final JLabel caption = Theme.style(new JLabel(), "caption");
        private final JLabel value = Theme.style(new JLabel("-"), "reading");
        private final JLabel unit = Theme.style(new JLabel(), "muted");
        private final JLabel extra = Theme.style(new JLabel(), "muted"); // hidden if there is no room

        Reading(String name) {
            super(new BorderLayout());
            setOpaque(false);
            caption.setText(name);
            FlowLayout line = new FlowLayout(FlowLayout.RIGHT, 0, 0);
            line.setAlignOnBaseline(true);
            JPanel reading = new JPanel(line);
            reading.setOpaque(false);
            reading.add(value);
            reading.add(unit);
            reading.add(extra);
            Card tile = Card.tile(new BorderLayout());
            tile.add(caption, BorderLayout.CENTER);
            tile.add(reading, BorderLayout.EAST);
            add(tile);
        }

        /** Widths come from the layout, so the tiles do not move as the values change. */
        @Override
        public Dimension getPreferredSize() {
            return new Dimension(100, super.getPreferredSize().height);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        public void doLayout() {
            int needed = 28; // the tile's edges, and a gap
            for (JLabel l : new JLabel[]{caption, value, unit, extra}) {
                needed += l.getPreferredSize().width;
            }
            extra.setVisible(needed <= getWidth());
            super.doLayout();
        }

        void show(String format, double number, String units, String more) {
            boolean known = !Double.isNaN(number);
            value.setText(known ? String.format(Locale.ROOT, format, number) : "-");
            unit.setText(known ? " " + units : "");
            extra.setText(known && !more.isEmpty() ? " \u00b7 " + more : "");
        }
    }

    void altitudeReceived() {
        startAgainIfNew();
        graph.add(vario.live().altitude(), vario.interval());
    }

    private void frame() {
        long now = System.nanoTime();
        graph.frame(Math.min((now - lastFrame) / 1e9, 1));
        lastFrame = now;
    }

    private void startAgainIfNew() {
        if (shown != vario.live()) {
            shown = vario.live();
            graph.clear();
        }
    }

    void refresh() {
        startAgainIfNew();
        double alt = graph.smoothed();
        altitude.show("%.1f", alt, "m", String.format(Locale.ROOT, "%.0f ft", alt * FEET_PER_METRE));
        climb.show("%+.2f", shown.vario(), "m/s", "");
        climb.value.setForeground(shown.vario() >= CLIMBING ? Theme.color("climb") : getForeground());
        deviation.show("%.3f", graph.deviation(), "m", "");
        pressure.show("%.0f", shown.pressure(), "Pa", "");
        temperature.show("%.1f", shown.temperature(), "\u00b0C", "");
        if (Double.isNaN(shown.volts())) {
            battery.show("%.0f", shown.percent(), "%", "");
        } else {
            battery.show("%.2f", shown.volts(), "V", Double.isNaN(shown.percent()) ? ""
                    : String.format(Locale.ROOT, "%.0f%%", shown.percent()));
        }
        rate.setText(vario.settings() == null ? "" : String.format(Locale.ROOT, "%.1f readings/s", 1 / vario.interval()));
    }
}
