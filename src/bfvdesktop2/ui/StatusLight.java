package bfvdesktop2.ui;

import javax.swing.Icon;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** A small round light: green for connected, grey for not. */
enum StatusLight implements Icon {

    ON("lightOn"),
    OFF("lightOff");

    private static final int SIZE = 18;
    private static final int RING = 4;

    private final String color;

    StatusLight(String color) {
        this.color = color;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(Theme.color(color + "Ring"));
        g2.fillOval(x, y, SIZE, SIZE);
        g2.setColor(Theme.color(color));
        g2.fillOval(x + RING, y + RING, SIZE - 2 * RING, SIZE - 2 * RING);
        g2.dispose();
    }

    @Override
    public int getIconWidth() {
        return SIZE;
    }

    @Override
    public int getIconHeight() {
        return SIZE;
    }
}
