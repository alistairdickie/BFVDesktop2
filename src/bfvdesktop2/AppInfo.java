package bfvdesktop2;

/** The app's name, version and release date. Update these for each release, and the README with them. */
public final class AppInfo {

    public static final String NAME = "BFVDesktop2";
    public static final String VERSION = "2.2.3";
    public static final String RELEASED = "30 December 2026";

    /** The README's web address. If empty, the app shows the local README. */
    public static final String README_URL = "https://github.com/alistairdickie/BFVDesktop2#readme";

    /** Plays the sound that audio settings would make, and saves them to a file for this app. */
    public static final String SIMULATOR_URL = "https://www.blueflyvario.com/bluefly-simulator/";

    /** Where the releases are, to check for a newer one. */
    public static final String RELEASES_URL = "https://github.com/alistairdickie/BFVDesktop2/releases";

    /** The project on GitHub, for the firmware files. */
    public static final String REPOSITORY_API = "https://api.github.com/repos/alistairdickie/BFVDesktop2";

    /** What changed in each firmware version. The Button's versions are numbered separately. */
    public static final String FIRMWARE_HISTORY_URL =
            "https://github.com/alistairdickie/BFVDesktop2/blob/master/firmware%20updates/VERSION_HISTORY.md";
    public static final String BUTTON_HISTORY_URL = FIRMWARE_HISTORY_URL.replace(".md", "_BUTTON.md");

    private AppInfo() {
    }
}
