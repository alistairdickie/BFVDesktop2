# BFVDesktop2

Desktop app for BlueFly varios with firmware v22 to v26. Connect over USB to change every setting, watch live readings, download IGC flights and send commands.

**Version 2.0.0**, released 26 December 2026.

## Run it

You need Java 21 or later.

- **IntelliJ:** open this folder, open `src/bfvdesktop2/App.java` and click the green arrow by `main`.
- **Command line (Windows):**

  ```
  dir /s /b src\*.java > sources.txt
  javac -d out\app -cp lib\jSerialComm-2.11.4.jar @sources.txt
  copy src\bfvdesktop2\ui\help.html out\app\bfvdesktop2\ui\
  java -cp out\app;lib\jSerialComm-2.11.4.jar bfvdesktop2.App
  ```

## Use it

Plug in the vario, turn it on and click **Connect**. The **Help** button in the app explains the rest; the same page is in [help.html](src/bfvdesktop2/ui/help.html).

Tested mainly on Windows 11 with a v23 Bluetooth GPS IGC vario.

## Code

| Package | Class | Job |
|---|---|---|
| `bfvdesktop2` | `App` | Starts the window |
| | `AppInfo` | Version, release date and the README's web address |
| | `LinkCheck` | Console check: connects and prints the settings. Changes nothing |
| `.link` | `UsbPorts`, `UsbPort` | Lists serial ports with their USB IDs or Bluetooth device names |
| | `SerialLink` | Owns the port on its own thread: open, read lines, write, reconnect |
| `.device` | `Vario` | Everything sent to and learned from the vario |
| | `Settings`, `Setting` | All 39 settings: limits, defaults, conversion |
| | `SettingsReport`, `FirmwareVersion`, `LiveData` | Read what the vario sends |
| | `SettingsFile`, `Command`, `IgcFlights` | Settings files, commands, flight downloads |
| `.ui` | `MainWindow` and its panels, `FlightsDialog`, `HelpDialog` | The windows |

## Good to know

- A changed setting works at once, but the vario stores it only when it restarts or sleeps. **Save to vario** restarts it.
- The vario does not acknowledge changes, so `Vario` reads all settings back and compares.
- Commands go out 100 ms apart because the vario's buffer holds only 84 characters.
- On Windows the port list comes from the registry. jSerialComm hides a USB port when a Bluetooth device has the same COM number.

## Checks

Run `main` in `UsbPortsTest`, `DeviceTest` and `AltitudeGraphTest` (in `test/`). No vario is needed.

## New release

Change the version and date in `AppInfo.java` and at the top of this file.

## Licence and credits

BFVDesktop2 is under the [MIT licence](LICENSE).

Uses [jSerialComm](https://fazecast.github.io/jSerialComm/) 2.11.4 (in `lib/`), available under the Apache 2.0 or LGPL 3 licence. [FEATURES.md](FEATURES.md) has the design notes.
