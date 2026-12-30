# BFVDesktop2 feature list

This feature list was generated for vibe coding the app with Claude Opus.

Updated 30 December 2026. The features below are built; see [DEVELOPER.md](DEVELOPER.md) for the code.

**Decided**

- Made for USB. Bluetooth ports are hidden unless **Advanced** is ticked next to the port list.
- Supports firmware v22 to v26.
- The Locus GPS logger commands are dropped.
- Baud rate is a drop-down of standard rates from 9600 to 115200, default 115200. A custom rate can be typed in.
- The vario is found by its USB ID, 0403:6015. **Advanced** next to the port list allows any port to be chosen or typed, for example another make of USB serial adapter wired to a TTL vario.
- **IGC flights** is enabled only for models that record them: 5 (Bluetooth GPS IGC) and 6 (TTL GPS IGC).
- Everything in section 5 is in the first version.

Sources, all read but not run:

- Old app: BFVDesktop (window title says 0.90)
- Firmware: v22 (22.2, minor 79), with a quick comparison against v26

## 1. What the user sees today, and keeps

| Area | Features |
|---|---|
| Connection | USB port list, baud rate drop-down, Connect / Disconnect, last port and baud remembered |
| Device | Firmware version |
| Live readings | Altitude (m and ft), altitude standard deviation, vario, temperature, battery voltage |
| Altitude graph | Raw and damped altitude, auto-scaled |
| Settings | All settings in five groups (general, audio, vario, output, GPS), with descriptions, limits, and a colour for edits not yet sent |
| Commands | Volume up / down, get settings, get temperature, reset, reset to defaults, sleep, sleep (no UART wake), simulate button, play sound with parameters |
| IGC flights | List, download with progress and byte-count check, choose save folder, link to the saved file, format memory |
| Raw serial | Log with Stream Text, Clear and Copy; send box supporting `<CR>`, `<LF>`, a trailing `<`, and `#` for hex |

The old `FirmwareLoader` is entirely commented out, so firmware loading is not an existing feature.

Dropped from the old app: the Locus commands (erase, query, query data) and their `.mtk` and `.csv` files.

## 2. Settings check against v22

v22 reports 39 settings: 38 numbers and the pilot name. The old app has 38 of the 39.

**Missing from the old app: `BFP` (isPrintPressure).** 1 = send the live output, 0 = send none. Default 1.

"Scale" is what the displayed value is multiplied by before sending. Defaults are displayed values.

| Code | Name | Group | Scale | v22 default | Notes |
|---|---|---|---|---|---|
| BFL | liftThreshold | audio | 100 | 0.20 m/s | |
| BOL | liftOffThreshold | audio | 100 | 0.05 m/s | |
| BFQ | liftFreqBase | audio | 1 | 1000 Hz | |
| BFI | liftFreqIncrement | audio | 1 | 100 Hz | |
| BFS | sinkThreshold | audio | 100 | 2.00 m/s | v26: 10.00 |
| BOS | sinkOffThreshold | audio | 100 | 1.90 m/s | v26: 10.00 |
| BSQ | sinkFreqBase | audio | 1 | 400 Hz | |
| BSI | sinkFreqIncrement | audio | 1 | 100 Hz | |
| BRM | rateMultiplier | audio | 100 | 1.00 | v26: 0.50 |
| BSM | speedMultiplier | audio | 100 | 1.00 | |
| BMP | maxBeepDuration | audio | 100 | 0.50 s | |
| BDC | beepDutyCycle | audio | 100 | 1.00 | v26: 0.10 |
| BAM | audioMode | audio | 1 | 0 | 0 = default, 1 = vibration. Better as a drop-down |
| BVL | volume | audio | 1000 | 1.000 | |
| BTT | toggleThreshold | audio | 100 | 20.00 m/s | |
| BZT | buzzerThreshold | audio | 100 | 0.60 m/s | |
| BBZ | useAudioBuzzer | audio | on/off | off | |
| BAC | useAudioWhenConnected | audio | on/off | on | |
| BAD | useAudioWhenDisconnected | audio | on/off | on | |
| BFK | positionNoise | vario | 1000 | 0.10 | |
| BQH | outputQNH | vario | minus 80000 | 101325 Pa | |
| BDM | startDelayMS | general | 1 | 0 | 12000 on TTL GPS models |
| BTH | secondsBluetoothWait | general | 1 | 180 s | |
| BHT | heightSeconds | general | 1 | 3600 s | Idle timeout |
| BHV | heightSensitivityDm | general | 1 | 20 dm | |
| BLD | greenLED | general | on/off | off | |
| BUP | usePitot | general | on/off | off | Stored, but v22 does nothing with it |
| BQS | quietStart | general | on/off | off | |
| **BFP** | isPrintPressure | output | on/off | on | **New to the app.** In v26 it is not saved |
| BOM | outputMode | output | 1 | 1 or 0 | 1 on Bluetooth models. See below |
| BOF | outputFrequency | output | 1 | 5 or 1 | 5 on Bluetooth models. One output every 20 ms x this |
| BRB | uart1BRG | output | 1 | 51 | 115200 baud. See below |
| BR2 | uart2BRG | output | 1 | 624 | 9600 baud |
| BPT | uartPassthrough | output | on/off | on | |
| BUR | uart1Raw | output | on/off | off | |
| BGL | gpsLogInterval | gps | 1 | 1 | 0 stops IGC recording |
| BSN | igcSectorNumber | gps | 1 | 0 | IGC models only. Firmware bookkeeping |
| BFN | igcFileNumber | gps | 1 | 0 | IGC models only. Firmware bookkeeping |
| BPN | pilotName | gps | text | NKN | IGC models only. Limit to 55 characters |

### Things the app must get right

- **Saving.** v22 applies a change at once but writes it to flash only on reset or sleep. If power is lost first, the change is lost. The old app does not mention this.
- **Output modes.** v22 has 0 BlueFlyVario, 1 LK8EX1, 2 LX, 3 FlyNet, 4 none, 5 BFV, 6 BFX, 8 GPS off / serial bridge. The old tooltip offers 7 (OpenVario), which v22 no longer sends, and its limit of 6 blocks 8. In mode 8, USB data goes straight to the Bluetooth module, so it needs a warning.
- **Baud settings.** The old tooltip formula is wrong for v22. It should be baud = 6,000,000 / (BRG + 1). Show the baud rate, and warn that a bad value can cut the connection.
- **IGC sector and file numbers.** Changing these by hand could affect stored flights, so put them behind an "advanced" option.
- **Pilot name length.** v22 does not check the length, so the app must.
- **Model.** The hundreds digit of the minor version gives the model (2 TTL GPS, 3 USB, 4 USB Bluetooth, 5 Bluetooth GPS IGC, 6 TTL GPS IGC, 7 Bluetooth audio emitter, 8 Button). The app can use it to show only what applies.

### v26

v26 reports the same settings list. Firmware 79 and later also has `BSO` (speedOverride) on every model. It is not saved and not in the list, so the app cannot read it back.

## 3. Old app problems to fix

- Some decimals are sent one step low: 0.29 is sent as 28, not 29.
- Reported values above 32767 are rejected, although several settings allow up to 65535.
- A port that fails to open still shows as connected, and a lost connection is not noticed.
- Live readings only work in output modes 0 and 1. Modes 2, 3, 5 and 6 show nothing.
- Each setting has a minimum hardware version, but it is never used.

## 4. Serial connection

- **General:** its own thread, line splitting, safe writes, automatic reconnect, clear status messages, plain list of ports.
- **Bluetooth ports** are hidden, except in advanced mode.
- **No silence check.** The vario is legitimately silent in some output modes, so silence does not mean the connection is lost.
- **Use the chosen baud rate.** Offer 9600, 19200, 38400, 57600 and 115200, default 115200, and let the user type a custom rate.
- **Find the vario by its USB ID.** Look for 0403:6015.
- **Confirming changes.** The vario sends no acknowledgement, so send the setting, then `$BST*`, and compare. Send any that differ again, up to twice, before calling them refused.
- **Interrupt the sound.** The vario does not answer `$BST*` while it is beeping, buzzing or playing the sink tone. Follow it with `$BSD 0 20*`, a silent sound that interrupts it.

### USB ID

Read from a vario on 26 December 2026: vendor 0403, product 6015, an FTDI chip with FTDI's standard ID.

- Other products use the same ID, so a match means "probably a vario". Confirm it by sending `$BST*` and looking for the `BFV` version line.
- If more than one matching port is present, let the user choose.

### Port name clash

Windows can give a USB port the same COM number as a paired Bluetooth device. Windows then opens the USB chip when asked for that port, but jSerialComm 2.11.4 reports only a Bluetooth port with no USB ID. Hiding Bluetooth ports would then hide the vario too.

So on Windows the app looks up ports and their IDs from Windows itself, and uses jSerialComm to open and use the port.

## 5. Additions, all in the first version

- Save settings to a file, load them back, and show what differs from the defaults
- A "save to vario" button that performs the reset, with an explanation
- Drop-downs for output mode, audio mode and baud rate
- Daylight and Night themes, or match the computer (added after the first build)
- The graph glides between readings, still placing them only by `outputFrequency`. It runs up to about one reading behind, so that the next one arrives before it is drawn (added after the first build)
- Climb rate from pressure alone (`PRS`, `_PRS` and `PRX`), with the firmware's Kalman filter, `positionNoise` and output interval (added after the first build)
- GPS panel, shown only while GPS sentences arrive: fix (none, 2D, 3D) from `GSA`, `GGA` and `RMC`, UTC time from `GGA` and `RMC`, satellites in view and the signal strength of each from `GSV` (added after the first build)
- With the user's permission, a check of GitHub for a newer release on opening, and an offer to download it (added after the first build)
- On opening, one try to connect with the port and baud rate that last worked (added after the first build)
- Firmware updates over USB, and reading the vario's firmware and settings into a file. The list comes from `firmware updates` on GitHub or from a local folder, which also receives downloads and saved copies (added after the first build)

### Firmware mode

- The vario's bootloader listens for 200 ms after a start, so the app sends `$RST*` and calls it at once. A vario that is off must be turned on while the app waits.
- It starts the firmware after 1 s of silence, so the app reads a little every 250 ms to stay in firmware mode.
- The bootloader is on the USB socket, or on the UART3 pads of the TTL GPS model, which has no socket. It cannot be reached over Bluetooth, or through the TTL pins of either TTL model.
- The part that starts the firmware is written last, after the rest has been checked. If an update stops partway, the bootloader should keep waiting.
- An update clears the settings, including `BSN` and `BFN`, so an IGC model starts recording at the beginning of its memory again. Its memory should be formatted after an update.

## 6. BSO

`BSO` sets a made-up climb rate for testing, in steps of 0.1 m/s, with 0 for off. It is not saved, so it is in the commands list, not the settings. The list has it for every vario: firmware before 79 ignores it.
