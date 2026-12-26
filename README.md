# BFVDesktop2

Desktop app for BlueFly varios with firmware v22 to v26. Connect over USB to change every setting, watch live readings, download IGC flights and send commands.

**Version 2.0.0**, released 26 December 2026.

## Install it

Download the file for your computer from the [latest release](https://github.com/alistairdickie/BFVDesktop2/releases/latest) and double-click it. Java is built in, so there is nothing else to install.

| Computer | File ending in | Then |
|---|---|---|
| Windows 10 or 11 | `windows.exe` | It installs by itself. Start BFVDesktop2 from the desktop or Start menu |
| Mac with an Apple chip (M1 or later) | `mac-apple-silicon.dmg` | Drag BFVDesktop2 to Applications |
| Mac with an Intel chip | `mac-intel.dmg` | Drag BFVDesktop2 to Applications |
| Ubuntu, Debian or Mint | `linux.deb` | Open it with the software installer |
| Anything else with Java 21 or later | `.jar` | Double-click it, or run `java -jar` and the file name. An older Java cannot open it |

The files are not signed, so the first time you may see a warning:

- **Windows:** "Windows protected your PC". Click **More info**, then **Run anyway**.
- **Mac:** open the app once and close the warning. Then go to **System Settings > Privacy & Security** and click **Open Anyway**.

On **Linux** you also need permission to use serial ports. Run `sudo usermod -aG dialout $USER`, then log out and in again.

## Use it

Plug in the vario, turn it on and click **Connect**. The **Help** button in the app explains the rest; the same page is in [help.html](src/bfvdesktop2/ui/help.html).

Tested with a vario only on Windows 11, using a v23 Bluetooth GPS IGC model.

## Code

| Package | Class | Job |
|---|---|---|
| `bfvdesktop2` | `App` | Starts the window |
| | `Launcher` | Starts the `.jar`, or says that Java is too old |
| | `AppInfo` | Version, release date and the README's web address |
| | `LinkCheck` | Console check: connects and prints the settings. Changes nothing |
| `.link` | `UsbPorts`, `UsbPort` | Lists serial ports with their USB IDs or Bluetooth device names |
| | `SerialLink` | Owns the port on its own thread: open, read lines, write, reconnect |
| `.device` | `Vario` | Everything sent to and learned from the vario |
| | `Settings`, `Setting` | All 39 settings: limits, defaults, conversion |
| | `SettingsReport`, `FirmwareVersion`, `LiveData` | Read what the vario sends |
| | `SettingsFile`, `Command`, `IgcFlights` | Settings files, commands, flight downloads |
| `.ui` | `MainWindow` and its panels, `FlightsDialog`, `PreferencesDialog`, `HelpDialog` | The windows |

## Good to know

- A changed setting works at once, but the vario stores it only when it restarts or sleeps. **Save to vario** restarts it.
- The vario does not acknowledge changes, so `Vario` reads all settings back and compares.
- Commands go out 100 ms apart because the vario's buffer holds only 84 characters.
- On Windows the port list comes from the registry. jSerialComm hides a USB port when a Bluetooth device has the same COM number.

## Run from the source

With IntelliJ and Java 21, open this folder, open `src/bfvdesktop2/App.java` and click the green arrow by `main`.

## Checks

Run `main` in `UsbPortsTest`, `DeviceTest` and `AltitudeGraphTest` (in `test/`). No vario is needed.

## New release

1. Change the version and date in `AppInfo.java` and at the top of this file, then commit and push.
2. Tag that commit with the version, such as `v2.0.1`, and push the tag. GitHub builds every download ([release.yml](.github/workflows/release.yml)) and puts them in a draft release.
3. Check the draft on the Releases page and publish it.

To package only for the computer you are on, run `java packaging/Package.java` with a JDK 21. On Windows this needs WiX 3; adding `app-image` makes a folder with the app instead, without it.

## Licence and credits

BFVDesktop2 is under the [MIT licence](LICENSE).

Uses [jSerialComm](https://fazecast.github.io/jSerialComm/) 2.11.4 (in `lib/`), under the [Apache 2.0 licence](lib/jSerialComm-LICENSE.txt). [FEATURES.md](FEATURES.md) has the design notes.
