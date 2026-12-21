Yggdrasil privacy

Last updated 2026-12-21.

Yggdrasil has no account of its own, no analytics, no ads and no crash reporting. Your library stays on your device. It only talks to the services listed below, only for the reason given.

What stays on your device

Your game list (names, file locations, playtime), settings, Home layout, favourites, collections and downloaded art are stored in the app's private storage. Your logins (ScreenScraper password, SteamGridDB, IGDB, iiDB and RetroAchievements keys) are stored encrypted, with a key held in the Android Keystore. App backup is switched off, so Android does not copy this data to your Google account. Uninstalling Yggdrasil deletes it all.

Permissions, and why

All files access: to read your ROM folders and save screenshots and downloads.
Install and delete apps: to install the emulators and tools you pick, and remove ones you ask to remove. Android always asks you to confirm.
Usage access: to count playtime for the games you launch.
Display over other apps: for the in-game overlay.
Accessibility: for the overlay and launcher hotkeys. Yggdrasil only watches for your hotkey button combinations and does not read your screen or what you type.
Write system settings: to change the top screen's brightness from the overlay.
Notifications: to tell you when an emulator or tool has an update.
Internet, network state, foreground service and wake lock: to scrape art, check for updates, and run the Transfer page while it is open.
Close background apps: for Quit game.

What is sent, and where

ScreenScraper (api.screenscraper.fr), while scraping is on: the platform, the game's file name and size, a CRC32, MD5 and SHA-1 fingerprint of the file, your ScreenScraper login, and Yggdrasil's developer ID for the service. Not your folder paths.

SteamGridDB, IGDB (with its Twitch sign-in), LaunchBox and iiDB: game titles, to find art and details. SteamGridDB, IGDB and iiDB use your own keys.

HowLongToBeat, through a community service (hltbapi.codepotatoes.de): game titles, for time-to-beat.

RetroAchievements (retroachievements.org): your username, your key and game numbers, to fetch your progress. Signing out removes your keys, matches and progress from the device.

GitHub, libretro and each emulator's own site: Yggdrasil asks for public release information to find updates, and downloads the APK or core you choose. No account, token or personal data is sent.

The companion's guide search opens DuckDuckGo with the game title and the word walkthrough. Sites you open there see what any browser shows them.

Transfer: a small web page on your local network, only while you have it open, protected by a PIN. Nothing goes to the internet.

Feedback, only when you press Send: your note, and what you choose to attach: app version, device model, Android version, number of screens, the screen you were on, and, off by default, the platform and emulator of the game in front. Never a game title, file path or your library. It goes through a relay run by the developer into the project's issue tracker, or through Android's share sheet to wherever you send it.

Not collected

No location, contacts, photos, device identifiers or advertising data. No analytics or crash reports.

Source builds

A build you make yourself has no ScreenScraper developer ID built in, so scraping needs your own keys.

Changes

If this changes, the new version ships with the update and the date above changes. Questions go through Settings > About > Send feedback.
