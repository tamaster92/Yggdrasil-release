# Yggdrasil user guide

This guide covers every feature as it works in the 0.9 beta. Screens are named as they appear on the Thor. The top screen shows the focused thing large, and the bottom screen is where you move around.

## Controls

| Button | What it does |
|---|---|
| D-pad | Moves focus. A gold ring shows what is focused |
| A | Selects |
| B | Goes back one level. On Home it does nothing |
| X | Opens the X menu from Home |
| Y | Opens the Options menu for whatever is focused |
| RT | Swaps what is on the two screens. Your cursor stays where it was (change it in Settings > Controls) |
| LB and RB | Switch tabs and filters on screens that have them |
| Select + Y | Opens the overlay during a game (change it in Settings > Controls) |
| LT | Opens the task switcher (Android's recent apps, on the top screen) while Yggdrasil is in front |
| Select + A | Opens All apps while Yggdrasil is in front |
| Select + Y | Opens Settings while Yggdrasil is in front (over a game it is the overlay) |
| Select + X | Opens Search while Yggdrasil is in front |
| Select + B | Opens Transfer while Yggdrasil is in front |
| Select + Start | Opens the feedback note box |
| Start | Opens the debug menu |

The bottom screen also works by touch.

## First run

The setup wizard runs once and has eight steps. Next is at the bottom of every page and B goes back one page.

1. **Welcome.** The Yggdrasil tree draws itself.
2. **Permissions.** Four are needed before Next works: all-files access, display over other apps, the overlay hotkey (accessibility) and change system settings. Four are optional: set as home app, notification access, usage access and install unknown apps (lets Yggdrasil install emulators and Shizuku). Each row opens Android's own screen.
3. **Shizuku.** Optional. Install it (Yggdrasil downloads it from its official releases), start it, and allow Yggdrasil. Needed for Quit game, overlay screenshots and frame rate.
4. **Launcher settings.** Theme, interface sounds, music, boot animation, which screen apps open on, clock, button hints and haptics, with a live preview.
5. **Emulators.** Every platform with its emulator. Press A on one to tick the emulators you want, install any that are missing, and press Y to make one the default. An emulator that is not installed cannot be ticked until it is. For RetroArch cores, choose **Allow access to RetroArch's cores** once (pick the `cores` folder inside RetroArch); after that Setup shows which cores are installed and downloads missing ones from libretro. Emulators from the Play Store open their store page instead.
6. **Game folders.** The ROM folders found on internal storage and the SD card. Press A to include or skip one, or add a folder yourself.
7. **Tools.** Optional apps in four groups (Device tools, Emulation helpers, Fun, Games). Press A on one to install it; ZArchiver and Solid Explorer open the Play Store. Each app installed here is added to the Tools popup on Home. Nothing on this page is needed to go on.
8. **Accounts.** Optional keys for ScreenScraper, SteamGridDB, IGDB, iiDB and RetroAchievements. Each has a Test button.
9. **Finalize.** A summary, then Open Yggdrasil. It can scan your folders and fetch art and details for you as you leave.

Fix problems later in Library > Health. To run the wizard again, open Library and choose Setup wizard.

## Home

The bottom screen is a grid of system tiles that scrolls sideways, with a Continue widget (your last played game, with Resume) and a RetroAchievements widget. The top screen shows the focused system, its game count and hours, and a fan of covers.

Open a system with A. The system view is a cover-flow carousel with filter chips (All, Favourites, A to Z, Genre, Unplayed). LB and RB change the filter. Press A on a game to open its page, which has Play, favourite, the Achievements tab, Media and Details.

### X menu

Eight destinations: Apps, Achievements, Settings, Emulators, Library, Search, Edit home and Transfer.

- **Apps.** Every installed app. System apps are hidden until you choose Show system apps. Y on an app offers Open, Match to a game (art and playtime), Hide app (and Unhide, shown under Show hidden apps) and Uninstall (Android asks you to confirm; system apps do not offer it).
- **Search.** An on-screen keyboard on the bottom screen and results on the top.
- **Emulators.** Installed and available emulators and a profile per emulator. Open an installed emulator's profile and choose **Open** at the top of the General tab to start the emulator itself on this screen, so you can set up its folders, BIOS and controls. Press B in the emulator to come back. Press **X** on this screen to add an emulator of your own: an emulator app or a RetroArch core, the systems it is for and a name. It then shows up in Change emulator, and its profile has **Remove**. Press **Y** on an emulator for Rename, Make primary and (for your own) Remove.
- **Library.** Counts, Scan now, scraping and a health check.

### Options menu (Y)

Y opens a menu for whatever is focused. Examples:

- **Game:** Play, add to favourites, Edit details, Choose art, Fix match, Fix RetroAchievements match, Change emulator, Add to a collection, Open companion, Hide game (or Unhide game).
- **System tile (Home):** Open, Rescan this system, Set default emulator, Move tile, Remove from home.
- **App:** Open, Match to a game, Hide app, Uninstall.

**Choose art** lists every scraped option per type (cover, hero, video and more) so you can pick a different one. **Fix match** searches again by title when a game was scraped as the wrong one.

**Platform art:** each platform tile on Home gets a console photo, and its page on the top screen gets a themed backdrop, both from ScreenScraper. They download by themselves when the app starts with a ScreenScraper login, or when you press Start under Library tools, and need Wi-Fi. A platform ScreenScraper has no picture for keeps its icon. To pick a different one, press Y on a platform tile and choose **Choose art**: LB and RB switch between Tile and Backdrop, and A uses the highlighted picture.

## Updating emulators and tools

Yggdrasil checks once a week, in the background, for newer versions of the emulators and tools it installed, and sends a notification when some are waiting (it asks once for notification permission). Open **Emulators** and press A on the first row to check right away.

- An emulator with an update shows "Update to <version>" on its row; Y > Update installs it over the old one. Tools show a dot in the Tools popup and a Y > Update item.
- **Update all** asks first, then downloads each one in turn; Android asks you to confirm every install.
- Setup always installs the newest version, not an older pinned one.
- Dolphin, DuckStation, the M64Plus FZ apps and Yaba Sanshiro 2 Pro come from the Play Store and cannot be compared from here. Their rows say "Check Play Store for updates", and Y > Open Play Store page jumps there.

## Launching and playing

Press Play on a game. Yggdrasil starts the emulator on the top screen using the system's emulator profile. Supported emulators in this beta: RetroArch (MS-DOS, Commodore 64 and Amiga too, and under Change emulator extra cores such as FCEUmm, Nestopia, bsnes, BlastEm, PicoDrive, Gearboy, gpSP, VBA-M, Mupen64Plus-Next, PCSX ReARMed, Beetle PSX HW, Yabasanshiro, Stella 2014, Handy, Beetle SuperGrafx, melonDS, PPSSPP and Flycast; NES, NES, SNES, Master System, Sega Genesis, Sega CD, Sega Saturn, Sega Saturn, PC games (DroidDeck), Game Boy, Game Boy Color and Game Boy Advance), Dolphin (GameCube), PPSSPP (PSP), Flycast (Dreamcast), ARMSX2 and NetherSX2 Turnip (PS2), Cemu (Wii U), ARMSX3 and aps3e (PS3), Peanuts Native, Eden and Eden Duo (Nintendo Switch), Banana Native and Cherry Native (Nintendo Switch 2, single-file .nup games), Vita3K+ and Vita3K (PS Vita), Joey64, M64Plus FZ, M64Plus FZ Pro and Gopher64 (Nintendo 64), Xendroid+, XenDroid and X360 Mobile (Xbox 360, pick any in Set default emulator), hakuX and X1BOX (Xbox) Swiff and ARMFlash (Web: Flash, HTML5, Scratch and more; set up in Swiff's Frontend sync or ARMFlash's Config > Frontends), DuckStation and ARMSX1 (PlayStation), Azahar RF, Azahar and Citra MMJ (Nintendo 3DS) and WatermelonDS, melonDS and SeedlessDS (Nintendo DS).

**WatermelonDS needs one setting.** It only starts games from folders it knows. Open WatermelonDS once, go to its settings, add your Nintendo DS folder (for example `ROMs/Nds`) as a ROM folder, and pick a save folder. Until then it shows "Could not find ROM". Add the system's own folder (the one Yggdrasil scans), not a folder above it.

**Vita3K+ and Vita3K run installed games.** A Vita game in `ROMs/vita` is a small shortcut file (`.dpt`) holding its title id, for example `[vita_game_id] PCSA00011`. Install the game inside Vita3K+ first (open it from Emulators, then Install App), with the firmware set up, and Yggdrasil starts it by that id.

**Xendroid+ needs its own setup first.** Install Xendroid+ (it installs next to the original XenDroid), open it once from Emulators, and go through its setup wizard. Games do not start from Yggdrasil until that is done.

**DuckStation needs a PlayStation BIOS.** Install DuckStation from the Play Store, open it once from Emulators, and add a PS1 BIOS file in its settings. Until it has one it says "No BIOS image found". A multi-disc game shows once, as its `.m3u` playlist; the single `.bin` track files are not listed, so keep a `.cue` (or `.chd`, `.pbp`, `.iso`) next to them.

**Azahar RF needs its first-run setup.** Open it once from Emulators, press Get started and finish its steps. Games that Azahar reports as encrypted, and `.cia` install files, do not run.

If something is wrong the launch screen says what: the emulator is not installed (with a link to install it), a BIOS file is missing, or the game file cannot be found.

Playtime is recorded from the moment the game opens to the moment the emulator closes.

## The overlay

Press **Select + Y** during a game. The overlay opens on the bottom screen, and the game keeps its place on the top screen. Covering the game makes the emulator stop running. B or Resume game brings it back with the controller. ARMSX2 shows its own pause menu while covered, so press A in it once after resuming.

Tabs, switched with LB and RB:

- **Quick:** Resume game, Screenshot (saved to `Pictures/Yggdrasil`), Swap screens, Companion, Quit game.
- **Achievements:** unlocks this session and the game total.
- **Performance:** read-only. Frame rate (measured just before the pause), CPU and GPU temperature, battery and fan speed.
- **Device:** brightness of each screen, media volume and battery. Left and Right change a row by 10%.

Quit game closes the emulator and ends the play session. Screenshot, Quit game and the frame rate need Shizuku to be running (see Setup requirements).

## The companion

Open it from the overlay or from a game page. The game keeps running on the top screen while the bottom screen shows:

- **Guides:** a small web browser that opens on a DuckDuckGo search for "game title walkthrough". Switch to My files for your own guides.
  - Your own files live in `/sdcard/Yggdrasil/guides`. Put a PDF, picture or text file in a folder named after the game, or name the file after the game. Anything in an `_all` folder shows for every game.
  - In the reader, Left and Right turn pages, Up and Down scroll, B goes back.
  - In the browser, B steps back through pages first, then leaves the companion.
- **Manual:** the game's manual from ScreenScraper, downloaded the first time you open this tab (it needs Wi-Fi and a scraper login). If none exists it says so.
- **Shortcuts:** record a button combination of two or more buttons held together, choose a keyboard key, and holding the combination presses that key inside the game. You then bind that key to Save state, Load state, Fast forward and so on in the emulator's own settings. Open a shortcut to Test, change its key or remove it. The overlay hotkey cannot be reused as a shortcut.
- **Widgets:** time, battery, this session and total played.

Shortcuts need the accessibility service to be on (see Setup requirements). The first button of a combination is also seen by the game.

## Achievements

The Achievements screen has two chips, RetroAchievements and Yggdrasil.

- **RetroAchievements:** per game progress for games Yggdrasil matched to RetroAchievements. Yggdrasil only reads your progress, and unlocks still happen in the emulator. It matches SNES, GameCube, PS2, Dreamcast and PSP games by file hash, then by title. Settings > Accounts has a switch to count hardcore unlocks only. A game's Y menu has Fix RetroAchievements match.
- **Yggdrasil:** nine achievements of its own, such as first launch, ten and fifty games played, ten hours, a seven-day streak, a night owl and a library of 100 games.

After a session Yggdrasil reads your progress again and shows a toast for new unlocks. Opening a game page also refreshes that game, at most once every ten minutes.

## Playtime

Open it from the Achievements screen. It shows the week, month, year and all time, by system or by game, with a bar chart on the top screen.

## Transfer

Open Transfer from the X menu. The bottom screen shows the Thor's address and a QR code, and the top screen shows a PIN. On your PC, on the same Wi-Fi, open the address in a browser, enter the PIN, and drag games onto the page. Pick the library location for each system in "Save to" (internal storage or SD card). Uploads only accept file types the system's profile lists, ask before overwriting, and carry on from where they stopped if the connection drops. B stops the server. Keep the screen on, because Wi-Fi may be turned off when the Thor sleeps.

## Home layout and widgets

Edit home (X menu) lets you add, move, resize and remove tiles and widgets. A picks an item up, the D-pad moves it and A drops it. Y on an item offers Resize, Widget settings and Remove from home.

Built-in widgets: Continue playing, RetroAchievements, Recently played, Random game (Y > Pick another game), Clock, Battery, Playtime this week, Device stats and Now playing. Now playing needs Notification access for "Yggdrasil Now playing" in Android's settings.

## Themes

Settings > Themes lists the installed themes and opens the theme editor, with tabs Colours, Type, Shape and Share. Share sends the theme as a `.yggtheme` file through Android's share sheet or writes it to Downloads, and imports one you receive from any folder with Android's file picker. A `.yggtheme` file is a zip holding the theme, its widgets and an optional preview picture, and it holds no code; Yggdrasil refuses a file with anything else inside. Older `.yggtheme` files that are only the theme's JSON still import.

The Colours tab lists twelve colour roles (accent, focus, background, surface, tiles, popups, hotbar, top screen backdrop, text, success, warning, danger). Pick one to open the colour picker: Left and Right move the Hue, Saturation and Brightness sliders, or type a hex colour, and both screens change as you go. Reset to theme puts the theme's own colour back. The Shape tab adds the focus style (Ring, Glow, Underline or Fill), tile gap, outline width, shadow and app icon shape, and the Type tab adds the Pixel, Orbitron, Oswald, Playfair, Silkscreen, Terminal, Bungee and Audiowide title fonts. A `.yggtheme` file can set the same things (`focusStyle`, `borderWidth`, `shadow`, `tileGap`, `iconShape` under `shape`; `tile`, `popup`, `hotbar`, `backdrop`, `focus`, `success`, `warning` under `colors`).

The Images tab sets a picture behind Home and another behind the top screen. Choose opens Android's picture picker, the picture is shrunk to fit, and Dim and Blur keep text readable. Pictures travel inside a shared `.yggtheme` (up to three, 2 MB each, 16 MB in all). A theme folder can also name them in `theme.json` (`images` with `home`, `top`, `dim` and `blur`) and hold the files in its `images` folder.

The Sounds tab lists the interface sounds (Focus, Select, Back, Open, Close, On, Off, Error, Achievement, Startup, Launch, Swap) and a Music track. Open one to hear it, choose a WAV or OGG file (up to 300 KB) to replace it, or go back to the theme's own or the built-in sound. A theme can carry one looping music track (OGG or MP3, up to 5 MB) that then shows in Settings > Sounds > Music while that theme is selected. In a theme folder, sounds go in a `sounds` folder named for the sound, such as `focus.wav` or `music.ogg`; a shared `.yggtheme` holds them in the same place (16 MB package limit).

Theme folders live in `/sdcard/Yggdrasil/themes/`, one folder per theme with a `theme.json`. A theme can define its own widgets in `widgets/*.json`, with no code. `README.txt` and `WIDGETS.txt` in that folder describe the files, and `_example` is a working example. A broken theme file is skipped with a note under Theme > Colours and never stops Home opening. The debug menu has a switch to reload themes when their files change.

## Settings

Categories: Display, Controls, Library, Accounts, Performance, Themes and About.

When a game that uses one screen starts, the bottom screen opens the in-game panel (Shortcuts, Widgets, Manual, Guides) by itself and the game keeps running on top; B returns to Home. 3DS and DS games use both screens, so they keep Home. Settings → About shows the installed version and has **Check for updates**, which asks GitHub for the latest release and tells you in a message whether a newer one exists. While the repository is private GitHub only answers to a read-only token: add `"githubToken": "..."` to `scrapers.json` (a fine-grained token with read access to the repository's contents) and it is saved on the device. It only checks; install the new APK as in `docs/BETA.md`.

Settings → Display → **Open apps on** decides which screen an app or emulator opens on when you press Open: **Ask each time** (the default, with Top screen, This screen and Cancel), **Top screen**, or **Bottom screen**. Games always start on the top screen. With one screen there is nothing to choose.

Settings → Display → **Boot animation** (on by default) plays a short Yggdrasil start-up on both screens each time the launcher starts, such as after a reboot: a gold tree draws itself and the name fades in, about 2.5 seconds. Any button or a tap skips it. It does not replay when you come back to Home from a game or an app. Switch it off there if you would rather go straight to Home.

- **Controls:** remap the overlay hotkey and the five launcher hotkeys (screen swap, task switcher, All apps, Settings, Search, Transfer). Pick one, record a new combination of buttons held together (LT, L3 and R3 also work alone), or reset it to its default. Two hotkeys cannot share a combination. The launcher hotkeys only work on Yggdrasil's own screens, not over a game (the screen swap also works on the overlay), and the task switcher needs Shizuku.
- **Accounts:** scraper accounts, the RetroAchievements account, the hardcore-only switch and toasts.
- **Performance:** one button, Open device settings, which opens Android's own Settings app for fan, power and charging options. The fan speed and temperatures show in the overlay's Performance tab.
- **Library:** **Scan on start** (off by default) looks for new games a few seconds after Yggdrasil starts. **Show hidden games** brings back games you hid with Hide game on the Y menu; hidden games stay out of the lists, counts and Random. **Default sort** (A to Z, Last played, Release date or Most played) sets the order of the game lists. **Rescan library** reads the game folders now.

## Accounts and keys

Scraper and RetroAchievements keys are typed on the device or imported from a file you make yourself. Never share the file or put it in a repository.

Release builds carry the ScreenScraper developer pair, so there you only add your own ScreenScraper login (`ssUser`, `ssPassword`) and can leave `ssDevId` and `ssDevPassword` out. A build made without the pair asks for them.

Create `/sdcard/Yggdrasil/scrapers.json`:

```json
{
  "ssDevId": "",
  "ssDevPassword": "",
  "ssUser": "",
  "ssPassword": "",
  "sgdbKey": "",
  "raUser": "",
  "raKey": ""
}
```

Fill in the keys you have, then use Import in Settings > Accounts > Scraper accounts and Test logins (or type the keys in Setup > Accounts). Delete the file when you are done. ScreenScraper needs its own developer ID and password plus your account, SteamGridDB needs an API key, and RetroAchievements needs your username and web API key from retroachievements.org > Settings > Keys.

## Setup requirements

- **Shizuku.** Quit game, the overlay Screenshot, the frame rate and the shortcut keys use Shizuku. Install Shizuku and start it. It stops when the Thor reboots, so start it again after a reboot, or set it to start itself in its own settings.
- **Accessibility service.** Switch on "Yggdrasil overlay hotkey" in Settings > Accessibility. It reads button presses only.
- **Other permissions:** all-files access, change system settings, usage access, and draw over other apps. The setup wizard links to each one.

## Feedback

**Send feedback to the developer.** Settings > About > Send feedback, or Select + Start and choose "Send to the developer". Pick Bug, Idea or Other, write a note, and choose what to attach: app version and device, where you were, and (off by default) the platform and emulator of the game in front. The preview shows exactly what is sent. Send creates an issue through a small relay service; **Share instead** hands the same text to Android's share sheet (email, chat) when sending is not possible. Never sent: your logins, file paths, game titles or library. At most one report a minute.

**Test notes (development builds only).** Select + Start opens a note box with a Save note button, and Settings > About has Export feedback file. Public releases only show Send to the developer. Save note stores a line with the screen and the focused item. To get the notes out, press Start for the debug menu and choose Export feedback notes, which copies them to your Downloads folder as a text file.

Builds made for development have a debug menu (press Start) with switches for testing, such as a fake 2,500-game library, forcing launch errors and reloading themes. Public releases do not include it.

## Known limits

- The first button of a Shortcut combination reaches the game as well.
- A screen swap affects the companion's Test button, which only sends to the top screen.
- Games stored inside a `.zip` can only be matched to RetroAchievements by title.
- NES, SNES, Master System, Sega Genesis, Sega CD, Game Boy, Game Boy Color, Game Boy Advance, GameCube, PS2, Dreamcast, PSP, Nintendo 3DS, Nintendo DS, PlayStation, PlayStation 3, PS Vita, Wii U, Nintendo Switch, Nintendo 64, Xbox and Xbox 360 are set up. More systems and emulators come later.
- Nintendo Switch lists the base games in your `.nsp` and `.xci` files, plus the entries Peanuts Native writes to its Frontend folder. A game with a Peanuts entry shows once and opens in Peanuts Native; the others open in Eden, which needs your own keys and firmware and the switch folder added under its game folders. Updates and add-ons are not listed.
- Switching Wi-Fi off during sleep is the Thor's own SleepManager setting. It can interrupt a Transfer.
