# Firmware version history

Firmware for hardware v22, v23 and v25, newest first. The version is the last two digits of a file's name: `BTH_USB_23.1.478.hex` is version 78.

Not every version was built for every model. Dates are when a version was announced or published or, if marked "built", the date of its file.

<!--
To add a version, copy this to the top of the list. FirmwareTest fails if a file here has no entry.

## NN (date published)

For: which hardware and models, if not all.

- What changed, as a pilot would notice it.
-->

## 79 (29 December 2026)

- Bluetooth models on hardware v23 and v25 use much less battery when switched off: 0.036 mA instead of 0.177 mA on the vario measured.
- Holding the button for 2 seconds now switches the vario off straight away, even while it is beeping or sounding in sink. Before, it could wait until you let go.
- Low battery: the vario now switches off after three low readings in a row, about 20 seconds after the first, so one brief dip no longer switches it off in flight. It also no longer cuts into the writing of a flight recording.
- Setting outputFrequency (BOF) to 0 no longer crashes the vario. It is treated as 1.
- New test command `$BSO 10*` imitates a climb of 1.0 m/s, to hear the beeps on the ground. `$BSO 0*` or a restart turns it off. Do not fly with it on: it replaces the real climb rate, also in flight apps.
- Changed how the vario restarts.

## 78 (10 August 2025)

The first version listed here. The main changes since version 73:

- Supports hardware v25, with its RNBD350PE Bluetooth module.
- A watchdog restarts the vario if it stops responding. It works only on varios whose bootloader was built with the right setting.
- Restarting now shuts down Bluetooth, the GPS and flight recording in order, then saves the settings.
- TTL models ignore commands for the first 60 seconds, or until the button is pressed.
- Fixed the pitch of the buzzer, which could use the wrong frequency.
