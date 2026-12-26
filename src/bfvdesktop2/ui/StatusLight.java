package bfvdesktop2.ui;

import javax.swing.Icon;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** A small round light: green for connected, grey for not. */
enum StatusLight implements Icon {

    ON(new Color(40, 170, 70)),
    OFF(new Color(190, 190, 190));

    private static final int SIZE = 14;

    private final Color color;

    StatusLight(Color color) {
        this.color = color;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(color);
        g2.fillOval(x + 1, y + 1, SIZE - 3, SIZE - 3);
        g2.setColor(color.darker());
        g2.drawOval(x + 1, y + 1, SIZE - 3, SIZE - 3);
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
