# Jalite Launcher — Logitech G Cloud

A simple Xbox-themed game launcher for the Logitech G Cloud (works on any
Android device). Black dashboard, Xbox green (#107C10) accent, big tiles,
full D-pad / controller navigation.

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
4. Navigate with the D-pad, launch with A, open Settings with Menu/Y.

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

No external dependencies — plain Android Views (GridView), single-module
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
  older versions), plus a sharpening-strength slider and a launcher
  render-scale slider (80–120%).
- **This is not system-wide AMD FSR upscaling.** A normal Android launcher
  cannot upscale or filter inside other apps/games without root/privileged
  access, and this app does not claim to. For actual FSR in games, enable it
  in the game's own graphics settings or in your streaming app
  (Xbox Cloud Gaming / GeForce NOW / Steam Link) — Settings includes
  shortcut buttons to open those apps (or their web versions) to do so.
