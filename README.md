# LiLiPlayer 0.4.0

An IPTV player for Android TV and Fire OS devices. Supports Xtream Codes and M3U profiles, Live TV, Movies, TV Series, Favorites, Watch History, Search, and the Media3 player.

**Status:** The data parsers (M3U, Xtream, XMLTV) have been compiled and tested. The complete Android code has not yet been fully compiled or tested on a physical device.

## Important Notes

- Profile passwords are stored on the device without encryption.
- Unencrypted network traffic is permitted because most IPTV servers use HTTP.
- "Popular" rows are sorted according to provider ratings. Since M3U playlists do not contain ratings, the original playlist order is used.
- The catalog is downloaded again every time the app is opened.
- The APK is debug-signed for personal installation. A release signing key is required for publishing on app stores.

## Building the App

- **Android Studio:** Open the project folder, wait for Gradle synchronization, then select Build > Build APK(s). JDK 17 or newer is required.
- **Terminal:** `./gradlew testDebugUnitTest assembleDebug`
- **GitHub:** Upload the project contents to a repository. Download the APK from the "APK Build" artifact under GitHub Actions.

APK output path: `app/build/outputs/apk/debug/app-debug.apk`

## Installing on Fire TV

1. Enable ADB Debugging under Developer Options on your device.
2. Run `adb connect DEVICE_IP:5555`.
3. Install the APK using `adb install -r app-debug.apk`.

## Remote Control Testing

- On startup, focus should be on the "Play" button.
- Left: Opens the menu and focuses the selected section. Right: Returns to the content area.
- Back: Content > Menu > Home > Exit.
- Menu button: Switches between the menu and content area.
- When navigating between rows, each row should remember its last selected card.

## Player Remote Controls

- In Live TV, when controls are hidden, Up/Down switches to the next/previous channel.
- Menu: Opens the playback controls. Subtitle and audio track selection are available in the control bar.
- Long-pressing OK on a channel in the channel list adds or removes it from Favorites.

## Version 0.4.0: Player

- Content information appears in the top-left corner (Movies: title, year, category; TV Series: title, season/episode, episode name). It remains visible when controls are open, during playback pauses, and while seeking.
- **Seeking:** Repeated forward/backward button presses within a short interval (0.7 seconds) are grouped into a single `seekTo` operation:
  - 1 press: 30 seconds
  - 2 presses: 45 seconds
  - 3 presses: 1 minute
  - 4 presses: 80 seconds
  - 5 presses: 100 seconds
  - 6 or more presses: 2 minutes
  - Pressing the opposite direction cancels the pending seek.
  - On-screen feedback displays messages such as "+1 min â†’ 12:34".
- When controls are hidden: Left/Right seeks, OK opens the controls, and Up/Down changes channels during Live TV. The Menu button toggles the controls. Dedicated FF/REW remote buttons are also supported.
- **Bottom control panel:** Play/Pause, Rewind, Fast Forward, Audio Language, Subtitle Language, Disable Subtitles, Audio Tracks, Playback Settings (speed), and Next Episode/Channel.
- Only tracks available in the video and supported by the device are listed. Track selection does not reload the video.
- **Phone controls:** Tap the screen to show controls. Double-tap the left or right half of the screen to seek 30 seconds. Tap the progress bar to select a playback position. The player supports both portrait and landscape orientations.
- **Recently Watched:** Only one record is kept per TV series (the most recently watched episode). The database is upgraded to version 2. Existing episode records are converted into series records, while Favorites are preserved.

## Version 0.6.0: LiLiPlayer Cloud (Optional, No Account Required)

- Under Settings > LiLiPlayer Cloud, selecting "Connect to Cloud" registers the TV and displays its **Device ID** (e.g. `A4:3F:91:0C:7E:2B`).
- The user opens the website (`CloudConfig.PANEL_URL`), enters the Device ID and their own Xtream/M3U credentials. The playlist is delivered to the TV within 10 minutes or immediately using "Sync Now", and opens automatically.
- No administrator key is required.
- The Device ID is derived from `ANDROID_ID` and remains unchanged after app updates or reinstallations. It changes after a factory reset or signing key change (once when switching from debug to the production key in Stage 7).
- If `ANDROID_ID` is unavailable, a random ID is generated and a warning is displayed in Settings.
- Cloud functionality is optional. The app continues to work as before without it.
- Database version 3 adds two columns to profiles.
- Only one Cloud profile is allowed. It is marked with `[Cloud]` and cannot be deleted from the app.
- Removing a playlist from the website also deletes the Cloud profile and its library from the device.
- Sending new credentials to the same Device ID updates the existing Cloud profile in place while preserving Favorites.
- **Disconnect:** Deletes the server registration and playlist. The profile remains on the device as a local profile (the password remains stored locally and can be manually deleted if desired).
- If the administrator deletes the registration (401 response), the same disconnection behavior applies.
- If the device reconnects and receives a new playlist later, the old local copy and the new Cloud copy will appear together.
- The Device ID acts as an authorization key. Do not share screenshots containing it.
- The "Regenerate ID" option is intentionally not available.
- **Testing:** `CloudLogicTest.kt` (unit tests) and `tools/cloud-e2e` (end-to-end tests against a local Worker).
- The Android UI and Room database compilation could not be completed in the development environment. Testing on a physical device is required.

## Version 0.7.0: UI Update

- **Category Panel (Movies, TV Series, Live TV):** Selecting a category closes the panel and moves focus to the content area. Pressing Left on the remote (or clicking the thin strip on the left) reopens the panel, with the selected category visible and focused. The panel stays open when a category is empty.
- **Startup Screen:** When no playlist is available, the app automatically displays the Cloud connection screen instead of "Add Profile". A large Device ID and clickable website address are displayed.
- After submitting credentials through the website, the app checks for updates every 8 seconds during the first 15 minutes. Once a playlist arrives, it automatically opens the home screen.
- Manual Xtream/M3U profile creation has been removed from Settings. Existing local profiles continue to work.
- On TVs without a browser, clicking the website address displays a message asking the user to open the address on their phone.
- **Player:** The progress bar is now focusable. Pressing Left/Right while focused seeks through the video. Repeated presses accumulate seeking intervals (30, 45, 60, 80, 100, and 120 seconds).
- Pressing OK on the progress bar pauses playback.
- When controls open, initial focus is placed on the progress bar.
- The bottom panel now uses symbol-based Play/Pause, Rewind, and Fast Forward buttons, followed by Audio Language, Subtitle Language, and Next Episode (Next Channel during Live TV).
- Subtitle disabling is now available inside "Subtitle Language".
- "Audio Tracks" and "Playback Settings" (speed) have been removed.
- **Next Episode Notification:** Appears only during TV series playback, 20 seconds before the episode ends, in the bottom-right corner. Pressing OK or tapping the notification starts the next episode.
- **Favorites:** A Favorites category is available within Movies, TV Series, and Live TV.
- Long category names can now wrap to three lines.
- The homepage section "Popular Movies" has been replaced with "Recently Added Series".
- **Build Status:** The Compose UI could not be compiled in the current environment. The core next-episode timing logic has been unit-tested.

## Version 0.8.0: In-App Updates (Stage 7)

- Added an **App Updates** section under Settings.
- Updates are downloaded from GitHub Releases.
- SHA-256 checksum and signature verification are performed.
- Release instructions: `docs/RELEASING.md`.

## Version 0.8.1

- Next episode notification now appears 45 seconds before the episode ends.
- Added press-and-hold and drag support for seeking on the progress bar.
- Menu and category panels now shrink based on focus.
- Search opens instantly and updates results while typing.
- Settings and player controls are now centered.
- Subtitle background is transparent.

## Version 0.8.2

- Added an "Update" button at the top of the startup screen.
- Search box is displayed directly on the page with instant search results.
- Settings screen is centered.
- The category panel remains open when navigating from the menu.
- Fixed homepage banner alignment.

## Version 0.8.3

- Introduced a redesigned player bottom panel with circular buttons.
- Added a volume bar, playback speed, information, and screen size controls.
- Next episode notification now appears 1.5 minutes before the episode ends.

## Version 0.8.4

- Added a wide TV banner for the homepage.
- Fixed homepage startup layout shifting.
- Removed the volume bar from the bottom panel because it was causing focus navigation issues.

## Version 0.8.5

- Added device-specific launcher entries:
  - `LauncherTv` for TV devices.
  - `LauncherPhone` for mobile devices.
- Implemented using `activity-alias` and `LauncherSwitch`.

## Version 0.8.6

- Enabled the TV launcher entry (`LauncherTv`) by default.
- Removed the dependency on first-launch initialization.

## Version 0.8.7

- Pressing Back twice within 2 seconds on the homepage now exits the app directly.
- No confirmation dialog is displayed.

## Version 0.8.8

- Changed the download page URL to `/yukle`.
- The main website is now used as the product landing page.

## Version 0.8.9

- Updated the official download page URL to:

  **https://liliplayer.com/yukle**
## 0.8.9
Site adresi `https://liliplayer.com/yukle` oldu.

## 0.9.0
- Ana sayfada "Son Eklenen Filmler/Diziler" ve "PopÃ¼ler Diziler" raflarÄ±nda yetiÅŸkin kategorileri (XXX, Adult, YetiÅŸkin, +18 vb.) gÃ¶sterilmez. Kategoriler listede durur.
- Ayarlar ekranÄ±nÄ±n en Ã¼stÃ¼nde dil seÃ§imi: TÃ¼rkÃ§e / English. SeÃ§im hemen uygulanÄ±r ve hatÄ±rlanÄ±r.
- Site adresi artÄ±k `https://liliplayer.com/upload` (eski `/yukle` yÃ¶nlendirilir).
