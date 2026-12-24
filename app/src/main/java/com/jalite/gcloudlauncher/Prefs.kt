package com.jalite.gcloudlauncher

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable

object Prefs {
    private fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)

    val ACCENTS = listOf(
        "Xbox Green" to 0xFF107C10.toInt(),
        "Xbox Bright" to 0xFF52B043.toInt(),
        "Blue" to 0xFF0078D4.toInt(),
        "Purple" to 0xFF7B2CBF.toInt(),
        "Red" to 0xFFE81123.toInt(),
        "Orange" to 0xFFFF8C00.toInt(),
        "Gold" to 0xFFFFB900.toInt(),
        "White" to 0xFFFFFFFF.toInt()
    )

    // Built-in wallpapers: name -> gradient colors (top, bottom)
    val WALLPAPERS = listOf(
        "Xbox Black/Green" to intArrayOf(0xFF000000.toInt(), 0xFF0B3D0B.toInt()),
        "Midnight Green" to intArrayOf(0xFF021207.toInt(), 0xFF107C10.toInt()),
        "Pure Black" to intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt()),
        "Charcoal" to intArrayOf(0xFF1A1A1A.toInt(), 0xFF000000.toInt()),
        "Deep Blue" to intArrayOf(0xFF000B1E.toInt(), 0xFF003A6B.toInt()),
        "Purple Haze" to intArrayOf(0xFF12001F.toInt(), 0xFF3D0A5E.toInt()),
        "Crimson" to intArrayOf(0xFF1A0003.toInt(), 0xFF5E0A12.toInt()),
        "Sunset" to intArrayOf(0xFF1A0B00.toInt(), 0xFF7A2E00.toInt())
    )

    var accentIndex: Int
        get() = 0
        set(_) {}
    fun accent(c: Context): Int =
        ACCENTS[sp(c).getInt("accent", 0).coerceIn(0, ACCENTS.lastIndex)].second
    fun setAccent(c: Context, i: Int) = sp(c).edit().putInt("accent", i).apply()
    fun accentIdx(c: Context) = sp(c).getInt("accent", 0)

    fun columns(c: Context) = sp(c).getInt("columns", 6).coerceIn(5, 10)
    fun setColumns(c: Context, v: Int) = sp(c).edit().putInt("columns", v).apply()

    fun tileSize(c: Context) = sp(c).getInt("tile", 1).coerceIn(0, 2) // 0 small 1 med 2 large
    fun setTileSize(c: Context, v: Int) = sp(c).edit().putInt("tile", v).apply()

    fun showCloud(c: Context) = sp(c).getBoolean("cloud", true)
    fun setShowCloud(c: Context, v: Boolean) = sp(c).edit().putBoolean("cloud", v).apply()

    fun sort(c: Context) = sp(c).getInt("sort", 0).coerceIn(0, 2) // 0 A-Z, 1 Z-A, 2 recent install
    fun setSort(c: Context, v: Int) = sp(c).edit().putInt("sort", v.coerceIn(0, 2)).apply()

    fun wallpaperIdx(c: Context) = sp(c).getInt("wallpaper", 0)
    // NOTE: choosing a built-in index must NOT clear the custom-wallpaper
    // flag by itself — that silently dropped the user's set wallpaper
    // (v1.6 bug). Callers that explicitly pick a built-in wallpaper clear
    // the flag themselves; the custom image file is always kept.
    fun setWallpaperIdx(c: Context, v: Int) =
        sp(c).edit().putInt("wallpaper", v).apply()
    fun hasCustomWallpaperFile(c: Context): Boolean =
        java.io.File(c.filesDir, "wallpaper.img").exists()

    fun useCustomWallpaper(c: Context) = sp(c).getBoolean("custom_wall", false)
    fun setUseCustomWallpaper(c: Context, v: Boolean) =
        sp(c).edit().putBoolean("custom_wall", v).apply()

    // Screen size / aspect: 0=16:9 (default), 1=16:10, 2=4:3, 3=Fill/Auto
    val SCREEN_SIZES = listOf("16:9", "16:10", "4:3", "Fill screen (Auto)")
    fun screenSize(c: Context) = sp(c).getInt("screen_size", 0).coerceIn(0, 3)
    fun setScreenSize(c: Context, v: Int) = sp(c).edit().putInt("screen_size", v).apply()

    fun dim(c: Context) = sp(c).getInt("dim", 35).coerceIn(0, 90) // percent black overlay
    fun setDim(c: Context, v: Int) = sp(c).edit().putInt("dim", v).apply()

    // v1.4 dynamic wallpapers.
    // Type: 0=Static, 1=Dynamic (animated), 2=Dynamic image (effect over image)
    val WALLPAPER_TYPES = listOf("Static", "Dynamic", "Dynamic image")
    fun wallpaperType(c: Context) = sp(c).getInt("wall_type", 0).coerceIn(0, 2)
    fun setWallpaperType(c: Context, v: Int) =
        sp(c).edit().putInt("wall_type", v.coerceIn(0, 2)).apply()

    val DYNAMIC_STYLES = listOf(
        "Xbox Particle Flow", "Gradient Waves", "Glowing Rings",
        "Starfield", "Neon Grid")
    fun dynamicStyle(c: Context) =
        sp(c).getInt("dyn_style", 0).coerceIn(0, DYNAMIC_STYLES.lastIndex)
    fun setDynamicStyle(c: Context, v: Int) =
        sp(c).edit().putInt("dyn_style", v.coerceIn(0, DYNAMIC_STYLES.lastIndex)).apply()

    // Effect over a static/downloaded image: 0=Ken Burns, 1=Particles, 2=Glow pulse
    val IMAGE_EFFECTS = listOf("Ken Burns pan/zoom", "Particle overlay", "Glow pulse overlay")
    fun imageEffect(c: Context) =
        sp(c).getInt("dyn_effect", 0).coerceIn(0, IMAGE_EFFECTS.lastIndex)
    fun setImageEffect(c: Context, v: Int) =
        sp(c).edit().putInt("dyn_effect", v.coerceIn(0, IMAGE_EFFECTS.lastIndex)).apply()

    fun dynamicSpeed(c: Context) = sp(c).getInt("dyn_speed", 40).coerceIn(0, 100)
    fun setDynamicSpeed(c: Context, v: Int) =
        sp(c).edit().putInt("dyn_speed", v.coerceIn(0, 100)).apply()
    fun dynamicIntensity(c: Context) = sp(c).getInt("dyn_intensity", 50).coerceIn(0, 100)
    fun setDynamicIntensity(c: Context, v: Int) =
        sp(c).edit().putInt("dyn_intensity", v.coerceIn(0, 100)).apply()

    // v1.4 home layout: 0=Normal, 1=Compact, 2=Showcase (more wallpaper visible)
    val HOME_LAYOUTS = listOf("Normal", "Compact", "Showcase")
    fun homeLayout(c: Context) = sp(c).getInt("home_layout", 0).coerceIn(0, 2)
    fun setHomeLayout(c: Context, v: Int) =
        sp(c).edit().putInt("home_layout", v.coerceIn(0, 2)).apply()

    fun hidden(c: Context): MutableSet<String> =
        HashSet(sp(c).getStringSet("hidden", emptySet()) ?: emptySet())
    fun setHidden(c: Context, s: Set<String>) =
        sp(c).edit().putStringSet("hidden", s).apply()

    fun wallpaperDrawable(c: Context): Drawable {
        val colors = WALLPAPERS[wallpaperIdx(c).coerceIn(0, WALLPAPERS.lastIndex)].second
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
    }

    fun dimColor(c: Context): Int =
        Color.argb((dim(c) * 255 / 100), 0, 0, 0)
}

// --- Music & theme presets (appended) ---
object MusicPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
    fun enabled(c: Context) = sp(c).getBoolean("music_on", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("music_on", v).apply()
    fun volume(c: Context) = sp(c).getInt("music_vol", 50).coerceIn(0, 100)
    fun setVolume(c: Context, v: Int) = sp(c).edit().putInt("music_vol", v).apply()
    fun track(c: Context) = sp(c).getInt("music_track", 0).coerceIn(0, 2)
    fun setTrack(c: Context, v: Int) =
        sp(c).edit().putInt("music_track", v).putBoolean("music_custom", false).apply()
    fun useCustom(c: Context) = sp(c).getBoolean("music_custom", false)
    fun setUseCustom(c: Context, v: Boolean) = sp(c).edit().putBoolean("music_custom", v).apply()
    val TRACK_NAMES = listOf("Xbox Ambience", "Midnight Drive", "Neon Pulse")
    val TRACK_RES = listOf("track_xbox", "track_midnight", "track_neon")
}

data class ThemePreset(val name: String, val accentIdx: Int, val wallpaperIdx: Int)

object Themes {
    // accentIdx into Prefs.ACCENTS, wallpaperIdx into Prefs.WALLPAPERS
    val PRESETS = listOf(
        ThemePreset("Xbox Green", 0, 0),
        ThemePreset("Midnight", 2, 4),
        ThemePreset("Neon", 3, 5),
        ThemePreset("Crimson", 4, 6),
        ThemePreset("Gold Rush", 6, 7),
        ThemePreset("Mono", 7, 2)
    )
    fun apply(c: Context, i: Int) {
        val p = PRESETS[i.coerceIn(0, PRESETS.lastIndex)]
        Prefs.setAccent(c, p.accentIdx)
        Prefs.setWallpaperIdx(c, p.wallpaperIdx)
        // Explicit preset choice: built-in wallpaper becomes active, but
        // the user's custom/downloaded image file + wallpaper TYPE are
        // preserved (Dynamic image animates the preset gradient; the
        // custom image can be restored from Settings → Wallpaper).
        Prefs.setUseCustomWallpaper(c, false)
    }
}

// --- Screen filters / FSR-style sharpening (launcher visuals only) ---
object FilterPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
    val NAMES = listOf("None", "Vivid", "Warm", "Cool", "Grayscale", "CRT / Scanlines", "Sharpen (FSR-style)")
    fun filter(c: Context) = sp(c).getInt("filter", 0).coerceIn(0, NAMES.lastIndex)
    fun setFilter(c: Context, v: Int) = sp(c).edit().putInt("filter", v).apply()
    fun sharpen(c: Context) = sp(c).getInt("sharpen", 40).coerceIn(0, 100)
    fun setSharpen(c: Context, v: Int) = sp(c).edit().putInt("sharpen", v).apply()
    fun renderScale(c: Context) = 100 // removed in v1.2.1 (caused zoomed UI)
    fun setRenderScale(c: Context, v: Int) = sp(c).edit().putInt("render_scale", v).apply()
}

// --- v1.2: favorites, recently played, custom cover art ---
object LibraryPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
    private fun list(c: Context, key: String): MutableList<String> =
        (sp(c).getString(key, "") ?: "").split("\n").filter { it.isNotEmpty() }.toMutableList()
    private fun save(c: Context, key: String, v: List<String>) =
        sp(c).edit().putString(key, v.joinToString("\n")).apply()

    fun favorites(c: Context): MutableList<String> = list(c, "favorites")
    fun isFavorite(c: Context, key: String) = key in favorites(c)
    fun toggleFavorite(c: Context, key: String): Boolean {
        val f = favorites(c)
        val now = if (key in f) { f.remove(key); false } else { f.add(key); true }
        save(c, "favorites", f); return now
    }
    fun recent(c: Context): MutableList<String> = list(c, "recent")
    fun recordLaunch(c: Context, key: String) {
        val r = recent(c); r.remove(key); r.add(0, key)
        save(c, "recent", r.take(10))
    }
    fun coverKeys(c: Context): MutableSet<String> =
        HashSet(sp(c).getStringSet("cover_keys", emptySet()) ?: emptySet())
    fun setCover(c: Context, key: String, on: Boolean) {
        val s = coverKeys(c); if (on) s.add(key) else s.remove(key)
        sp(c).edit().putStringSet("cover_keys", s).apply()
    }
    fun hasCover(c: Context, key: String) = key in coverKeys(c)
}

// --- v1.5: manual tab overrides (Y menu "Move to ...") ---
// Stored as lines "entryKey=tab" where tab 0=Games 1=Apps 2=System.
object TabPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
    fun overrides(c: Context): MutableMap<String, Int> {
        val m = mutableMapOf<String, Int>()
        (sp(c).getString("tab_overrides", "") ?: "").split("\n")
            .filter { it.contains("=") }
            .forEach { line ->
                val k = line.substringBeforeLast("=")
                val v = line.substringAfterLast("=").toIntOrNull()
                if (v != null && v in 0..2) m[k] = v
            }
        return m
    }
    fun overrideFor(c: Context, key: String): Int? = overrides(c)[key]
    fun setOverride(c: Context, key: String, tab: Int?) {
        val m = overrides(c)
        if (tab == null) m.remove(key) else m[key] = tab.coerceIn(0, 2)
        sp(c).edit().putString("tab_overrides",
            m.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply()
    }
}

// --- v1.5 shared app classification (Main tabs + Settings bulk covers) ---
object AppClassifier {
    val EMULATOR_TOKENS = listOf(
        "retroarch", "dolphin", "ppsspp", "duckstation", "pcsx2", "aethersx2",
        "nethersx2", "yuzu", "ryujinx", "sudachi", "citra", "lime3ds",
        "mupen64", "drastic", "melonds", "melon ds", "flycast", "redream",
        "rpcs3", "vita3k", "winlator", "gamehub", "game hub", "exagear",
        "mobox", "suyu", "torzu", "azahar", "mandarine", "cemu", "xenia",
        "shadps4", "emulator", "fpse", "epsxe", "my boy", "pizza boy",
        "john gba", "john gbc", "snes9x", "bsnes", "mesen", "fceux",
        "nestopia", "genesis plus", "picodrive", "mame", "finalburn",
        "desmume", "visualboy", "mgba", "skyline", "egg ns", "damonps2",
        "bannerlator", "eden emulator"
    )
    val CLOUD_GAME_TOKENS = listOf(
        "xbox", "geforce now", "geforcenow", "steam link", "steamlink",
        "moonlight", "parsec", "shadow pc", "boosteroid", "amazon luna",
        "blacknut", "airgpu", "playkey", "remote play", "ps remote", "chiaki"
    )
    fun isEmulator(pkg: String, label: String): Boolean {
        val hay = (pkg + " " + label).lowercase()
        return EMULATOR_TOKENS.any { it in hay }
    }
    fun isCloudGame(pkg: String, label: String): Boolean {
        val hay = (pkg + " " + label).lowercase()
        return CLOUD_GAME_TOKENS.any { it in hay }
    }
    // tab: 0=Games 1=Apps 2=System. Emulators/cloud always Games;
    // system flag beats game category so bloat stays separated.
    fun autoTab(pkg: String, label: String, isSystem: Boolean, isGame: Boolean): Int =
        when {
            isEmulator(pkg, label) || isCloudGame(pkg, label) -> 0
            isSystem -> 2
            isGame -> 0
            else -> 1
        }
}

// --- v1.5 Settings density + collapsed sections ---
object SettingsPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
    // 0=Comfortable (default), 1=Compact (shrink everything, less scrolling)
    fun density(c: Context) = sp(c).getInt("settings_density", 0).coerceIn(0, 1)
    fun setDensity(c: Context, v: Int) =
        sp(c).edit().putInt("settings_density", v.coerceIn(0, 1)).apply()
    fun collapsed(c: Context): MutableSet<String> =
        HashSet(sp(c).getStringSet("settings_collapsed", emptySet()) ?: emptySet())
    fun toggleCollapsed(c: Context, section: String) {
        val s = collapsed(c)
        if (section in s) s.remove(section) else s.add(section)
        sp(c).edit().putStringSet("settings_collapsed", s).apply()
    }
}

// --- v1.5 Show Favorites toggle (default ON; pins always saved) ---
object FavoritesPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
    fun show(c: Context) = sp(c).getBoolean("show_favorites", true)
    fun setShow(c: Context, v: Boolean) =
        sp(c).edit().putBoolean("show_favorites", v).apply()
}

// --- v1.8 Show Recently Played toggle (default ON; history always recorded) ---
object RecentPrefs {
    private fun sp(c: Context) = c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
    fun show(c: Context) = sp(c).getBoolean("show_recent", true)
    fun setShow(c: Context, v: Boolean) =
        sp(c).edit().putBoolean("show_recent", v).apply()
}
