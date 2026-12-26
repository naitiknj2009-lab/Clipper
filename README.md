# NJ Launcher 1.3.0

A lightweight, glass-style Android tablet launcher. Single Kotlin file, no
libraries beyond the Kotlin standard library, no internet permission, no
account, no ads or trackers. Built for the Lenovo Tab M10 (Android 10,
API 29, ARM64, 3 GB RAM), portrait and landscape.

**Status: 1.3.0 is not yet compiled or tested.** 1.2.0 compiled on GitHub
Actions and passed a virtual-device (Android 10 emulator) UI test with no
crashes and no issues found, screenshot verified. 1.3.0 adds generated
wallpaper presets on top of that code; it has only been written and
carefully re-read so far. The first real check is the GitHub Actions build
below, then the emulator UI test, then the tablet. Nothing here is claimed
working until CI compiles it and it is tried on the device.

## What's new in 1.3.0 (iOS-style wallpapers)

Original generated wallpapers (no copied Apple artwork): each preset is a
diagonal gradient base with large soft radial glow blobs, drawn once into a
bitmap, like iOS abstract wallpapers.

- **Six presets** in Settings: **Teal** (default), **Aurora** (green),
  **Sunset** (purple/orange), **Nebula** (violet), **Graphite** (dark
  grey), **Pastel** (light pink/blue — text and glass switch to light-mode
  colours automatically), plus **System wallpaper** to use your own.
- **Apply as system wallpaper** (Settings) sets the current preset as the
  device wallpaper too, so the lock screen and other launchers match.
  Uses the normal `SET_WALLPAPER` permission; nothing is sent anywhere.
- The chosen wallpaper is included in backup export/import.

## What's new in 1.2.0 (Liquid Glass look)

Matched to the iPadOS 26 reference look, with original artwork only:

- **Built-in teal-to-blue gradient background** by default (now the Teal
  wallpaper preset; see 1.3.0 above). Text turns white on the gradient,
  and the gradient runs under a translucent status bar.
- **Glass icons by default:** translucent squircle tiles with a partly
  desaturated icon and a white highlight edge, like clear iPadOS icons.
  Settings > Icons: color (solid tiles) / glass / clear (fully
  desaturated). Changing style reloads the icon cache.
- **Three glass widget cards** across the top: an analog clock (drawn by
  hand, tap opens your Clock app), a date card (weekday, big day number,
  month; tap opens Calendar), and a battery card (percentage and charging
  state; tap opens battery settings). Long-press any card for edit mode.
- The **Controls** pill is now a small glass "•••" circle button, the
  dock is more translucent with a brighter edge, the Search pill is
  smaller with a magnifier glyph, icons are a little larger by default,
  and grid spacing is airier.

## Build

Push the contents of this folder (including `.github`) to the root of a
GitHub repository, then open **Actions > Build APK** and download the
`NJLauncher-APKs` artifact (debug and release APKs; the release build is
debug-signed so it installs — use your own key before distributing it).

Locally: JDK 17, Android SDK 34, Gradle 8.7, then `gradle assembleDebug`
(or `assembleRelease`). `compileSdk` is 34; `minSdk`/`targetSdk` stay 29,
and no API above 29 is used without a version guard.

## Install

Copy the APK to the tablet, allow installs from that source, open it, then
press Home and choose **NJ Launcher** (or Controls > Library, widgets and
more > Default home app). Each CI run uses a new debug signing key, so
uninstall the old build before installing a newer one. Layout and settings
persist across restarts (SharedPreferences, local only).

## Included

- **Home screen:** glass clock/date/battery widget cards, installed-app detection,
  squircle icon tiles, launching with a scale-up animation, swipeable
  pages with page indicators (can be turned off), drag to reorder,
  long-press-and-release menu, folders (create, rename, delete, take apps
  out, 4-icon glass preview, glass popover grid when opened), hide apps,
  saved layout.
- **Edit mode:** long-press a widget card or the page dots, or use
  More/Settings/Controls > Edit home screen. Icons jiggle (unless reduced
  motion or battery mode), tapping an icon opens its menu instead of
  launching, and a **Done** pill (top-right) exits. The app menu also has
  **Move to previous/next page** when there is more than one page.
- **Dock:** floating glass dock, seeded with sensible apps on first run,
  drag apps onto it (up to 8), drag within it
  to reorder, optional labels, size and top/bottom position, press
  magnification (can be turned off), and an option to append up to 3
  recently opened apps that are not already docked.
- **Liquid Glass look:** translucent glass surfaces with an accent border
  over your wallpaper, wallpaper dimming, light/dark/automatic theme,
  accent colors, and **glass intensity** (low/medium/high) that refreshes
  live. This is translucent layering, not real-time blur (see below).
- **Grid:** automatic columns, or fixed 4/5/6/7/8; icon size; labels on/off.
- **Animation:** page-transition speed (fast/normal/slow) and style
  (slide/fade/none), reduced-motion switch, animated dialogs and folders.
- **Performance modes:** balanced; **battery** (page and app-open animation
  off, glass forced to low alpha); **memory** (icon cache cleared when the
  launcher leaves the foreground, dock magnification off). No background
  services, no continuous animations outside edit mode.
- **Control panel:** media volume slider; brightness and auto-rotate when
  write-settings access is granted (otherwise a button opens the system
  grant screen); shortcuts to Wi-Fi, Bluetooth, airplane mode and display
  settings (Android does not let a launcher toggle these directly, so the
  real system screens open); launcher light/dark; Android settings; edit
  home screen; library/widgets/more.
- **App Library:** all apps A–Z, categories, recently installed, recently
  opened here, recent searches with clear-history.
- **Search:** tap the Search pill above the dock; instant app search; matching settings shortcuts (Wi-Fi,
  Bluetooth, airplane mode, display, wallpaper, default home app, Android
  settings, App Library, launcher settings, Controls) appear after apps.
  **Contacts in search is opt-in** (off by default): turning it on asks for
  the contacts permission; if granted, queries of 2+ characters also show up
  to 8 matching contacts, and tapping one opens the dialer with the number.
  The lookup is a small synchronous query capped at 8 rows. Denying the
  permission keeps the feature off.
- **Widgets:** add via the system widget picker, configure, resize
  (wider/narrower/taller/shorter), move left, remove — through the official
  AppWidget APIs.
- **Settings & backup:** everything above, choose wallpaper, export/import
  backup as JSON (layout, dock, folders, hidden apps and all settings;
  widgets are not included), reset layout only, or reset **all** launcher
  settings (with confirmation). Hidden apps can be unhidden one by one or
  all at once (More > Hidden apps).

## Not yet built

- Real-time background blur: Android 10 has no public blur-behind API for
  launchers, so glass is translucent layering over the wallpaper instead.
- Dragging an app to another page by holding it at the screen edge — use
  the app menu's Move to previous/next page instead.
- Drag-to-place/resize widgets on the grid — widgets sit in a row above the
  grid and are sized from the Manage widgets menu.
- Dragging folders into the dock (folders stay on the home screen).

## Compatibility

`minSdk`/`targetSdk` 29 (Android 10), no native code (ARM64 fine), no
dependencies beyond Kotlin, works offline, no root, no Google services, no
account. Permissions: request-delete-packages (uninstall menu), write
settings (brightness/rotation, only after you grant it), read-contacts
(only asked if you turn on contacts search), and set-wallpaper (normal
permission, only used by "Apply as system wallpaper"). Unverified on
device.

## Test on the tablet

1. Install, set NJ Launcher as Home, reboot — home screen, dock and layout
   should come back.
2. Open apps from grid and dock; swipe between pages (try slide, fade and
   none, and each animation speed); rotate portrait/landscape.
3. Reorder by dragging; dock and undock apps; create/rename/delete a
   folder; hide an app, then unhide just that one (More > Hidden apps).
4. Edit mode: long-press the date card — icons jiggle, tap opens the
   menu, Done pill exits. Move an app to the next/previous page from its menu.
5. Grid columns 4–8 and back to automatic; glass low/medium/high (widget
   cards, dock and pills should update immediately); Wallpaper Teal/
   Aurora/Sunset/Nebula/Graphite/Pastel/System (Pastel should flip text
   dark), then Apply as system wallpaper and check the lock screen;
   Icons color/glass/clear (icons reload); page indicators
   off/on. Check the dock was seeded on first run and icons are uniform
   squircle tiles; open a folder and check the glass popover grid.
6. Dock magnification on/off; recent apps in dock on (open a few apps
   first); performance battery (no page animation, fainter glass) and
   memory (no magnification) modes.
7. Tap the Search pill, search an app; search "wifi" and "settings" for
   shortcuts; Back should close search back to the pill; turn on
   Contacts in search, allow the permission, search a contact name and tap
   it (dialer should open); also try denying the permission.
8. Controls: volume, brightness (grant access when asked), rotation,
   Android settings and Edit home screen buttons.
9. Add, configure, resize and remove a widget; install and uninstall an
   app and check the grid updates.
10. Export a backup, change some settings, import it back; finally try
    Reset all launcher settings and confirm defaults return.
