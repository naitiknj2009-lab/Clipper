# NJ Launcher 0.5.0

**Status: 0.5.0 changes are not yet compiled or tested.**

## Build
Push the contents of this folder (including `.github`) to the root of a GitHub repository.
Open Actions > Build APK and download the `NJLauncher-APKs` artifact.
Locally: JDK 17, Android SDK 34, Gradle 8.7, then `gradle assembleDebug`.

## Install
Copy the APK to the tablet, allow installs from that source, open it, then press Home and choose NJ Launcher
(or Controls > Default home app). Each CI run uses a new debug key: uninstall the old build before updating.

## Included
Home registration, app detection, launching, search, drag to reorder, dock (drag onto it, up to 8),
long-press and release for the menu, folders, widgets, icon size, labels, wallpaper dimming, swipeable pages, light/dark/automatic theme, accent colors, backup export and import (widgets not included), app library with categories and recents, recent searches, control panel with volume, brightness and rotation, dock size, position and labels, reduced motion, hide, settings shortcuts, saved layout, portrait/landscape.

## Not yet built
Dragging between pages, contacts search, custom animations, performance modes, real blur.

## Compatibility
minSdk/targetSdk 29, no native code (ARM64 fine), no libraries beyond Kotlin, no internet permission. Unverified on device.

## Test on the tablet
Set as Home; open apps; reorder and dock, then reboot; folders; add, configure, resize and remove a widget; rotate; install and uninstall an app.
