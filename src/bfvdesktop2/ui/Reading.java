package bfvdesktop2.ui;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.Locale;

/** A tile with a name, a value and its unit, all on one line to leave room for the graph. */
final class Reading extends JPanel {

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

    void show(String text) {
        value.setText(text);
    }

    void color(Color color) {
        value.setForeground(color);
    }
}
