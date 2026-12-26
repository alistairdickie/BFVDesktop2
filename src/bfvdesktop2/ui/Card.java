package bfvdesktop2.ui;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;

/** A panel with rounded corners: one part of the window, or a tile inside it. */
class Card extends JPanel {

    private final String fill;
    private final String outline; // or null

    private Card(LayoutManager layout, String fill, String outline, int padY, int padX) {
        super(layout);
        this.fill = fill;
        this.outline = outline;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(padY, padX, padY, padX));
    }

    Card(LayoutManager layout) {
        this(layout, "card", "line", 12, 14);
    }

    static Card tile(LayoutManager layout) {
        return new Card(layout, "tile", null, 3, 10);
    }

    @Override
    protected void paintComponent(Graphics g) {
        int arc = outline == null ? 16 : 24;
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(Theme.color(fill));
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
        if (outline != null) {
            g2.setColor(Theme.color(outline));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
        }
        g2.dispose();
    }
}
