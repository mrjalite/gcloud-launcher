package com.jalite.gcloudlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : Activity() {

    private lateinit var container: LinearLayout
    private var currentCard: LinearLayout? = null

    // v1.7: settings content lives in clean rounded cards per section.
    private fun addContent(v: View) { (currentCard ?: container).addView(v) }

    private fun cardBackground(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(18).toFloat()
        setColor(0xFF141414.toInt())
        setStroke(dp(1), 0x24FFFFFF)
    }

    private fun rowBackground(): StateListDrawable {
        val accent = Prefs.accent(this)
        fun shape(fill: Int, stroke: Int, strokeDp: Int) = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(fill); setStroke(dp(strokeDp), stroke)
        }
        return StateListDrawable().apply {
            // D-pad focus: accent ring + tinted fill, clearly visible.
            addState(intArrayOf(android.R.attr.state_focused),
                shape(0xFF1D2B1D.toInt(), accent, 3))
            addState(intArrayOf(android.R.attr.state_pressed),
                shape(accent, accent, 2))
            addState(intArrayOf(), shape(0xFF1C1C1C.toInt(), 0x22FFFFFF, 1))
        }
    }
    private var rebuilding = false
    private val pickCode = 42
    private val pickMusicCode = 43
    private val pickProfileCode = 44

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val compact get() = SettingsPrefs.density(this) == 1

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(0xFF050505.toInt())
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            isFillViewport = true
        }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(-1, -2)
            setPadding(dp(40), dp(24), dp(40), dp(40))
        }
        scroll.addView(container)
        setContentView(scroll)
        rebuild()
    }

    private fun header(text: String) {
        val collapsed = text in SettingsPrefs.collapsed(this)
        container.addView(TextView(this).apply {
            this.text = (if (collapsed) "▸  " else "▾  ") + text.uppercase()
            tag = "section:$text"
            textSize = if (compact) 13f else 15f
            letterSpacing = 0.16f
            setTextColor(Prefs.accent(this@SettingsActivity))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            isFocusable = true; isClickable = true
            background = rowBackground()
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            setPadding(dp(18), if (compact) dp(10) else dp(14),
                dp(18), if (compact) dp(10) else dp(14))
            setOnClickListener {
                SettingsPrefs.toggleCollapsed(this@SettingsActivity, text)
                rebuild()
            }
        })
        // Section card: everything until the next header goes inside.
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tag = "card:$text"
            background = cardBackground()
            elevation = dp(4).toFloat()
            setPadding(if (compact) dp(12) else dp(18),
                if (compact) dp(12) else dp(18),
                if (compact) dp(12) else dp(18),
                if (compact) dp(6) else dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(8)
                bottomMargin = if (compact) dp(12) else dp(20)
            }
        }
        container.addView(card)
        currentCard = card
    }

    private fun rowButton(label: String, onClick: () -> Unit) {
        addContent(Button(this).apply {
            text = label
            textSize = if (compact) 14f else 16f
            isFocusable = true
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE)
            isAllCaps = false
            background = rowBackground()
            minHeight = if (compact) dp(40) else dp(56)
            setPadding(dp(18), if (compact) dp(6) else dp(12),
                dp(18), if (compact) dp(6) else dp(12))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = if (compact) dp(6) else dp(10)
            }
            setOnClickListener { onClick() }
        })
    }

    private fun slider(label: String, value: Int, max: Int, onChange: (Int) -> Unit) {
        addContent(TextView(this).apply {
            text = "$label: $value%"
            textSize = if (compact) 13f else 16f; setTextColor(Color.WHITE)
            setPadding(0, if (compact) dp(4) else dp(8), 0, 0)
        })
        addContent(SeekBar(this).apply {
            progressTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            thumbTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            this.max = max
            progress = value
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, if (compact) dp(32) else dp(48))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) onChange(p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { rebuild() }
            })
        })
    }

    private fun rebuild() {
        // Guard against re-entrant rebuilds (SeekBar stop + click in same
        // frame) which could interleave rows and show duplicated text.
        if (rebuilding) { container.post { rebuild() }; return }
        rebuilding = true
        try { rebuildInner() } finally { rebuilding = false }
    }

    private fun rebuildInner() {
        currentCard = null
        container.removeAllViews()
        container.setPadding(
            if (compact) dp(24) else dp(40), if (compact) dp(12) else dp(24),
            if (compact) dp(24) else dp(40), if (compact) dp(20) else dp(40))
        addContent(TextView(this).apply {
            text = "JALITE LAUNCHER"
            textSize = if (compact) 11f else 13f
            letterSpacing = 0.24f
            setTextColor(Prefs.accent(this@SettingsActivity))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        addContent(TextView(this).apply {
            text = "Settings"
            textSize = if (compact) 26f else 36f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(0, dp(2), 0, dp(16))
        })
        rowButton("Settings size: " +
            (if (compact) "Compact (shrink everything)" else "Comfortable") +
            "   (tap to change)") {
            SettingsPrefs.setDensity(this, if (compact) 0 else 1)
            rebuild()
        }
        addContent(TextView(this).apply {
            text = "Compact shrinks rows and puts hidden apps in two columns. " +
                "Tap a section header (▾/▸) to collapse or expand it."
            textSize = if (compact) 12f else 14f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        header("Profile")
        addContent(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = if (compact) dp(4) else dp(8)
            }
            addView(ImageView(this@SettingsActivity).apply {
                setImageBitmap(AvatarLibrary.headerBitmap(
                    this@SettingsActivity, Prefs.accent(this@SettingsActivity), dp(56)))
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
                contentDescription = "Current profile picture"
            })
            addView(TextView(this@SettingsActivity).apply {
                text = "${ProfilePrefs.gamertag(this@SettingsActivity)}\n" +
                    "Picture: ${ProfilePrefs.describe(this@SettingsActivity)}"
                textSize = if (compact) 14f else 16f
                setTextColor(Color.WHITE)
                setPadding(dp(14), 0, 0, 0)
            })
        })
        rowButton("Change profile picture…") {
            ProfileUi.showChangePicture(this,
                onUpload = { pickProfilePhoto() },
                onChanged = { rebuild() })
        }
        rowButton("Upload profile photo…") { pickProfilePhoto() }
        rowButton("Choose avatar from library (${AvatarLibrary.ALL.size} built in)…") {
            ProfileUi.showAvatarPicker(this) { rebuild() }
        }
        rowButton("Gamertag: ${ProfilePrefs.gamertag(this)}   (tap to edit)") {
            ProfileUi.showGamertagEditor(this) { rebuild() }
        }
        rowButton("Reset profile picture to J") {
            ProfilePrefs.resetToJ(this)
            Toast.makeText(this, "Profile picture reset to J", Toast.LENGTH_SHORT).show()
            rebuild()
        }
        addContent(TextView(this).apply {
            text = "Fantasy, sci-fi, action/adventure and gaming avatars are " +
                "built in. Uploaded photos are center-cropped to a circle. " +
                "You can also tap your picture on the home screen to change it."
            textSize = if (compact) 12f else 14f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })


        header("Achievements")
        // RetroAchievements: official API, user's own username + key.
        if (AchievementPrefs.raConnected(this)) {
            rowButton("🏆 RetroAchievements: connected as " +
                "${AchievementPrefs.raUser(this)} (key ••••" +
                "${AchievementPrefs.raKey(this).takeLast(4)})") {
                showRaConnectDialog()
            }
            rowButton("Test RetroAchievements connection / refresh stats") {
                testRaConnection()
            }
            rowButton("Open RetroAchievements profile") {
                AchievementPrefs.raProfileUrl(this)?.let { openUrl(it) }
            }
            rowButton("Disconnect RetroAchievements") {
                AchievementPrefs.disconnectRa(this)
                Toast.makeText(this, "RetroAchievements disconnected",
                    Toast.LENGTH_SHORT).show()
                rebuild()
            }
        } else {
            rowButton("🏆 Connect RetroAchievements…") { showRaConnectDialog() }
        }
        addContent(TextView(this).apply {
            text = "Uses the official RetroAchievements API. Get your web " +
                "API key at retroachievements.org → Settings → Keys. The key " +
                "is stored only in this app, shown masked, and never shared. " +
                "Stats appear in the Achievements tab."
            textSize = if (compact) 12f else 14f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })
        // TrueAchievements: no public API -> profile link + manual score.
        val taGt = AchievementPrefs.taGamertag(this)
        rowButton("🎮 TrueAchievements gamertag: " +
            (if (taGt.isBlank()) "not set" else taGt) + "   (tap to edit)") {
            showTextDialog("TrueAchievements gamertag",
                "Your Xbox gamertag as registered on trueachievements.com.",
                taGt) { v ->
                AchievementPrefs.setTaGamertag(this, v); rebuild()
            }
        }
        if (taGt.isNotBlank()) {
            rowButton("TA Score (manual): " +
                AchievementPrefs.taScore(this).ifBlank { "not set" } +
                "   (tap to edit)") {
                showTextDialog("TA Score (manual entry)",
                    "TrueAchievements has no public API, so this can't " +
                    "auto-sync. Copy your TA Score from your TA profile.",
                    AchievementPrefs.taScore(this)) { v ->
                    AchievementPrefs.setTaManual(this, v,
                        AchievementPrefs.taRatio(this),
                        AchievementPrefs.taGamerscore(this)); rebuild()
                }
            }
            rowButton("TA Ratio (manual): " +
                AchievementPrefs.taRatio(this).ifBlank { "not set" } +
                "   (tap to edit)") {
                showTextDialog("TA Ratio (manual entry)",
                    "Copy your TA Ratio from your TrueAchievements profile.",
                    AchievementPrefs.taRatio(this)) { v ->
                    AchievementPrefs.setTaManual(this,
                        AchievementPrefs.taScore(this), v,
                        AchievementPrefs.taGamerscore(this)); rebuild()
                }
            }
            rowButton("Gamerscore (manual): " +
                AchievementPrefs.taGamerscore(this).ifBlank { "not set" } +
                "   (tap to edit)") {
                showTextDialog("Gamerscore (manual entry)",
                    "Copy your Gamerscore from your TrueAchievements profile.",
                    AchievementPrefs.taGamerscore(this)) { v ->
                    AchievementPrefs.setTaManual(this,
                        AchievementPrefs.taScore(this),
                        AchievementPrefs.taRatio(this), v); rebuild()
                }
            }
            rowButton("Open TrueAchievements profile") {
                AchievementPrefs.taProfileUrl(this)?.let { openUrl(it) }
            }
            rowButton("Disconnect TrueAchievements") {
                AchievementPrefs.disconnectTa(this)
                Toast.makeText(this, "TrueAchievements disconnected",
                    Toast.LENGTH_SHORT).show()
                rebuild()
            }
        }
        addContent(TextView(this).apply {
            text = "TrueAchievements doesn't offer a public API for apps " +
                "(their export is Pro-only), so Jalite Launcher links your " +
                "profile and shows score/ratio you enter manually — clearly " +
                "labeled, never scraped."
            textSize = if (compact) 12f else 14f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        header("Accent color")
        val accentName = Prefs.ACCENTS[Prefs.accentIdx(this).coerceIn(0, Prefs.ACCENTS.lastIndex)].first
        rowButton("Accent: $accentName   (tap to change)") {
            Prefs.setAccent(this, (Prefs.accentIdx(this) + 1) % Prefs.ACCENTS.size)
            rebuild()
        }

        header("Layout")
        rowButton("Home layout: ${Prefs.HOME_LAYOUTS[Prefs.homeLayout(this)]}   (tap to change)") {
            Prefs.setHomeLayout(this, (Prefs.homeLayout(this) + 1) % Prefs.HOME_LAYOUTS.size)
            rebuild()
        }
        addContent(TextView(this).apply {
            text = "Normal = Series X home. Compact = smaller tiles, extra column. " +
                "Showcase = smaller solid tiles, no section labels, big hero " +
                "spacing — maximum wallpaper visible. D-pad works the same in all three."
            textSize = 14f; setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })
        rowButton("Screen size: ${Prefs.SCREEN_SIZES[Prefs.screenSize(this)]} (saved; home always full-screen)") {
            Prefs.setScreenSize(this, (Prefs.screenSize(this) + 1) % Prefs.SCREEN_SIZES.size)
            rebuild()
        }
        rowButton("Grid columns: ${Prefs.columns(this)}   (tap to change)") {
            val next = if (Prefs.columns(this) >= 10) 5 else Prefs.columns(this) + 1
            Prefs.setColumns(this, next); rebuild()
        }
        val tileNames = listOf("Small", "Medium", "Large")
        rowButton("Tile size: ${tileNames[Prefs.tileSize(this)]}   (tap to change)") {
            Prefs.setTileSize(this, (Prefs.tileSize(this) + 1) % 3); rebuild()
        }
        val sortNames = listOf("A to Z", "Z to A", "Recently installed")
        rowButton("Sort order: ${sortNames[Prefs.sort(this)]}   (tap to change)") {
            Prefs.setSort(this, (Prefs.sort(this) + 1) % 3); rebuild()
        }
        rowButton("Cloud shortcuts: ${if (Prefs.showCloud(this)) "Shown" else "Hidden"}   (tap to toggle)") {
            Prefs.setShowCloud(this, !Prefs.showCloud(this)); rebuild()
        }

        header("Wallpaper")
        rowButton("Wallpaper type: ${Prefs.WALLPAPER_TYPES[Prefs.wallpaperType(this)]}   (tap to change)") {
            showWallpaperTypeChooser()
        }
        when (Prefs.wallpaperType(this)) {
            1 -> {
                rowButton("Dynamic style: ${Prefs.DYNAMIC_STYLES[Prefs.dynamicStyle(this)]}   (tap to change)") {
                    Prefs.setDynamicStyle(this,
                        (Prefs.dynamicStyle(this) + 1) % Prefs.DYNAMIC_STYLES.size)
                    rebuild()
                }
                slider("Animation speed", Prefs.dynamicSpeed(this), 100) {
                    Prefs.setDynamicSpeed(this, it)
                }
                slider("Intensity / density", Prefs.dynamicIntensity(this), 100) {
                    Prefs.setDynamicIntensity(this, it)
                }
            }
            2 -> {
                addContent(TextView(this).apply {
                    text = if (Prefs.hasCustomWallpaperFile(this@SettingsActivity))
                        "Animating YOUR custom/downloaded wallpaper image."
                    else "No custom wallpaper set yet — animating the " +
                        "built-in gradient. Download or pick a wallpaper " +
                        "below and it will be animated instead."
                    textSize = 14f; setTextColor(0xFFA3A3A3.toInt())
                    setPadding(0, 0, 0, dp(8))
                })
                rowButton("Image effect: ${Prefs.IMAGE_EFFECTS[Prefs.imageEffect(this)]}   (tap to change)") {
                    Prefs.setImageEffect(this,
                        (Prefs.imageEffect(this) + 1) % Prefs.IMAGE_EFFECTS.size)
                    rebuild()
                }
                slider("Effect speed", Prefs.dynamicSpeed(this), 100) {
                    Prefs.setDynamicSpeed(this, it)
                }
                slider("Effect intensity", Prefs.dynamicIntensity(this), 100) {
                    Prefs.setDynamicIntensity(this, it)
                }
            }
        }
        val wallName = if (Prefs.useCustomWallpaper(this)) "Custom/downloaded photo"
            else Prefs.WALLPAPERS[Prefs.wallpaperIdx(this).coerceIn(0, Prefs.WALLPAPERS.lastIndex)].first
        rowButton("Wallpaper image: $wallName   (tap for next built-in)") {
            val next = (Prefs.wallpaperIdx(this) + 1) % Prefs.WALLPAPERS.size
            Prefs.setWallpaperIdx(this, next)
            // Explicit built-in choice only; custom file stays saved and
            // can be restored below. Wallpaper type is preserved.
            Prefs.setUseCustomWallpaper(this, false)
            if (Prefs.wallpaperType(this) == 1) Prefs.setWallpaperType(this, 0)
            rebuild()
        }
        if (Prefs.hasCustomWallpaperFile(this) && !Prefs.useCustomWallpaper(this)) {
            rowButton("Use my saved custom/downloaded wallpaper") {
                Prefs.setUseCustomWallpaper(this, true)
                if (Prefs.wallpaperType(this) == 1)
                    Prefs.setWallpaperType(this, 2) // animate that image
                Toast.makeText(this, "Your wallpaper is back" +
                    if (Prefs.wallpaperType(this) == 2) " — animated" else "",
                    Toast.LENGTH_SHORT).show()
                rebuild()
            }
        }
        rowButton("Get wallpapers from Xbox.com…") { showXboxWallpapers() }
        rowButton("Download wallpaper from URL…") { showDownloadDialog() }
        rowButton("Pick a custom wallpaper photo…") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, pickCode)
        }
        addContent(TextView(this).apply {
            text = "Wallpaper dim: ${Prefs.dim(this@SettingsActivity)}%"
            textSize = 16f; setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, 0)
        })
        addContent(SeekBar(this).apply {
            progressTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            thumbTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            max = 90
            progress = Prefs.dim(this@SettingsActivity)
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) Prefs.setDim(this@SettingsActivity, p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { rebuild() }
            })
        })


        header("Theme presets")
        for ((i, preset) in Themes.PRESETS.withIndex()) {
            rowButton("Apply theme: ${preset.name}") {
                Themes.apply(this, i)
                Toast.makeText(this, "${preset.name} theme applied" +
                    if (Prefs.hasCustomWallpaperFile(this))
                        " — your custom wallpaper is saved in Wallpaper settings"
                    else "", Toast.LENGTH_LONG).show()
                rebuild()
            }
        }

        header("Background music")
        rowButton("Music: ${if (MusicPrefs.enabled(this)) "On" else "Off"}   (tap to toggle)") {
            MusicPrefs.setEnabled(this, !MusicPrefs.enabled(this)); rebuild()
        }
        val trackLabel = if (MusicPrefs.useCustom(this)) "Custom file"
            else MusicPrefs.TRACK_NAMES[MusicPrefs.track(this)]
        rowButton("Track: $trackLabel   (tap for next built-in)") {
            MusicPrefs.setTrack(this, (MusicPrefs.track(this) + 1) % MusicPrefs.TRACK_NAMES.size)
            rebuild()
        }
        rowButton("Pick custom background music…") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "audio/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, pickMusicCode)
        }
        addContent(TextView(this).apply {
            text = "Music volume: ${MusicPrefs.volume(this@SettingsActivity)}%"
            textSize = 16f; setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, 0)
        })
        addContent(SeekBar(this).apply {
            progressTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            thumbTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            max = 100
            progress = MusicPrefs.volume(this@SettingsActivity)
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) MusicPrefs.setVolume(this@SettingsActivity, p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { rebuild() }
            })
        })


        header("Screen filter & FSR-style sharpening (launcher only)")
        addContent(TextView(this).apply {
            text = "These filters sharpen/color THIS launcher's wallpaper and tiles. " +
                "Android does not let a launcher apply FSR upscaling inside other " +
                "apps or games (that needs root). For games, turn on FSR / " +
                "upscaling inside the game or in Xbox Cloud, GeForce NOW, or " +
                "Steam Link settings."
            textSize = 14f; setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })
        rowButton("Filter: ${FilterPrefs.NAMES[FilterPrefs.filter(this)]}   (tap to change)") {
            FilterPrefs.setFilter(this, (FilterPrefs.filter(this) + 1) % FilterPrefs.NAMES.size)
            rebuild()
        }
        addContent(TextView(this).apply {
            text = "FSR-style sharpening: ${FilterPrefs.sharpen(this@SettingsActivity)}%"
            textSize = 16f; setTextColor(Color.WHITE); setPadding(0, dp(8), 0, 0)
        })
        addContent(SeekBar(this).apply {
            progressTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            thumbTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
            max = 100; progress = FilterPrefs.sharpen(this@SettingsActivity)
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) FilterPrefs.setSharpen(this@SettingsActivity, p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) { rebuild() }
            })
        })
        rowButton("Open Xbox Cloud Gaming settings (app/web)") {
            openAppOrUrl("com.microsoft.xboxone.smartglass", "https://www.xbox.com/play")
        }
        rowButton("Open GeForce NOW settings (app/web)") {
            openAppOrUrl("com.nvidia.geforcenow", "https://play.geforcenow.com")
        }
        rowButton("Open Steam Link settings (app/web)") {
            openAppOrUrl("com.valvesoftware.steamlink", "https://store.steampowered.com/steamlink")
        }

        header("Home")
        rowButton("Show Favorites: " +
            (if (FavoritesPrefs.show(this)) "On" else "Off") +
            "   (tap to change)") {
            FavoritesPrefs.setShow(this, !FavoritesPrefs.show(this))
            rebuild()
        }
        rowButton("Show Recently Played: " +
            (if (RecentPrefs.show(this)) "On" else "Off") +
            "   (tap to change)") {
            RecentPrefs.setShow(this, !RecentPrefs.show(this))
            rebuild()
        }
        addContent(TextView(this).apply {
            text = "Off hides the Recently Played row on Home. History " +
                "keeps recording and Jump back in still works; turn it " +
                "back on to see the row again."
            textSize = if (compact) 12f else 14f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })
        addContent(TextView(this).apply {
            text = "Off hides the Favorites row on Home. Pins stay saved " +
                "and X still pins/unpins; turn it back on to see them again."
            textSize = if (compact) 12f else 14f
            setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        header("Cover art")
        rowButton("Fetch missing cover art (Games tab)") { fetchMissingCovers() }
        addContent(TextView(this).apply {
            text = "Searches Steam + App Store artwork by title for Games-tab " +
                "titles without custom cover art. Skips failures; Y on a tile " +
                "can fetch or reset cover art for one title."
            textSize = 14f; setTextColor(0xFFA3A3A3.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        header("Hidden apps (uncheck to show on home screen)")
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        val hidden = Prefs.hidden(this)
        val hiddenGrid = if (compact) GridLayout(this).apply {
            columnCount = 2
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        } else null
        if (hiddenGrid != null) addContent(hiddenGrid)
        for (app in apps) {
            val pkg = app.activityInfo.packageName
            val cb = CheckBox(this).apply {
                text = "Hide ${app.loadLabel(pm)}"
                textSize = if (compact) 13f else 16f
                setTextColor(Color.WHITE)
                buttonTintList = ColorStateList.valueOf(Prefs.accent(this@SettingsActivity))
                isFocusable = true
                isChecked = pkg in hidden
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = if (compact)
                    GridLayout.LayoutParams(
                        GridLayout.spec(GridLayout.UNDEFINED),
                        GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    ).apply { width = 0; height = dp(34) }
                else LinearLayout.LayoutParams(-1, dp(46))
                setOnCheckedChangeListener { _, checked ->
                    val h = Prefs.hidden(this@SettingsActivity)
                    if (checked) h.add(pkg) else h.remove(pkg)
                    Prefs.setHidden(this@SettingsActivity, h)
                }
            }
            if (hiddenGrid != null) hiddenGrid.addView(cb) else addContent(cb)
        }

        header("Updates")
        rowButton("Check for updates") { checkForUpdates() }

        header("Done")
        rowButton("Back to home screen") { finish() }
        // Collapsed sections: hide that section's card.
        val collapsedSections = SettingsPrefs.collapsed(this)
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            val tag = child.tag as? String
            if (tag != null && tag.startsWith("card:")) {
                child.visibility =
                    if (tag.removePrefix("card:") in collapsedSections)
                        View.GONE else View.VISIBLE
            }
        }
        container.post {
            fun firstFocusable(v: View): View? {
                if (v.visibility != View.VISIBLE) return null
                if (v.isFocusable && v !is LinearLayout) return v
                if (v is android.view.ViewGroup) {
                    for (i in 0 until v.childCount)
                        firstFocusable(v.getChildAt(i))?.let { return it }
                }
                return null
            }
            // Skip the title texts; land on the first real control.
            for (i in 0 until container.childCount) {
                val f = firstFocusable(container.getChildAt(i))
                if (f != null) { f.requestFocus(); break }
            }
        }
    }


    // v1.5 bulk cover fetch for Games-tab titles without custom cover.
    private fun fetchMissingCovers() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hidden = Prefs.hidden(this)
        val overrides = TabPrefs.overrides(this)
        val targets = pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in hidden }
            .mapNotNull { ri ->
                val pkg = ri.activityInfo.packageName
                val label = ri.loadLabel(pm).toString()
                val ai = try { pm.getApplicationInfo(pkg, 0) }
                    catch (e: Exception) { ri.activityInfo.applicationInfo }
                val flags = ai?.flags ?: 0
                val isSystem = flags and ApplicationInfo.FLAG_SYSTEM != 0 ||
                    flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
                @Suppress("DEPRECATION")
                val isGame = ai?.category == ApplicationInfo.CATEGORY_GAME ||
                    flags and ApplicationInfo.FLAG_IS_GAME != 0
                val key = "app:$pkg"
                val tab = overrides[key] ?:
                    AppClassifier.autoTab(pkg, label, isSystem, isGame)
                if (tab != 0) return@mapNotNull null
                if (LibraryPrefs.hasCover(this, key) &&
                    CoverArt.coverFile(this, key).exists()) return@mapNotNull null
                key to label
            }
        if (targets.isEmpty()) {
            Toast.makeText(this,
                "All Games titles already have cover art", Toast.LENGTH_LONG).show()
            return
        }
        val status = TextView(this).apply {
            text = "Starting…"; textSize = 16f
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        var cancelled = false
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Fetching cover art")
            .setView(status)
            .setNegativeButton("Cancel") { _, _ -> cancelled = true }
            .setCancelable(false)
            .create()
        dialog.show()
        Thread {
            var done = 0; var got = 0; var skipped = 0
            for ((key, label) in targets) {
                if (cancelled) break
                runOnUiThread {
                    status.text = "(${done + 1}/${targets.size}) $label\n" +
                        "Got $got, skipped $skipped"
                }
                var saved = false
                try {
                    for (cand in CoverArt.search(label)) {
                        if (cancelled) break
                        val bmp = CoverArt.downloadBitmap(cand.url)
                        if (bmp != null) {
                            saved = CoverArt.saveCover(this, key, bmp)
                            if (saved) break
                        }
                    }
                } catch (e: Exception) { /* skip failure */ }
                if (saved) got++ else skipped++
                done++
                try { Thread.sleep(400) } catch (e: Exception) {} // polite rate limit
            }
            runOnUiThread {
                dialog.dismiss()
                Toast.makeText(this,
                    if (cancelled) "Cover fetch cancelled: got $got, skipped $skipped"
                    else "Cover art done: got $got, skipped $skipped",
                    Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    // Official Xbox wallpapers page in the browser. No scraping / fake
    // catalog: Joseph picks an image there, then either downloads the file
    // and uses the photo picker, or copies the image link and uses
    // "Download wallpaper from URL" below.

    // Explicit wallpaper-type chooser. Cycling Static -> Dynamic replaced
    // the user's image with an animated style before reaching Dynamic
    // image, which looked like their wallpaper had reset to default.
    private fun showWallpaperTypeChooser() {
        val hasCustom = Prefs.hasCustomWallpaperFile(this)
        val current = Prefs.wallpaperType(this)
        val labels = arrayOf(
            "Static — wallpaper image as-is" + if (current == 0) "  ✓" else "",
            "Dynamic — animated styles (particles, waves…)" +
                if (current == 1) "  ✓" else "",
            "Dynamic image — animate MY wallpaper" +
                if (current == 2) "  ✓" else ""
        )
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Wallpaper type")
            .setItems(labels) { _, which ->
                Prefs.setWallpaperType(this, which)
                when (which) {
                    2 -> if (hasCustom) {
                        // Preserve + animate the user's set wallpaper.
                        Prefs.setUseCustomWallpaper(this, true)
                        Toast.makeText(this,
                            "Animating your wallpaper (Dynamic image)",
                            Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this,
                            "No custom wallpaper set — animating the " +
                                "built-in gradient. Download or pick a " +
                                "wallpaper and it will be animated instead.",
                            Toast.LENGTH_LONG).show()
                    }
                    1 -> if (hasCustom) Toast.makeText(this,
                        "Animated style on — your wallpaper image is saved; " +
                            "pick Dynamic image to animate it",
                        Toast.LENGTH_LONG).show()
                }
                rebuild()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showXboxWallpapers() {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Xbox.com wallpapers")
            .setMessage("This opens the official Xbox wallpapers page " +
                "(xbox.com/wallpapers) in your browser.\n\n" +
                "Pick a wallpaper and a size (Wide 2560×1440 looks best), then:\n" +
                "• Long-press the image and copy its link, come back here, and " +
                "use \"Download wallpaper from URL\", or\n" +
                "• Save the image file and use \"Pick a custom wallpaper photo\".\n\n" +
                "Tip: set Wallpaper type to \"Dynamic image\" afterwards to " +
                "animate it with Ken Burns, particles, or a glow pulse.")
            .setPositiveButton("Open Xbox.com") { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.xbox.com/wallpapers")))
                } catch (e: Exception) {
                    Toast.makeText(this, "No browser available", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDownloadDialog() {
        val input = EditText(this).apply {
            hint = "https://…/wallpaper.jpg"
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF888888.toInt())
            isFocusable = true
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Download wallpaper from URL")
            .setMessage("Paste a direct image link (jpg/png/webp), e.g. one " +
                "copied from xbox.com/wallpapers.")
            .setView(input)
            .setPositiveButton("Download") { _, _ ->
                val url = input.text.toString().trim()
                if (url.startsWith("http://") || url.startsWith("https://"))
                    downloadWallpaper(url)
                else Toast.makeText(this,
                    "That doesn't look like an http(s) image link",
                    Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun downloadWallpaper(url: String) {
        Toast.makeText(this, "Downloading wallpaper…", Toast.LENGTH_SHORT).show()
        Thread {
            var error: String? = null
            try {
                val conn = java.net.URL(url).openConnection()
                    as java.net.HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.connectTimeout = 15000; conn.readTimeout = 30000
                conn.setRequestProperty("User-Agent", "JaliteLauncher")
                if (conn.responseCode !in 200..299)
                    throw Exception("HTTP ${conn.responseCode}")
                val tmp = File(filesDir, "wallpaper.tmp")
                var total = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(16384)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > 25L * 1024 * 1024)
                                throw Exception("Image is larger than 25 MB")
                            out.write(buf, 0, n)
                        }
                    }
                }
                // Validate it's really a decodable image before replacing.
                val opts = android.graphics.BitmapFactory.Options()
                    .apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(tmp.absolutePath, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                    tmp.delete()
                    throw Exception("That link isn't a readable image")
                }
                val dest = File(filesDir, "wallpaper.img")
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true); tmp.delete()
                }
            } catch (e: Exception) {
                error = e.message ?: "download failed"
            }
            runOnUiThread {
                if (error == null) {
                    Prefs.setUseCustomWallpaper(this, true)
                    val dynamic = Prefs.wallpaperType(this) == 2 ||
                        Prefs.wallpaperType(this) == 1
                    if (Prefs.wallpaperType(this) == 1)
                        Prefs.setWallpaperType(this, 2) // animate this image
                    Toast.makeText(this,
                        "Wallpaper downloaded and set" +
                            if (dynamic) " — animated (Dynamic image)" else "",
                        Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this,
                        "Couldn't download wallpaper: $error",
                        Toast.LENGTH_LONG).show()
                }
                rebuild()
            }
        }.start()
    }

    // Check GitHub releases for a newer Jalite Launcher (background thread).

    private fun openUrl(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: Exception) {
            Toast.makeText(this, "Couldn't open link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showTextDialog(title: String, message: String,
                               initial: String, onSave: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(initial); setSelection(text.length)
            setTextColor(Color.WHITE); setHintTextColor(0xFF888888.toInt())
            isFocusable = true; isSingleLine = true
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title).setMessage(message).setView(input)
            .setPositiveButton("Save") { _, _ -> onSave(input.text.toString().trim()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showRaConnectDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val userInput = EditText(this).apply {
            hint = "RetroAchievements username"
            setText(AchievementPrefs.raUser(this@SettingsActivity))
            setTextColor(Color.WHITE); setHintTextColor(0xFF888888.toInt())
            isFocusable = true; isSingleLine = true
        }
        val keyInput = EditText(this).apply {
            hint = "Web API key (RA Settings → Keys)"
            // Never pre-fill the saved key in plain text.
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE); setHintTextColor(0xFF888888.toInt())
            isFocusable = true; isSingleLine = true
        }
        layout.addView(userInput); layout.addView(keyInput)
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Connect RetroAchievements")
            .setMessage("Enter your RA username and web API key " +
                "(retroachievements.org → Settings → Keys). Stored only " +
                "in this app, never shared." +
                if (AchievementPrefs.raConnected(this))
                    "\nLeave the key blank to keep your saved key." else "")
            .setView(layout)
            .setPositiveButton("Save & test") { _, _ ->
                val user = userInput.text.toString().trim()
                var key = keyInput.text.toString().trim()
                if (key.isBlank()) key = AchievementPrefs.raKey(this)
                if (user.isBlank() || key.isBlank()) {
                    Toast.makeText(this, "Username and API key are both needed",
                        Toast.LENGTH_LONG).show()
                } else {
                    AchievementPrefs.setRa(this, user, key)
                    rebuild(); testRaConnection()
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun testRaConnection() {
        if (!AchievementPrefs.raConnected(this)) {
            Toast.makeText(this, "Connect RetroAchievements first",
                Toast.LENGTH_SHORT).show(); return
        }
        Toast.makeText(this, "Testing RetroAchievements…",
            Toast.LENGTH_SHORT).show()
        val user = AchievementPrefs.raUser(this)
        val key = AchievementPrefs.raKey(this)
        Thread {
            val result = RetroAchievementsApi.fetchSummary(user, key)
            runOnUiThread {
                when (result) {
                    is RetroAchievementsApi.Result.Ok -> {
                        AchievementPrefs.cacheRa(this, result.json.toString())
                        Toast.makeText(this,
                            "Connected ✓ ${result.json.optString("User")} — " +
                            "${result.json.optInt("TotalPoints")} points. " +
                            "See the Achievements tab.",
                            Toast.LENGTH_LONG).show()
                    }
                    is RetroAchievementsApi.Result.Err ->
                        Toast.makeText(this, result.message,
                            Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun checkForUpdates() {
        Toast.makeText(this, "Checking for updates…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val conn = java.net.URL(
                    "https://api.github.com/repos/mrjalite/gcloud-launcher/releases/latest"
                ).openConnection() as java.net.HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "JaliteLauncher")
                conn.connectTimeout = 10000; conn.readTimeout = 10000
                val body = conn.inputStream.bufferedReader().readText()
                val tag = Regex("\"tag_name\"\\s*:\\s*\"v?([^\"]+)\"")
                    .find(body)?.groupValues?.get(1) ?: ""
                val apkUrl = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"")
                    .find(body)?.groupValues?.get(1)
                val pageUrl = Regex("\"html_url\"\\s*:\\s*\"([^\"]+/releases/tag/[^\"]+)\"")
                    .find(body)?.groupValues?.get(1)
                    ?: "https://github.com/mrjalite/gcloud-launcher/releases"
                val current = try {
                    packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                } catch (e: Exception) { "0" }
                runOnUiThread {
                    if (tag.isNotEmpty() && isNewer(tag, current)) {
                        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle("Update available: v$tag")
                            .setMessage("You're on v$current. Download the new APK?")
                            .setPositiveButton("Download") { _, _ ->
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW,
                                        Uri.parse(apkUrl ?: pageUrl)))
                                } catch (e: Exception) {
                                    Toast.makeText(this, "Couldn't open download",
                                        Toast.LENGTH_SHORT).show()
                                }
                            }
                            .setNegativeButton("Later", null)
                            .show()
                    } else {
                        Toast.makeText(this,
                            "You're up to date (v$current)", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this,
                        "Couldn't check for updates — no network?",
                        Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.trim().trimStart('v')
            .split('.').map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(latest); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun openAppOrUrl(pkg: String, url: String) {
        try {
            val i = packageManager.getLaunchIntentForPackage(pkg)
            if (i != null) startActivity(i)
            else startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show()
        }
    }


    private fun pickProfilePhoto() {
        try {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, pickProfileCode)
        } catch (e: Exception) {
            Toast.makeText(this, "No image picker available", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleProfilePhoto(uri: Uri) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1024 ||
                bounds.outHeight / (sample * 2) >= 1024) sample *= 2
            val bmp = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null,
                    BitmapFactory.Options().apply { inSampleSize = sample })
            }
            if (bmp != null && ProfilePrefs.savePhoto(this, bmp))
                Toast.makeText(this, "Profile picture set", Toast.LENGTH_SHORT).show()
            else Toast.makeText(this, "That image couldn't be read",
                Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't set profile picture", Toast.LENGTH_SHORT).show()
        }
        rebuild()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickProfileCode) {
            val uri: Uri? = data?.data
            if (resultCode == RESULT_OK && uri != null) handleProfilePhoto(uri)
            return
        }
        if (requestCode == pickMusicCode && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) {}
                val out = File(filesDir, "music.custom")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(out).use { input.copyTo(it) }
                }
                MusicPrefs.setUseCustom(this, true)
                MusicPrefs.setEnabled(this, true)
                Toast.makeText(this, "Custom music set", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Couldn't load that audio file", Toast.LENGTH_SHORT).show()
            }
            rebuild()
            return
        }
        if (requestCode == pickCode && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) { /* copy below still works */ }
                val out = File(filesDir, "wallpaper.img")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(out).use { input.copyTo(it) }
                }
                Prefs.setUseCustomWallpaper(this, true)
                val dynamic = Prefs.wallpaperType(this) == 2 ||
                    Prefs.wallpaperType(this) == 1
                if (Prefs.wallpaperType(this) == 1)
                    Prefs.setWallpaperType(this, 2) // animate this image
                Toast.makeText(this, "Wallpaper set" +
                    if (dynamic) " — animated (Dynamic image)" else "",
                    Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Couldn't load that image", Toast.LENGTH_SHORT).show()
            }
            rebuild()
        }
    }
}
