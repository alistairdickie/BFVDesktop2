package bfvdesktop2.ui;

import javax.swing.JFrame;
import javax.swing.JSplitPane;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Remembers the window's position, size and dividers from one run to the next. */
final class WindowLayout {

    private final JFrame frame;
    private final Preferences prefs;
    private final JSplitPane sides;  // commands and settings | live readings
    private final JSplitPane levels; // those above the log
    private boolean saving = true;
    private Rectangle normal;        // position and size when not maximized

    WindowLayout(JFrame frame, Preferences prefs, JSplitPane sides, JSplitPane levels) {
        this.frame = frame;
        this.prefs = prefs;
        this.sides = sides;
        this.levels = levels;
    }

    /** Call once, before the window is shown. */
    void restore(Dimension defaultSize) {
        Rectangle saved = new Rectangle(prefs.getInt("windowX", 0), prefs.getInt("windowY", 0),
                prefs.getInt("windowWidth", 0), prefs.getInt("windowHeight", 0));
        if (isReachable(saved)) {
            frame.setBounds(saved);
        } else {
            Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            frame.setSize(Math.min(defaultSize.width, screen.width), Math.min(defaultSize.height, screen.height));
            frame.setLocationRelativeTo(null);
        }
        normal = frame.getBounds();
        double side = prefs.getDouble("dividerSides", 0.5);
        double level = prefs.getDouble("dividerLevels", 0.7);
        frame.addNotify();
        frame.validate();
        place(side, level);
        if (prefs.getBoolean("windowMaximized", false)) {
            frame.setExtendedState(Frame.MAXIMIZED_BOTH);
        }

        frame.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                remember();
            }

            @Override
            public void componentResized(ComponentEvent e) {
                remember();
            }
        });
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                frame.validate(); // now at its real size, which matters if it is maximized
                place(side, level);
            }
        });
    }

    /** The user deleted the saved layout, so do not save it again when the app closes. */
    void doNotSave() {
        saving = false;
    }

    void save() {
        if (!saving) {
            return;
        }
        prefs.putInt("windowX", normal.x);
        prefs.putInt("windowY", normal.y);
        prefs.putInt("windowWidth", normal.width);
        prefs.putInt("windowHeight", normal.height);
        prefs.putBoolean("windowMaximized", isMaximized());
        prefs.putDouble("dividerSides", sides.getDividerLocation() / (double) room(sides));
        prefs.putDouble("dividerLevels", levels.getDividerLocation() / (double) room(levels));
        try {
            prefs.flush(); // a Mac otherwise writes them up to 30 s later, and the app is about to end
        } catch (BackingStoreException e) {
            // the app then opens with its last saved or default layout
        }
    }

    private void place(double side, double level) {
        levels.setDividerLocation((int) Math.round(level * room(levels)));
        levels.validate();
        sides.setDividerLocation((int) Math.round(side * room(sides)));
        sides.validate();
    }

    /** Pixels shared by the two parts. */
    private static int room(JSplitPane split) {
        int size = split.getOrientation() == JSplitPane.HORIZONTAL_SPLIT ? split.getWidth() : split.getHeight();
        return Math.max(1, size - split.getDividerSize());
    }

    private void remember() {
        if (frame.getExtendedState() == Frame.NORMAL) {
            normal = frame.getBounds();
        }
    }

    private boolean isMaximized() {
        return (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH;
    }

    /** False if the title bar could not be reached, e.g. a second screen is no longer connected. */
    private static boolean isReachable(Rectangle window) {
        if (window.width < 300 || window.height < 200) {
            return false;
        }
        Rectangle titleBar = new Rectangle(window.x, window.y, window.width, 30);
        for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            Rectangle seen = titleBar.intersection(d.getDefaultConfiguration().getBounds());
            if (seen.width >= 100 && seen.height >= 15) {
                return true;
            }
        }
        return false;
    }
}
