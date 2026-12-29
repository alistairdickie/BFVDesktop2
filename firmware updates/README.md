# Firmware updates

Firmware for Bluefly varios with hardware v22, v23 and v25.

**To update a vario, use the [BFVDesktop2](../README.md) app:** connect the vario by USB and click **Firmware**. The app lists the files in this folder, downloads the one you choose and writes it to the vario. You do not need to download anything here yourself.

## Which file is for which vario

A name such as `BTH_USB_23.1.478.hex` means:

| Part | Meaning |
|---|---|
| `BTH_USB` | Model |
| `23` | Hardware version. It must match the vario |
| `1` | Hardware revision |
| `4` in `478` | Model number. It must match the vario |
| `78` in `478` | Firmware version. Higher is newer |

| Model number | Model |
|---|---|
| 2 | TTL GPS |
| 3 | USB |
| 4 | Bluetooth USB |
| 5 | Bluetooth GPS IGC |
| 6 | TTL GPS IGC |
| 7 | Bluetooth audio emitter |
| 8 | Button |

The app shows the same numbers for a connected vario, and offers only the files that match it.

This folder starts at version 78. If more than one version fits, the app selects the newest. The [version history](VERSION_HISTORY.md) lists what changed in each.

## Before you update

- The vario's settings go back to their defaults. Save them to a file in the app first.
- On models that record flights, download your flights first, then format the memory after the update. New flights may otherwise overwrite old ones.
- The TTL GPS model has no USB socket. Connect a 3.3 V USB serial adapter to its UART3 pads.

## Adding firmware

Add the `.hex` file to this folder on the `master` branch, with a name that follows the pattern above. The app finds it by itself. Use the application-only file, without the bootloader.

Then add what changed to the top of the [version history](VERSION_HISTORY.md). The Button has [its own](VERSION_HISTORY_BUTTON.md), as its versions are numbered separately.
