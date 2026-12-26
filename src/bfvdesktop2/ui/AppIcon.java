package bfvdesktop2.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.stream.Stream;

/** The app icon: a white B on a blue background, drawn at each size so it stays sharp. */
final class AppIcon {

    private static final Color BLUE = new Color(0, 90, 200);
    private static final double LETTER_HEIGHT = 0.68; // share of the icon

    private AppIcon() {
    }

    static List<Image> images() {
        return Stream.of(16, 20, 24, 32, 40, 48, 64, 128, 256).map(AppIcon::draw).toList();
    }

    private static Image draw(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(BLUE);
        g.fillRect(0, 0, size, size);

        // use the letter's outline, so it can be centred exactly
        Shape letter = new Font(Font.SANS_SERIF, Font.BOLD, 100)
                .createGlyphVector(g.getFontRenderContext(), "B").getOutline();
        Rectangle2D box = letter.getBounds2D();
        double scale = size * LETTER_HEIGHT / box.getHeight();
        AffineTransform place = AffineTransform.getTranslateInstance(size / 2.0, size / 2.0);
        place.scale(scale, scale);
        place.translate(-box.getCenterX(), -box.getCenterY());
        g.setColor(Color.WHITE);
        g.fill(place.createTransformedShape(letter));
        g.dispose();
        return image;
    }
}
