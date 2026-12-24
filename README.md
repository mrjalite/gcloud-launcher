# Jalite Launcher — Logitech G Cloud

A simple Xbox-themed game launcher for the Logitech G Cloud (works on any
Android device). Black dashboard, Xbox green (#107C10) accent, big tiles,
full D-pad / controller navigation.

## v1.8 — Achievements tab + Recently Played toggle
- **New Achievements tab** (Home | Games | Apps | System | Achievements,
  LB/RB to switch): achievement cards with the same D-pad selection.
- **RetroAchievements (official API)**: Settings → Achievements →
  connect with your RA username + web API key (from
  retroachievements.org → Settings → Keys). Shows points, true points,
  softcore points, rank, rich presence/motto, recent RA games with
  progress %, and recent unlocks. Cached for instant/offline display,
  auto-refreshes when stale; Y on a card refreshes. The key is stored
  only in the app's private prefs, masked in UI, disconnect anytime.
- **TrueAchievements (Xbox)**: TA offers no public API for apps (their
  data export is Pro-only), so this is an honest profile link plus
  optional manual TA Score / Ratio / Gamerscore entry, clearly labeled
  "manual entry" — never scraped, no credentials.
- **Show Recently Played toggle** (Settings → Home, default on): off
  hides the Recently Played row; history keeps recording and Jump
  back in still works, like the Show Favorites toggle.
- Settings preserved across updates; manifest keeps
  minSdk 26 / targetSdk 34.

## v1.7.1 — install fix
- Fixed "built for an older version of Android" install block: the
  manifest now declares `minSdkVersion 26` / `targetSdkVersion 34`
  explicitly (the manual build wasn't picking targetSdk up from
  Gradle, so Android treated the APK as a legacy app). No feature
  changes; installs as an update and keeps your settings.

## v1.7 — trailer-style home + cleaner Settings
- **Home screen redesigned to match the Jalite Launcher trailer**:
  dark cinematic scrim over the wallpaper, clean modern typography,
  larger "Jump back in" hero tile with accent bar, glassy solid cover
  tiles with 16dp rounded corners and subtle borders, selected tile
  gets a green glow ring + elevation lift (no scale/zoom), tab bar is
  now pills with the selected tab filled accent-green (white ring when
  D-pad focus is on the tab bar), refined header (bigger avatar,
  medium-weight gamertag, pill Settings button), clean caps section
  labels, pill badges, footer vignette + button hints kept.
- **Settings redesigned as clean cards**: each section is a rounded
  card with a caps accent header, rounded rows with a clear accent
  focus ring for D-pad navigation, accent-tinted sliders/checkboxes,
  "Settings" title hierarchy. Compact mode and collapsible sections
  still work; no overlapping/duplicated rows.
- No features removed: tabs/move apps, solid + online cover art with
  editable search title, dynamic wallpapers / Dynamic image keeping
  your wallpaper, profile avatars/upload/gamertag, horizontal battery,
  favorites toggle, Check for updates, and settings preserved across
  updates all carry over.

## v1.6 — profile pictures + avatar library
- **Uploadable profile picture**: tap your picture/gamertag in the home
  header, or Settings → Profile → Change profile picture. Upload any
  photo (center-cropped to a circle, saved in the app, persists across
  updates/reboots), pick a built-in avatar, or reset to the J monogram.
- **Built-in avatar library (22)**: original creatures drawn in code —
  Fantasy (dragon, wizard, elf, knight, phoenix, unicorn, goblin,
  fairy), Sci-Fi (robot, alien, astronaut, cyborg, star pilot, android
  cat), Action/Adventure (ninja, pirate, superhero, explorer, viking,
  cowboy), Gaming (controller ghost, pixel hero). Category sections,
  D-pad navigable picker, A/tap selects.
- **Editable gamertag** in Settings → Profile (default Jalite), shown
  next to your picture; the J monogram uses its first letter.

- **Header status higher**: battery/Wi-Fi/clock/date moved up to the
  top of the header, above the avatar/gamertag baseline.

- **Horizontal battery icon**: landscape outline with cap on the
  right, fill proportional to charge (fills charging, depletes
  draining), green >50% / yellow 20–50% / red <20%, bolt + pulsing
  fill while charging, % text beside it. Status cluster shrunk
  slightly (clock/date/Wi-Fi/battery) and moved higher.

- **Cover search title editable**: Y → Get cover art online opens a
  dialog with the search title prefilled — edit it and re-search in
  place when a result is wrong (e.g. Microsoft Edge vs Mirror's
  Edge). Exact title matches rank first, App Store artwork ranks
  ahead of Steam for non-game apps, candidates show their source.

- **Fix: Dynamic image keeps your wallpaper** — wallpaper type is now
  an explicit chooser (Static / Dynamic / Dynamic image — animate MY
  wallpaper); switching to Dynamic image preserves your set
  custom/downloaded wallpaper and animates that image, never resets
  to a built-in. Saved custom wallpaper can be restored from
  Settings → Wallpaper after a theme/built-in change.
- **Settings preserved across updates** — all preferences (wallpaper
  type/image, dynamic style/speed/intensity, theme/accent, layout,
  columns/tile size, favorites, recent, custom covers, tab moves,
  hidden apps, compact Settings, Show Favorites, profile
  picture/avatar/gamertag, music, filters, screen size) and
  internal files (covers, wallpaper, profile photo) survive update
  installs. Migrations run once only; defaults apply only when a
  setting was never set.

## v1.5 — solid tiles, Xbox tabs, online cover art
- **Solid filled tiles** in every layout (Normal/Compact/Showcase):
  custom cover > app banner crop-fill > icon artwork filling the tile
  over an opaque gradient, readable title scrim. No transparent tiles.
- **Xbox-style tabs: Home | Games | Apps | System.** LB/RB switch tabs,
  D-pad up from the top row reaches the tab bar (up again = Settings),
  down returns to tiles, tap a tab to jump. Home keeps hero/Favorites/
  Recently Played/Cloud. Games holds games + emulators (EMULATOR badge)
  + cloud gaming. Apps holds regular user apps. System holds system
  apps only, still launchable.
- Classification: known emulator/cloud-gaming names first, then system
  flag, then Android game category, else Apps. **Y on any tile shows its
  current tab and Move to Games / Apps / System / Reset to auto** —
  manual moves persist and override automatic sorting.
- **Get cover art online** (Y menu): searches Steam store art +
  App Store artwork by title (no API key), picker with up to 6 covers,
  tap/A applies and persists; reset option remains. No results offers
  paste-URL / photo picker. Settings → **Fetch missing cover art**
  bulk-fetches Games-tab titles without covers (progress, cancel,
  skips failures, polite rate limit).
- **Footer vignette + Xbox button hints**: dark gradient fade at the
  bottom behind a hint bar with D-pad/LB/RB/A/X/Y/Menu symbols.
- **Branded cloud covers**: Xbox Cloud Gaming, GeForce NOW, and Steam
  Link always have solid built-in branded cover art (drawn, no asset
  files), installed app or web shortcut.
- **Show Favorites toggle** in Settings (default on): off hides the
  Favorites row on Home; pins stay saved and X still works.
- **Compact Settings**: Settings size toggle at the top (Comfortable /
  Compact). Compact shrinks rows/text, hidden-apps becomes a two-column
  checklist, and section headers collapse/expand (state remembered).

## v1.4.2 — squeezed-strip fix
- Letterbox column resizing removed entirely: home UI is always full
  window width/height, header horizontal on top, hero + tiles below.
  Screen size setting (16:9 default) is saved but no longer resizes,
  centers, or squeezes the layout. Settings rows no longer overlap
  (wrap-height buttons, guarded rebuild).

## v1.4.1 — blank-home fix
- Fixes home showing only wallpaper + centered avatar/battery/Wi-Fi with
  no tiles: header is pinned to the top with explicit sizing, screen-size
  letterboxing uses the measured window (16:9 = full screen on G Cloud),
  and home can never render blank — cloud tiles are the fallback.

## Features (v1.2)
- **Favorites + Recently Played** — sections at the top of home. **X** on a
  tile pins/unpins it (★ badge); **Y** (or long-press) opens tile options.
  Recently Played remembers your last 10 launches, most recent first.
- **Custom cover art** — Y on a tile → "Set custom cover art" picks any
  image to fill that game's cover card (copied into the app, persists);
  "Reset cover to icon" undoes it.
- **Battery + Wi-Fi in the header** next to the clock (battery % with ⚡
  when charging; Wi-Fi name/signal, no location permission needed).
- **D-pad fix** — v1.1's GridView trapped focus among a few visible tiles
  and never scrolled to follow it. Home is now explicit rows in a
  ScrollView with activity-owned focus: D-pad/stick moves tile-by-tile
  through every section, the view scrolls to keep the focused cover on
  screen, focus starts on the first tile and is restored to the same tile
  after returning from a game or Settings. Up from the top row reaches
  the Settings button; Down returns to the grid.
- Controls: D-pad/stick move, **A** launch, **X** pin favorite,
  **Y** tile options, **Menu/Start** Settings, **B/Back** does nothing
  on home. Touch tap/long-press still work.

## Features (v1.1 — mini game covers)
- **Game-cover tiles**: portrait ~2:3 cards like Xbox/Steam cover art —
  each app's icon fills the card over a per-app color-gradient backdrop
  with a watermark initial, rounded corners, shadow, and the title on a
  black gradient scrim at the bottom. Cloud shortcuts get branded cover
  cards (Xbox green / GeForce green / Steam blue, big monogram, CLOUD badge).
  Focused cover scales up with the accent ring. Tile size (S/M/L) scales
  the cover ratio; grid columns still apply.
- Grid of all launchable installed apps/games
- Cloud shortcuts first: Xbox Cloud Gaming, GeForce NOW, Steam Link
  (launches the app if installed, otherwise opens the web version)
- D-pad / left stick navigation with a clear accent focus ring + scale pop
- A button / Enter / tap launches; Menu or Y opens Settings; Back is swallowed
  on the home screen like a real launcher
- Can be set as the default HOME launcher
- Landscape, dark Xbox dashboard look, "JALITE" branding + clock

## Customization (Settings — Menu/Y button or ⚙ on home)
Everything persists (SharedPreferences) and applies immediately:
- **Accent color** — Xbox Green, Xbox Bright, Blue, Purple, Red, Orange, Gold, White
- **Grid columns** — 3 to 10
- **Tile size** — Small / Medium / Large (scales the game-cover cards)
- **Sort order** — A–Z, Z–A, or recently installed
- **Cloud shortcuts** — show/hide
- **Wallpaper** — 8 built-in Xbox-themed gradients (Xbox Black/Green,
  Midnight Green, Pure Black, Charcoal, Deep Blue, Purple Haze, Crimson,
  Sunset), or **pick your own photo** from device storage (copied into the
  app so it survives reboots), plus a **dim slider** (0–90% black overlay)
  so tiles stay readable over busy photos
- **Hidden apps** — checkbox list to hide any app from the home grid

## Install on the G Cloud (sideload)
1. Copy `gcloud-launcher.apk` to the G Cloud (USB cable, Google Drive, or
   send it to yourself and download it on the device).
2. Open the APK with the Files app. If Android blocks it, allow
   "Install unknown apps" for Files when prompted, then install.
3. Press the Home button — Android asks which launcher to use.
   Pick **Jalite Launcher** and tap **Always**.
   (To undo later: Settings → Apps → Default apps → Home app.)
4. Navigate with the D-pad, launch with A, pin with X, tile options with Y, Settings with Menu.

Note: it's a debug-signed APK, which is fine for personal sideloading.

## Build from source
Requirements: JDK 17 + Android SDK (platform 34, build-tools 34).

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
# local.properties must contain: sdk.dir=/path/to/android-sdk
python3 tools/generate_music.py   # built-in music WAVs aren't in git
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

The built-in music loops (`app/src/main/res/raw/*.wav`) are generated, not
committed — `tools/generate_music.py` synthesizes them. Skip that step and
the app still builds and runs; only the built-in tracks are silent.

If `gradle/wrapper/gradle-wrapper.jar` is missing from your clone, either
open the project in Android Studio (it supplies Gradle) or run
`gradle wrapper` once with a local Gradle install, then use `./gradlew`.

No external dependencies — plain Android Views, single-module
Kotlin project, minSdk 26, targetSdk 34.

## Project layout
- `app/src/main/java/com/jalite/gcloudlauncher/MainActivity.kt` — home grid
- `app/src/main/java/com/jalite/gcloudlauncher/SettingsActivity.kt` — settings UI
- `app/src/main/java/com/jalite/gcloudlauncher/Prefs.kt` — persisted settings,
  accent colors, built-in wallpapers

## Theme presets & background music
- **Theme presets** (Settings): Xbox Green, Midnight, Neon, Crimson,
  Gold Rush, Mono — each sets accent + wallpaper together. Individual
  accent/wallpaper choices still work after applying a preset.
- **Background music**: 3 built-in original ambient loops generated for this
  launcher (Xbox Ambience, Midnight Drive, Neon Pulse — synthesized WAVs in
  `res/raw/`, no copyrighted audio). Loops on the home screen, pauses when
  you launch an app or leave the launcher, resumes when you return.
  Settings: music on/off, track choice, volume slider, or pick your own
  music file from storage (copied into the app).

## Screen filters & FSR — honest limits
Settings → "Screen filter & FSR-style sharpening (launcher only)":
- Filters: None, Vivid, Warm, Cool, Grayscale, CRT/Scanlines,
  Sharpen (FSR-style) — applied to this launcher's wallpaper and tiles via
  RenderEffect/ColorMatrix (Android 12+; wallpaper color-filter fallback on
  older versions), plus a sharpening-strength slider. (The old launcher
  render-scale slider was removed in v1.2.1 — it made the UI look zoomed.)
- **This is not system-wide AMD FSR upscaling.** A normal Android launcher
  cannot upscale or filter inside other apps/games without root/privileged
  access, and this app does not claim to. For actual FSR in games, enable it
  in the game's own graphics settings or in your streaming app
  (Xbox Cloud Gaming / GeForce NOW / Steam Link) — Settings includes
  shortcut buttons to open those apps (or their web versions) to do so.

## v1.2.1 fix
- Removed whole-UI render scale and tile focus zoom; D-pad uses a simple
  manual selection ring that scrolls into view. One-time pref reset:
  render scale 100%, columns at least 5, tile size capped at Medium.

- **Screen size** (Settings → Layout): 16:9 (default), 16:10, 4:3, or
  Fill screen (Auto). Non-fill sizes are letterboxed/centered, never zoomed.
- **Check for updates** (Settings → Updates): checks GitHub releases and
  offers the APK download when a newer version exists.

## v1.3
- Xbox Series X style home: profile/gamertag header, large hero tile
  ("Jump back in"), cover-tile rows, green selection ring.

## v1.4 — dynamic wallpapers, Xbox downloads, layout modes
- **Dynamic wallpapers** (Settings → Wallpaper → Wallpaper type):
  - *Static* — built-in gradient or custom/downloaded photo (as before).
  - *Dynamic* — animated background behind the home UI, ~30fps cap,
    pauses when you leave the launcher. Styles: Xbox Particle Flow,
    Gradient Waves, Glowing Rings, Starfield, Neon Grid. Colors follow
    your accent color. Speed + intensity/density sliders; dim still applies.
  - *Dynamic image* — animates your custom/downloaded wallpaper (or the
    built-in gradient): Ken Burns slow pan/zoom, Particle overlay, or
    Glow pulse overlay, with speed + intensity sliders.
- **Get wallpapers from Xbox.com** (Settings → Wallpaper): opens the
  official https://www.xbox.com/wallpapers page in your browser (no
  scraping/fake catalog). Long-press an image there to copy its link, then
  **Download wallpaper from URL** pastes it in — the image downloads in the
  background (25 MB cap, validated as a real image), saves inside the app,
  and becomes your wallpaper. Or save the file and use the photo picker.
- **Home layout** (Settings → Layout): *Normal* (Series X home),
  *Compact* (smaller tiles, extra column), *Showcase* (smaller translucent
  tiles, hidden section labels, big hero spacing — maximum wallpaper
  visible). D-pad navigation is identical in all three; all apps remain
  reachable by scrolling.
