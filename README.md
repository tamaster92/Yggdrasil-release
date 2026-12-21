# Yggdrasil

A home launcher for the AYN Thor, the dual-screen Android handheld. The top screen is a showcase that follows whatever you focus. The bottom screen is the control surface. It is built in Kotlin and Jetpack Compose, and everything works by gamepad alone, with touch on the bottom screen as a bonus.

**THIS PROJECT WAS DEVELOPED WITH THE AID OF CLAUDE CODE**

Status: a beta for the AYN Thor. It is built and tested on that device only. English only; other devices are untested and unsupported.

## What it does

- **Library.** Scans your ROM folders on internal storage and the SD card, groups games by system, and shows them in a cover-flow view.
- **Showcase.** Scrapes covers, hero art, screenshots, manuals and videos from ScreenScraper and SteamGridDB, and shows them on the top screen.
- **Launching.** Starts games in RetroArch, Dolphin, PPSSPP, Flycast, ARMSX2, Azahar, DuckStation, WatermelonDS and many other emulators from profile files. A setup wizard detects what you have installed, then downloads and installs the emulators and tools you choose, or opens their Play Store page.
- **Overlay and companion.** Select + Y opens an overlay over a running game on the bottom screen, with brightness, volume, performance readouts, Screenshot and Quit game. The companion shows a web browser for guides, the game's manual, keyboard-key shortcuts and widgets while the game keeps running on the top screen.
- **Achievements.** RetroAchievements progress per game, plus nine achievements of Yggdrasil's own.
- **Playtime.** Per game and per system, by week, month, year and all time.
- **Transfer.** A small web page on the Thor so you can upload games from a PC over Wi-Fi.
- **Widgets and themes.** An editable home with built-in widgets, theme packages you can share, and a theme editor on the device.
- **Sounds and music.** Soft interface sounds and background music, both optional.
- **Updates.** Checks weekly for new versions of the emulators and tools it installed, and tells you when one is ready.

## Install

1. Open the **Releases** page of this repository and download the newest `yggdrasil-*.apk`.
2. Copy it to the Thor and open it, or install it from a PC with `adb install -r yggdrasil-*.apk`. Android will ask you to allow installs from the app you opened it with.
3. Press Home on the Thor and choose Yggdrasil as the home app. The first run opens the setup wizard, which explains each permission as it asks for it.

Yggdrasil is distributed as a sideloaded APK, not through Google Play: it needs all-files access and the ability to install apps, which Play does not allow.

A walkthrough of every feature is in [docs/USER_GUIDE.md](docs/USER_GUIDE.md). Feedback and bug reports go through Settings > About > Send feedback.

## Build from source

Needs JDK 17 (`JAVA_HOME`) and the Android SDK with platform 35 (`ANDROID_HOME`).

```powershell
./gradlew assembleDebug            # debug APK
./gradlew test                     # unit and screen tests
./gradlew ktlintCheck detekt       # lint (ktlintFormat fixes formatting)
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

A source build has no ScreenScraper developer account built in, so scraping needs your own keys. CI runs lint, tests and a debug build on every pull request.

## Licence

Yggdrasil is free software under the GNU General Public License, version 3. See [LICENSE](LICENSE). You may use, study, change and share it, and anything you distribute that is based on it must also be under the GPL-3.0 with its source. The bundled fonts keep their own SIL Open Font Licences (see `core-design/src/main/assets/licenses`), and the libraries it uses keep theirs. The full list is under Settings > About > Licences.

## Privacy

No account, no analytics, no crash reporting. What the app stores and what it sends to which service is in [PRIVACY.md](PRIVACY.md), and under Settings > About > Privacy.

## Safety

Yggdrasil never bundles ROMs, BIOS files or cover art. API keys and the signing keystore are never committed. Scraper and RetroAchievements keys are entered on the device, and stored encrypted there.
