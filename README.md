# BFVDesktop2

Desktop app for Bluefly varios with firmware v22 to v26. Connect over USB to change every setting, watch live readings, download IGC flights and send commands.

**Version 2.1.3**, released 27 December 2026.

On [BlueFlyVario.com](https://www.blueflyvario.com/): [buy a vario](https://www.blueflyvario.com/shop/), or [see software that works with it](https://www.blueflyvario.com/software/).

## Install it

Download the file for your computer from the [latest release](https://github.com/alistairdickie/BFVDesktop2/releases/latest) and double-click it. Java is built in, so there is nothing else to install.

| Computer | File ending in | Then |
|---|---|---|
| Windows 10 or 11 | `windows.exe` | Accept the licence, click **Install**, then **Finish** to start BFVDesktop2. Later, open it from the desktop or Start menu |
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

**Preferences** has two themes, Daylight and Night, or the app can match your computer's light or dark setting.

The first time it opens, the app asks whether it may check GitHub for a newer release. You can change your answer in **Preferences**.

## Good to know

- A changed setting works at once, but the vario stores it only when it restarts or sleeps. **Save to vario** restarts it.
- The vario does not acknowledge changes, so `Vario` reads all settings back and compares.
- Commands go out 100 ms apart because the vario's buffer holds only 84 characters.
- On Windows the port list comes from the registry. jSerialComm hides a USB port when a Bluetooth device has the same COM number.

## More information

- [Feature list](FEATURES.md): what the app does, every vario setting, and the design notes
- [Developer guide](DEVELOPER.md): setting up in IntelliJ, vibe coding, the code, checks and releases

## Licence and credits

BFVDesktop2 is under the [MIT licence](LICENSE).

Uses these libraries (in `lib/`), both under the Apache 2.0 licence:

- [jSerialComm](https://fazecast.github.io/jSerialComm/) 2.11.4, for the serial ports ([licence](lib/jSerialComm-LICENSE.txt))
- [FlatLaf](https://www.formdev.com/flatlaf/) 3.8, for the look ([licence](lib/FlatLaf-LICENSE.txt))
