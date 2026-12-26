package bfvdesktop2.ui;

import bfvdesktop2.device.LiveData;
import bfvdesktop2.device.Vario;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.Locale;
import java.util.prefs.Preferences;

/** Live readings and the altitude graph. */
final class LivePanel extends JPanel {

    private static final int REDRAW_MS = 100;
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
    private static final double OUTPUT_STEP = 0.02; // seconds for each 1 of outputFrequency
    private static final int DEFAULT_OUTPUT_FREQUENCY = 5; // until the vario has reported it

    private final Vario vario;
    private final JComboBox<Span> span = new JComboBox<>(SPANS);
    private final JLabel rate = new JLabel();
    private final AltitudeGraph graph = new AltitudeGraph();
    private final JLabel altitude = value();
    private final JLabel deviation = value();
    private final JLabel climb = value();
    private final JLabel temperature = value();
    private final JLabel battery = value();
    private final JLabel pressure = value();
    private LiveData shown; // changes with each connection

    LivePanel(Vario vario, Preferences prefs) {
        super(new BorderLayout(0, 6));
        this.vario = vario;
        setBorder(BorderFactory.createTitledBorder("Live readings"));
        JPanel values = new JPanel(new GridLayout(0, 4, 8, 4));
        String[] names = {"Altitude", "Vario", "Altitude std dev", "Pressure", "Temperature", "Battery"};
        JLabel[] labels = {altitude, climb, deviation, pressure, temperature, battery};
        for (int i = 0; i < names.length; i++) {
            values.add(new JLabel(names[i] + ":"));
            values.add(labels[i]);
        }
        add(values, BorderLayout.NORTH);
        add(graph, BorderLayout.CENTER);
        add(graphRow(prefs), BorderLayout.SOUTH);
        new Timer(REDRAW_MS, e -> refresh()).start();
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
        span.setMaximumSize(new Dimension(110, span.getPreferredSize().height));
        rate.setToolTipText("From the vario's outputFrequency setting");
        return SettingsPanel.row(new JLabel("Show last: "), span, SettingsPanel.gap(), rate,
                Box.createHorizontalGlue(), key("Raw", AltitudeGraph.RAW.darker()), SettingsPanel.gap(),
                key("Smoothed", AltitudeGraph.SMOOTH));
    }

    private static JLabel key(String text, Color color) {
        JLabel l = new JLabel("\u25A0 " + text);
        l.setForeground(color);
        return l;
    }

    private static JLabel value() {
        JLabel l = new JLabel();
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        return l;
    }

    void altitudeReceived() {
        startAgainIfNew();
        graph.add(vario.live().altitude(), interval());
    }

    /** Seconds between readings, as set on the vario. */
    private double interval() {
        int setting = vario.settings() == null ? 0 : vario.settings().raw("BOF");
        return (setting > 0 ? setting : DEFAULT_OUTPUT_FREQUENCY) * OUTPUT_STEP;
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
        altitude.setText(Double.isNaN(alt) ? "-"
                : String.format(Locale.ROOT, "%.1f m (%.0f ft)", alt, alt * FEET_PER_METRE));
        climb.setText(text("%+.2f m/s", shown.vario()));
        deviation.setText(text("%.3f m", graph.deviation()));
        pressure.setText(text("%.0f Pa", shown.pressure()));
        temperature.setText(text("%.1f \u00b0C", shown.temperature()));
        String volts = text("%.2f V", shown.volts());
        String percent = text("%.0f%%", shown.percent());
        battery.setText(percent.equals("-") ? volts : volts.equals("-") ? percent : volts + " (" + percent + ")");
        rate.setText(vario.settings() == null ? "" : text("%.1f readings/s", 1 / interval()));
        graph.repaint();
    }

    private static String text(String format, double value) {
        return Double.isNaN(value) ? "-" : String.format(Locale.ROOT, format, value);
    }
}
