# Developing BFVDesktop2

The [README](README.md) has the list of classes, and [FEATURES.md](FEATURES.md) has the design notes.

## Run from the source

With IntelliJ and Java 21, open this folder, open `src/bfvdesktop2/App.java` and click the green arrow by `main`.

## Checks

Run `main` in `UsbPortsTest`, `DeviceTest` and `AltitudeGraphTest` (in `test/`). No vario is needed.

## New release

1. Change the version and date in `AppInfo.java` and at the top of `README.md`, then commit and push.
2. Tag that commit with the version, such as `v2.0.1`, and push the tag. GitHub builds every download ([release.yml](.github/workflows/release.yml)) and puts them in a draft release.
3. Check the draft on the Releases page and publish it.

To package only for the computer you are on, run `java packaging/Package.java` with a JDK 21. On Windows this needs WiX 3; adding `app-image` makes a folder with the app instead, without it.
