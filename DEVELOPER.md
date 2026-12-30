# Developing BFVDesktop2

See the [README](README.md) for installing and using the app, and the [feature list](FEATURES.md) for the design notes.

## Set up in IntelliJ

You need [IntelliJ IDEA](https://www.jetbrains.com/idea/download/) and Git. There is no Maven or Gradle: the two libraries the app needs are in `lib/`.

1. In IntelliJ, choose **File > New > Project from Version Control**, enter `https://github.com/alistairdickie/BFVDesktop2.git` and click **Clone**.
2. Open **File > Project Structure > Project** and choose a Java 21 **SDK**. If you do not have one, choose **Download JDK** there and pick version 21, such as Eclipse Temurin. The project expects the name `temurin-21`; with any other name, just select yours.
3. Open `src/bfvdesktop2/App.java` and click the green arrow by `main`.

The app starts without a vario, but you need one connected to see settings and live readings. Only one program can use the port at a time, so close any installed copy of the app first.

To contribute a change, fork the project on GitHub, make the change on a branch, run the checks below and open a pull request.

## Vibe coding

This app was built by vibe coding: describing what was wanted to Claude Opus, trying the result and asking for changes. It is a good way to work on it too. Open the project folder in a coding assistant such as [Claude Code](https://claude.com/claude-code), and:

- **Start with the documents.** Ask it to read this file and [FEATURES.md](FEATURES.md), which lists every vario setting and how the vario behaves.
- **Ask for one thing at a time**, in terms of what the user should see. For example: "Add a drop-down to the graph to show the last 10 seconds, 1 minute or 10 minutes."
- **Have it check its work.** Ask it to run the checks below and add new ones for what it changes.
- **Try every change on a real vario.** The checks do not need one, so they cannot prove that a change works on one.
- **Save your settings to a file first**, and take care with anything that changes settings, restores defaults or formats the memory. Formatting deletes every flight.
- **Commit each step that works**, so you can go back, and read the changes before you share them.

## Code

| Package | Class | Job |
|---|---|---|
| `bfvdesktop2` | `App` | Starts the window |
| | `Launcher` | Starts the `.jar`, or says that Java is too old |
| | `AppInfo` | Version, release date and the README's web address |
| | `UpdateCheck` | Asks GitHub for the latest release |
| | `LinkCheck` | Console check: connects and prints the settings. Changes nothing |
| `.link` | `UsbPorts`, `UsbPort` | Lists serial ports with their USB IDs or Bluetooth device names |
| | `SerialLink` | Owns the port on its own thread: open, read lines, write, reconnect |
| `.device` | `Vario` | Everything sent to and learned from the vario |
| | `Settings`, `Setting` | All 39 settings: limits, defaults, conversion |
| | `SettingsReport`, `FirmwareVersion`, `LiveData`, `GpsData` | Read what the vario sends |
| | `KalmanFilter` | Climb rate from pressure, for output modes that do not send it |
| | `SettingsFile`, `Command`, `IgcFlights` | Settings files, commands, flight downloads |
| `.firmware` | `FirmwareSession` | Keeps the vario in firmware mode on its own thread, and updates or copies its firmware |
| | `Bootloader` | The serial messages of the vario's ds30 bootloader |
| | `FirmwareImage` | Reads and saves `.hex` files. Never includes the bootloader |
| | `FirmwareFiles` | Lists the firmware on GitHub and in the local folder, and downloads into that folder |
| `.ui` | `MainWindow` and its panels, `FlightsDialog`, `FirmwareDialog`, `PreferencesDialog`, `HelpDialog`, `Updates` | The windows |
| | `ShowInFolder` | Shows a saved file in File Explorer, Finder or the Linux file manager |
| | `Theme`, `Card` | The Daylight and Night themes, and the rounded panels |

## Themes

The look comes from [FlatLaf](https://www.formdev.com/flatlaf/) and three files in `src/bfvdesktop2/ui/`: `FlatLightLaf.properties` holds Daylight's colours, `FlatDarkLaf.properties` holds Night's, and `FlatLaf.properties` holds the sizes and shapes they share. Change a colour there, not in the code, and check both themes. Names starting with `BFV.` are the app's own; the code gets them with `Theme.color`.

## Checks

Run `main` in `UsbPortsTest`, `DeviceTest`, `FirmwareTest`, `UpdateCheckTest` and `AltitudeGraphTest` (in `test/`). No vario is needed.

## Firmware files

The app lists the `.hex` files in [firmware updates](firmware%20updates/README.md) on the `master` branch. To publish firmware, add the file there, add what changed to the [version history](firmware%20updates/VERSION_HISTORY.md), and push; no app release is needed. Run from this project, the app uses that same folder as its local firmware folder, so new files can be tried before they are pushed. Use the application-only file: the bootloader is DigSol's and must not be published. `FirmwareTest` checks the names and contents, and that each version is in the history.

## New release

1. Run the checks above and try the app with a vario. Pushing the tag in step 3 publishes the release.
2. Change the version and date in `AppInfo.java` and at the top of `README.md`, then commit and push.
3. Tag that commit with the version, such as `v2.1.4`, and push the tag. GitHub builds every download ([release.yml](.github/workflows/release.yml)) and publishes them on the Releases page if every build passes.

To package only for the computer you are on, run `java packaging/Package.java` with a JDK 21. On Windows this needs WiX 3; adding `app-image` makes a folder with the app instead, without it.
