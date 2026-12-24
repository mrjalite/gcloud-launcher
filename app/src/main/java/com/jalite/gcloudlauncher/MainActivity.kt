package com.jalite.gcloudlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class Entry(
    val label: String,
    val pkg: String?,
    val url: String?,
    val icon: Drawable?,
    val installTime: Long = 0L,
    val cloud: Boolean = false,
    val tab: Int = TAB_APPS,          // TAB_GAMES / TAB_APPS / TAB_SYSTEM
    val emulator: Boolean = false,
    val banner: Drawable? = null
) {
    companion object { const val TAB_GAMES = 0; const val TAB_APPS = 1; const val TAB_SYSTEM = 2 }
    val key: String get() = (if (cloud) "cloud:" else "app:") + (pkg ?: label)
}

// v1.2 navigation note: v1.1 put focusable/clickable tiles inside a GridView.
// AbsListView "selection" and child-view focus fight each other there, and
// setSelection(0) never actually requested focus, so the D-pad could start
// with nothing focused and lose focus entirely after returning from an app.
// Home is now a ScrollView of explicit rows and this activity owns focus:
// every D-pad/stick move is computed here and focus is requested directly.
class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    lateinit var wallpaperView: ImageView
    lateinit var dynamicView: DynamicWallpaperView
    private lateinit var dimView: View
    lateinit var scanlineView: View
    lateinit var columnView: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var scrollContent: LinearLayout
    private lateinit var clock: TextView
    private lateinit var avatarView: ImageView
    private lateinit var gamertagView: TextView
    private lateinit var statusView: TextView
    private lateinit var batteryView: BatteryView
    private lateinit var batteryText: TextView
    private lateinit var settingsBtn: Button
    private val timer = Timer()
    private var player: MediaPlayer? = null

    private class TileRef(val view: View, val entry: Entry, val section: String)
    private val rows = mutableListOf<MutableList<TileRef>>()
    private var focusRow = 0
    private var focusCol = 0
    private var lastFocusKey: String? = null
    private var pendingCoverKey: String? = null
    private var lastStickMove = 0L
    private var stickNeutral = true
    private var settingsSelected = false
    private var currentTab = 0 // 0 Home, 1 Games, 2 Apps, 3 System, 4 Achievements
    private var raFetching = false
    private var tabFocus = 0
    private var tabsSelected = false
    private val tabViews = mutableListOf<TextView>()
    private var contentWidthPx = 0

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // v1.2.1 one-time repair: v1.2 could look zoomed-in on device
        // (whole-UI render scale + oversized tiles). Reset those prefs.
        val sp = getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
        // Migrations run ONCE only, gated by flags/schema version. User
        // settings are never reset on update: defaults apply only when a
        // pref is absent, and internal files are never wiped.
        if (!sp.getBoolean("v121_fix", false)) {
            val e = sp.edit().putBoolean("v121_fix", true)
            // Only the original v1.2 zoom repair, and only for installs
            // with no later settings — never overwrite a configured user.
            val configured = sp.contains("accent") || sp.contains("wall_type") ||
                sp.contains("favorites") || sp.contains("home_layout")
            if (!configured) {
                e.putInt("render_scale", 100)
                if (sp.getInt("columns", 6) < 5) e.putInt("columns", 6)
                if (sp.getInt("tile", 1) > 1) e.putInt("tile", 1)
            }
            e.apply()
        }
        if (sp.getInt("pref_schema_version", 0) < 16) {
            val e = sp.edit().putInt("pref_schema_version", 16)
            // v1.6 recovery: Dynamic image selected + custom wallpaper
            // file on disk but flag cleared by the old bug -> restore it
            // so the effect animates the user's own wallpaper.
            if (sp.getInt("wall_type", 0) == 2 &&
                !sp.getBoolean("custom_wall", false) &&
                File(filesDir, "wallpaper.img").exists()) {
                e.putBoolean("custom_wall", true)
            }
            e.apply()
        }
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        refresh()
        updateStatus()
        startMusic()
    }

    override fun onPause() {
        super.onPause()
        try { unregisterReceiver(batteryReceiver) } catch (e: Exception) {}
        if (::dynamicView.isInitialized) dynamicView.stop()
        player?.let { if (it.isPlaying) it.pause() }
    }

    override fun onDestroy() {
        if (::dynamicView.isInitialized) dynamicView.stop()
        stopMusic(); timer.cancel(); super.onDestroy()
    }

    private fun startMusic() {
        stopMusic()
        if (!MusicPrefs.enabled(this)) return
        try {
            val vol = MusicPrefs.volume(this) / 100f
            val custom = File(filesDir, "music.custom")
            player = if (MusicPrefs.useCustom(this) && custom.exists()) {
                MediaPlayer().apply { setDataSource(custom.absolutePath); prepare() }
            } else {
                val resId = resources.getIdentifier(
                    MusicPrefs.TRACK_RES[MusicPrefs.track(this)], "raw", packageName)
                if (resId == 0) return
                MediaPlayer.create(this, resId)
            }
            player?.apply { isLooping = true; setVolume(vol, vol); start() }
        } catch (e: Exception) { /* music optional; never crash home */ }
    }

    private fun stopMusic() {
        try { player?.stop() } catch (e: Exception) {}
        player?.release(); player = null
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        root = FrameLayout(this)
        wallpaperView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        dynamicView = DynamicWallpaperView(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            visibility = View.GONE
        }
        dimView = View(this).apply { layoutParams = FrameLayout.LayoutParams(-1, -1) }
        scanlineView = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            visibility = View.GONE
            isFocusable = false
        }
        root.addView(wallpaperView); root.addView(dynamicView); root.addView(dimView)
        // v1.7 trailer-style cinematic scrim: dark fade from top-left so
        // header/tabs/section type stays legible over any wallpaper,
        // while the wallpaper/dynamic effect still shows through.
        root.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0x8C000000.toInt(), 0x33000000, 0x00000000, 0x59000000))
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            isFocusable = false; isClickable = false
        })

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.START
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            setPadding(dp(40), dp(14), dp(40), dp(14))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            // v1.6: top-aligned so battery/Wi-Fi/clock/date sit higher
            gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            minimumHeight = dp(60)
        }
        // Xbox Series X style profile block: profile picture + gamertag.
        // v1.6: tap the picture (or gamertag) to upload a photo, pick a
        // built-in avatar, edit the gamertag, or reset to the J monogram.
        avatarView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)).apply {
                topMargin = dp(8)
            }
            isFocusable = false; isFocusableInTouchMode = false; isClickable = true
            contentDescription = "Profile picture — tap to change"
            setOnClickListener { showProfileMenu() }
        }
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                topMargin = dp(8)
            }
            minimumWidth = 0
            isClickable = true
            setOnClickListener { showProfileMenu() }
        }
        gamertagView = TextView(this).apply {
            text = ProfilePrefs.gamertag(this@MainActivity)
            textSize = 26f; maxLines = 1; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.01f
        }
        titleBox.addView(gamertagView)
        titleBox.addView(TextView(this).apply {
            text = "JALITE LAUNCHER"; textSize = 11f; maxLines = 1
            letterSpacing = 0.22f
            setTextColor(0xFF9A9A9A.toInt())
        })
        header.addView(avatarView); header.addView(titleBox)
        // v1.6 horizontal battery icon (fill = charge, color by level,
        // bolt + pulse while charging) with % text next to it.
        batteryView = BatteryView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(17)).apply {
                gravity = Gravity.TOP; topMargin = dp(1); rightMargin = dp(6)
            }
            contentDescription = "Battery"
        }
        batteryText = TextView(this).apply {
            textSize = 14f; setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.TOP or Gravity.END
            includeFontPadding = false
            setPadding(0, dp(2), dp(16), 0)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.TOP
            }
        }
        statusView = TextView(this).apply {
            textSize = 14f; setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.TOP or Gravity.END
            includeFontPadding = false
            setPadding(0, dp(2), dp(18), 0)
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.TOP
            }
        }
        clock = TextView(this).apply {
            text = SimpleDateFormat("EEE MMM d   h:mm a", Locale.US).format(Date())
            textSize = 18f; setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.TOP or Gravity.END
            includeFontPadding = false
            setPadding(0, 0, dp(18), 0)
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.TOP
            }
        }
        settingsBtn = Button(this).apply {
            text = "⚙  Settings"
            isFocusable = false; isFocusableInTouchMode = false
            isAllCaps = false; textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(dp(18), dp(9), dp(18), dp(9))
            background = pillBackground(false)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                gravity = Gravity.TOP; topMargin = dp(2)
            }
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        header.addView(batteryView); header.addView(batteryText)
        header.addView(statusView)
        header.addView(clock); header.addView(settingsBtn)
        column.addView(header)
        // Xbox-style tab bar: Home | Games | Apps | System | Achievements
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            setPadding(0, dp(14), 0, dp(8))
        }
        listOf("Home", "Games", "Apps", "System", "Achievements").forEachIndexed { i, name ->
            val tv = TextView(this).apply {
                text = name; textSize = 20f; gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(24), dp(8), dp(24), dp(8))
                isFocusable = false; isFocusableInTouchMode = false; isClickable = true
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                    if (i > 0) leftMargin = dp(8)
                }
                setOnClickListener { switchTab(i, focusTiles = true) }
            }
            tabViews.add(tv); tabBar.addView(tv)
        }
        tabBar.addView(TextView(this).apply {
            text = "LB / RB switch tabs"; textSize = 13f
            setTextColor(0xFF999999.toInt()); gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        column.addView(tabBar)

        scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            isFillViewport = true
            isFocusable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        scrollContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.START
            layoutParams = FrameLayout.LayoutParams(-1, -2)
            setPadding(0, dp(4), 0, dp(32))
        }
        scroll.addView(scrollContent)
        column.addView(scroll)

        // v1.5 footer: Xbox button-symbol hint bar (drawn programmatically,
        // no copyrighted assets) over a bottom vignette (added below).
        fun btnSymbol(letter: String, bg: Int, fg: Int = Color.WHITE): TextView =
            TextView(this).apply {
                text = letter; textSize = 11f; gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(fg)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(bg)
                    setStroke(dp(1), 0x66FFFFFF)
                }
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
            }
        fun pillSymbol(text: String): TextView = TextView(this).apply {
            this.text = text; textSize = 10f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(6).toFloat(); setColor(0xFF2A2A2A.toInt())
                setStroke(dp(1), 0x66FFFFFF)
            }
            setPadding(dp(6), dp(2), dp(6), dp(2))
            layoutParams = LinearLayout.LayoutParams(-2, dp(22))
        }
        fun hintLabel(text: String): TextView = TextView(this).apply {
            this.text = text; textSize = 14f
            setTextColor(0xFFF2F2F2.toInt())
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
            setPadding(dp(6), 0, dp(18), 0)
            layoutParams = LinearLayout.LayoutParams(-2, -2)
        }
        val hint = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(2))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            isFocusable = false
        }
        hint.addView(btnSymbol("✚", 0xFF2A2A2A.toInt())) // D-pad cross
        hint.addView(hintLabel("Move"))
        hint.addView(pillSymbol("LB")); hint.addView(hintLabel(""))
        hint.addView(pillSymbol("RB")); hint.addView(hintLabel("Tabs"))
        hint.addView(btnSymbol("A", 0xFF107C10.toInt()))
        hint.addView(hintLabel("Launch"))
        hint.addView(btnSymbol("X", 0xFF0078D4.toInt()))
        hint.addView(hintLabel("Pin favorite"))
        hint.addView(btnSymbol("Y", 0xFFFFC400.toInt(), Color.BLACK))
        hint.addView(hintLabel("Tile options"))
        hint.addView(btnSymbol("☰", 0xFF2A2A2A.toInt()))
        hint.addView(hintLabel("Settings").apply { setPadding(dp(6), 0, 0, 0) })
        column.addView(hint)
        columnView = column
        // Bottom vignette: dark gradient fade behind the hint bar so the
        // footer stays legible over wallpaper/tiles. Non-interactive.
        val vignette = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0x80000000.toInt(), 0xF2000000.toInt()))
            layoutParams = FrameLayout.LayoutParams(-1, dp(116)).apply {
                gravity = Gravity.BOTTOM
            }
            isFocusable = false; isClickable = false
        }
        root.addView(vignette)
        root.addView(column); root.addView(scanlineView)
        setContentView(root)

        timer.scheduleAtFixedRate(object : TimerTask() {
            override fun run() {
                runOnUiThread {
                    clock.text = SimpleDateFormat("EEE MMM d   h:mm a", Locale.US).format(Date())
                    updateStatus()
                }
            }
        }, 0, 15_000)
    }

    // Battery % + Wi-Fi state in the header (no location permission needed;
    // SSID is shown only if Android hands it over, otherwise signal state).
    private fun updateStatus() {
        if (!::statusView.isInitialized) return
        try {
            val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
            var pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (pct !in 0..100) { // fall back to sticky intent level/scale
                val lvl = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (lvl >= 0 && scale > 0) pct = lvl * 100 / scale
            }
            if (::batteryView.isInitialized)
                batteryView.setLevel(if (pct in 0..100) pct else -1, charging)
            if (::batteryText.isInitialized)
                batteryText.text = if (pct in 0..100) "$pct%" else "--%"
        } catch (e: Exception) {}
        var wifi = "📶 —"
        try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            when {
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> {
                    var label = "Wi-Fi"
                    try {
                        @Suppress("DEPRECATION")
                        val info = (applicationContext.getSystemService(WIFI_SERVICE)
                            as WifiManager).connectionInfo
                        val ssid = info?.ssid?.trim('"')
                        if (!ssid.isNullOrEmpty() && ssid != "<unknown ssid>") label = ssid
                        else if (info != null) {
                            val level = WifiManager.calculateSignalLevel(info.rssi, 5)
                            label = "Wi-Fi ${"▂▄▆█".take(level.coerceIn(1, 4))}"
                        }
                    } catch (e: Exception) {}
                    wifi = "📶 $label"
                }
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true ->
                    wifi = "📶 Mobile"
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true ->
                    wifi = "🌐 Ethernet"
            }
        } catch (e: Exception) {}
        statusView.text = wifi
    }

    // v1.4.2: letterbox column resizing REMOVED entirely. It collapsed
    // the home UI into a narrow centered strip on device (header stacked,
    // no tiles) while the wallpaper stayed full-screen. The UI column is
    // always MATCH_PARENT full window. The Screen size setting is kept
    // stored (16:9 default) but no longer resizes/centers/squeezes layout;
    // it is a no-op for geometry until a safe implementation exists.
    private fun applyScreenSize() {
        val dm = resources.displayMetrics
        // Full landscape window width for tile math; never a shrunken value.
        val rootW = if (::root.isInitialized) root.width else 0
        contentWidthPx = maxOf(rootW, dm.widthPixels, dm.heightPixels)
        columnView.layoutParams = FrameLayout.LayoutParams(-1, -1)
        columnView.scaleX = 1f; columnView.scaleY = 1f
        columnView.requestLayout()
    }

    // Decode big downloaded wallpapers downsampled so a huge image
    // (e.g. 8K from xbox.com) can't OOM the launcher.
    private fun decodeSampled(file: File, maxWidth: Int): android.graphics.Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
            BitmapFactory.decodeFile(file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Exception) { null }
    }

    private fun refresh() {
        try { refreshInner() } catch (e: Exception) {
            // Never leave a blank home: fall back to cloud tiles.
            try {
                if (rows.isEmpty()) {
                    scrollContent.removeAllViews(); rows.clear()
                    addSection("Cloud Gaming", fallbackCloud())
                    focusRow = 0; focusCol = 0; settingsSelected = false
                    applySelection()
                }
            } catch (e2: Exception) { /* keep header visible at minimum */ }
        }
    }

    private fun fallbackCloud() = listOf(
        Entry("Xbox Cloud Gaming", "com.microsoft.xboxone.smartglass",
            "https://www.xbox.com/play", null, cloud = true),
        Entry("GeForce NOW", "com.nvidia.geforcenow",
            "https://play.geforcenow.com", null, cloud = true),
        Entry("Steam Link", "com.valvesoftware.steamlink",
            "https://store.steampowered.com/steamlink", null, cloud = true)
    )

    private fun refreshInner() {
        updateProfileHeader()
        applyScreenSize()
        // Re-apply once the window is measured (first resume can run pre-layout).
        root.post { applyScreenSize() }
        // v1.4 home layout: Showcase gets wider side margins so more
        // wallpaper shows around the tiles.
        val sidePad = when (Prefs.homeLayout(this)) { 2 -> dp(64); 1 -> dp(28); else -> dp(40) }
        columnView.setPadding(sidePad, dp(10), sidePad, dp(16))
        val custom = File(filesDir, "wallpaper.img")
        val customBmp = if (Prefs.useCustomWallpaper(this) && custom.exists())
            decodeSampled(custom, 2560) else null
        when (Prefs.wallpaperType(this)) {
            1 -> { // Dynamic animated background
                wallpaperView.visibility = View.GONE
                dynamicView.visibility = View.VISIBLE
                dynamicView.configureAnimated(
                    Prefs.dynamicStyle(this), Prefs.accent(this),
                    Prefs.dynamicSpeed(this), Prefs.dynamicIntensity(this))
                dynamicView.start()
            }
            2 -> { // Dynamic effect over custom/downloaded image (or gradient)
                wallpaperView.visibility = View.GONE
                dynamicView.visibility = View.VISIBLE
                val colors = Prefs.WALLPAPERS[
                    Prefs.wallpaperIdx(this).coerceIn(0, Prefs.WALLPAPERS.lastIndex)].second
                dynamicView.configureImageEffect(
                    Prefs.imageEffect(this), customBmp, colors, Prefs.accent(this),
                    Prefs.dynamicSpeed(this), Prefs.dynamicIntensity(this))
                dynamicView.start()
            }
            else -> { // Static (built-in gradient or custom/downloaded photo)
                dynamicView.stop()
                dynamicView.visibility = View.GONE
                wallpaperView.visibility = View.VISIBLE
                wallpaperView.setImageDrawable(
                    if (customBmp != null) BitmapDrawable(resources, customBmp)
                    else Prefs.wallpaperDrawable(this))
            }
        }
        dimView.setBackgroundColor(Prefs.dimColor(this))
        applyFilter()
        updateSettingsButton()

        val (cloud, apps) = try { loadEntries() }
            catch (e: Exception) { fallbackCloud() to emptyList() }
        val byKey = (cloud + apps).associateBy { it.key }
        val favorites = LibraryPrefs.favorites(this).mapNotNull { byKey[it] }
        val recent = LibraryPrefs.recent(this).mapNotNull { byKey[it] }

        scrollContent.removeAllViews()
        rows.clear()
        val games = apps.filter { it.tab == Entry.TAB_GAMES }
        val regularApps = apps.filter { it.tab == Entry.TAB_APPS }
        val systemApps = apps.filter { it.tab == Entry.TAB_SYSTEM }
        when (currentTab) {
            1 -> { // Games: games + emulators + cloud gaming
                if (cloud.isNotEmpty()) addSection("Cloud Gaming", cloud)
                if (games.isNotEmpty()) addSection("Games & Emulators", games)
                if (rows.isEmpty()) {
                    addEmptyState("No games or emulators found yet.\nY on any tile can move it here.")
                    addSection("Cloud Gaming", fallbackCloud())
                }
            }
            2 -> { // Apps: regular user-installed non-game apps
                if (regularApps.isNotEmpty()) addSection("Apps", regularApps)
                if (rows.isEmpty()) {
                    addEmptyState("No regular apps here.\nY on any tile can move it here.")
                    addSection("Cloud Gaming", fallbackCloud())
                }
            }
            3 -> { // System: system apps only, still launchable
                if (systemApps.isNotEmpty()) addSection("System Apps", systemApps)
                if (rows.isEmpty()) {
                    addEmptyState("No system apps found.")
                    addSection("Cloud Gaming", fallbackCloud())
                }
            }
            4 -> addAchievementsTab()
            else -> { // Home: hero + favorites + recent + cloud
                val showFav = FavoritesPrefs.show(this)
                val heroPool = (recent + (if (showFav) favorites else emptyList()) +
                    cloud + games + regularApps).distinctBy { it.key }
                if (heroPool.isNotEmpty()) addHero(heroPool.take(3))
                if (showFav && favorites.isNotEmpty())
                    addSection("★ Favorites", favorites)
                if (RecentPrefs.show(this) && recent.isNotEmpty())
                    addSection("Recently Played", recent)
                if (cloud.isNotEmpty()) addSection("Cloud Gaming", cloud)
                if (rows.isEmpty()) addSection("Cloud Gaming", fallbackCloud())
            }
        }

        // v1.2.1: manual selection model (no Android view focus at all).
        // Restore selection to the same tile after returning from an app
        // or Settings; otherwise land on the very first tile.
        var restored = false
        if (lastFocusKey != null) {
            outer@ for ((r, row) in rows.withIndex()) {
                for ((c, ref) in row.withIndex()) {
                    if (ref.entry.key == lastFocusKey) {
                        focusRow = r; focusCol = c; restored = true; break@outer
                    }
                }
            }
        }
        if (!restored) { focusRow = 0; focusCol = 0 }
        applySelection()
        scrollContent.post { scrollSelectionIntoView() }
    }



    // ---- v1.8 Achievements tab ----
    private fun achEntry(id: String, label: String, url: String? = null) =
        Entry(label, "ach:$id", url, null)

    private fun addAchCard(title: String, body: String, entry: Entry) {
        val card = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(0xE6141414.toInt()); setStroke(dp(1), 0x2EFFFFFF)
            }
            isClickable = true; isFocusable = false
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(14)
            }
            setOnClickListener { selectByView(this); launch(entry) }
            setOnLongClickListener { selectByView(this); true }
        }
        val text = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(18), dp(24), dp(18))
            layoutParams = FrameLayout.LayoutParams(-1, -2)
        }
        text.addView(TextView(this).apply {
            this.text = title; textSize = 22f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        text.addView(TextView(this).apply {
            this.text = body; textSize = 16f
            setTextColor(0xFFD8D8D8.toInt())
            setPadding(0, dp(6), 0, 0); setLineSpacing(0f, 1.25f)
        })
        card.addView(text)
        scrollContent.addView(card)
        rows.add(mutableListOf(TileRef(card, entry, "Achievements")))
    }

    private fun addAchHeading(name: String) {
        scrollContent.addView(TextView(this).apply {
            text = name.uppercase(); textSize = 15f
            setTextColor(0xFFEDEDED.toInt())
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.16f
            setShadowLayer(5f, 0f, 1f, Color.BLACK)
            setPadding(dp(2), dp(24), 0, dp(12))
        })
    }

    private fun fmt(n: Int) = String.format(Locale.US, "%,d", n)

    private fun addAchievementsTab() {
        // RetroAchievements (official API, user's own key)
        addAchHeading("RetroAchievements")
        if (!AchievementPrefs.raConnected(this)) {
            addAchCard("🏆 Connect RetroAchievements",
                "See your points, true points, rank and recent unlocks here.\n" +
                "A  Connect in Settings → Achievements (username + web API key " +
                "from retroachievements.org → Settings → Keys).",
                achEntry("ra-connect", "Connect RetroAchievements"))
        } else {
            val user = AchievementPrefs.raUser(this)
            val j = AchievementPrefs.cachedRa(this)
            if (j == null) {
                addAchCard("🏆 RetroAchievements — $user",
                    "Connected. Press A to load your stats.\n" +
                    "Points, true points, rank and recent unlocks will show here.",
                    achEntry("ra-refresh", "Load RetroAchievements stats"))
            } else {
                val rank = j.optInt("Rank", 0)
                val totalRanked = j.optInt("TotalRanked", 0)
                val body = StringBuilder()
                body.append("Points: ${fmt(j.optInt("TotalPoints"))}")
                body.append("   True points: ${fmt(j.optInt("TotalTruePoints"))}")
                if (j.optInt("TotalSoftcorePoints") > 0)
                    body.append("   Softcore: ${fmt(j.optInt("TotalSoftcorePoints"))}")
                if (rank > 0) body.append("\nRank: #${fmt(rank)}" +
                    if (totalRanked > 0) " of ${fmt(totalRanked)}" else "")
                val presence = j.optString("RichPresenceMsg")
                if (presence.isNotBlank()) body.append("\n$presence")
                val motto = j.optString("Motto")
                if (motto.isNotBlank()) body.append("\n“$motto”")
                body.append("\nA  Open RA profile   ·   Y  Refresh stats")
                addAchCard("🏆 RetroAchievements — ${j.optString("User", user)}",
                    body.toString(),
                    achEntry("ra-profile", "RetroAchievements profile",
                        AchievementPrefs.raProfileUrl(this)))
                // Recent games with progress
                val awarded = j.optJSONObject("Awarded")
                val recentGames = j.optJSONArray("RecentlyPlayed")
                if (recentGames != null && recentGames.length() > 0) {
                    addAchHeading("Recent RA games")
                    for (i in 0 until minOf(recentGames.length(), 5)) {
                        val g = recentGames.optJSONObject(i) ?: continue
                        val gid = g.optInt("GameID")
                        val a = awarded?.optJSONObject(gid.toString())
                        val got = a?.optInt("NumAchieved") ?: 0
                        val total = a?.optInt("NumPossibleAchievements")
                            ?: g.optInt("AchievementsTotal")
                        val pct = if (total > 0) got * 100 / total else 0
                        addAchCard(g.optString("Title", "Game"),
                            "${g.optString("ConsoleName")}  ·  $got/$total achievements ($pct%)" +
                            (if ((a?.optInt("NumAchievedHardcore") ?: 0) > 0)
                                "  ·  ${a?.optInt("NumAchievedHardcore")} hardcore" else "") +
                            "\nA  Open game on RetroAchievements",
                            achEntry("ra-game-$gid", g.optString("Title"),
                                "https://retroachievements.org/game/$gid"))
                    }
                }
                // Recent unlocks
                val unlocks = mutableListOf<org.json.JSONObject>()
                val ra = j.optJSONObject("RecentAchievements")
                if (ra != null) {
                    val gameKeys = ra.keys()
                    while (gameKeys.hasNext()) {
                        val perGame = ra.optJSONObject(gameKeys.next()) ?: continue
                        val achKeys = perGame.keys()
                        while (achKeys.hasNext())
                            perGame.optJSONObject(achKeys.next())?.let { unlocks.add(it) }
                    }
                }
                unlocks.sortByDescending { it.optString("DateAwarded") }
                if (unlocks.isNotEmpty()) {
                    addAchHeading("Recent unlocks")
                    unlocks.take(10).forEach { a ->
                        addAchCard("🏅 ${a.optString("Title")}",
                            "${a.optString("GameTitle")}  ·  ${a.optInt("Points")} pts" +
                            (if (a.optInt("HardcoreAchieved") == 1) "  ·  Hardcore" else "") +
                            "\n${a.optString("Description")}" +
                            "\nUnlocked ${a.optString("DateAwarded")}",
                            achEntry("ra-ach-${a.optInt("ID")}", a.optString("Title"),
                                "https://retroachievements.org/achievement/${a.optInt("ID")}"))
                    }
                }
            }
            // Background refresh if cache is stale (>30 min)
            if (AchievementPrefs.raCacheAgeMs(this) > 30 * 60 * 1000L)
                refreshRaStats(showToast = false)
        }
        // TrueAchievements (no public API: profile link + manual score)
        addAchHeading("TrueAchievements (Xbox)")
        val gt = AchievementPrefs.taGamertag(this)
        if (gt.isBlank()) {
            addAchCard("🎮 Connect TrueAchievements",
                "TrueAchievements has no public API for apps, so Jalite " +
                "Launcher links your profile and can show your TA score " +
                "entered manually.\nA  Set up in Settings → Achievements.",
                achEntry("ta-connect", "Connect TrueAchievements"))
        } else {
            val body = StringBuilder("Gamertag: $gt")
            val score = AchievementPrefs.taScore(this)
            val ratio = AchievementPrefs.taRatio(this)
            val gs = AchievementPrefs.taGamerscore(this)
            if (score.isNotBlank()) body.append("\nTA Score: $score (manual entry)")
            if (ratio.isNotBlank()) body.append("\nTA Ratio: $ratio (manual entry)")
            if (gs.isNotBlank()) body.append("\nGamerscore: $gs (manual entry)")
            if (score.isBlank() && ratio.isBlank() && gs.isBlank())
                body.append("\nAdd your TA score in Settings → Achievements " +
                    "to show it here (TA has no public API, so it can't auto-sync).")
            body.append("\nA  Open TrueAchievements profile")
            addAchCard("🎮 TrueAchievements", body.toString(),
                achEntry("ta-profile", "TrueAchievements profile",
                    AchievementPrefs.taProfileUrl(this)))
        }
        if (rows.isEmpty())
            addSection("Cloud Gaming", fallbackCloud())
    }

    private fun refreshRaStats(showToast: Boolean) {
        if (raFetching || !AchievementPrefs.raConnected(this)) return
        raFetching = true
        val user = AchievementPrefs.raUser(this)
        val key = AchievementPrefs.raKey(this)
        Thread {
            val result = RetroAchievementsApi.fetchSummary(user, key)
            runOnUiThread {
                raFetching = false
                when (result) {
                    is RetroAchievementsApi.Result.Ok -> {
                        AchievementPrefs.cacheRa(this, result.json.toString())
                        if (showToast) toast("RetroAchievements stats updated")
                        if (currentTab == 4) refresh()
                    }
                    is RetroAchievementsApi.Result.Err ->
                        if (showToast) Toast.makeText(this, result.message,
                            Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun addEmptyState(msg: String) {
        scrollContent.addView(TextView(this).apply {
            text = msg; textSize = 18f; setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(0xCC101010.toInt()); setStroke(dp(1), 0x2EFFFFFF)
            }
            setPadding(dp(28), dp(36), dp(28), dp(36))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        })
    }

    private fun switchTab(i: Int, focusTiles: Boolean) {
        currentTab = i.coerceIn(0, 4)
        tabFocus = currentTab
        tabsSelected = !focusTiles
        settingsSelected = false
        lastFocusKey = null
        focusRow = 0; focusCol = 0
        scroll.scrollTo(0, 0)
        refresh()
        applySelection()
    }

    private fun updateTabBar() {
        val accent = Prefs.accent(this)
        tabViews.forEachIndexed { i, tv ->
            val active = i == currentTab
            val focused = tabsSelected && i == tabFocus
            tv.setTextColor(if (active || focused) Color.WHITE else 0xFFB8B8B8.toInt())
            tv.typeface = Typeface.create("sans-serif-medium",
                if (active) Typeface.BOLD else Typeface.NORMAL)
            tv.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                // v1.7 trailer tab pills: selected tab = accent-green fill,
                // D-pad focus on the tab bar = white ring around the pill.
                setColor(if (active) accent else 0x00000000)
                if (focused) setStroke(dp(3), Color.WHITE)
                else if (!active) setStroke(dp(1), 0x1FFFFFFF)
            }
        }
    }

    private fun addHero(items: List<Entry>) {
        val layout = Prefs.homeLayout(this)
        val sidePad = when (layout) { 2 -> dp(64); 1 -> dp(28); else -> dp(40) }
        val avail = ((if (contentWidthPx > 0) contentWidthPx
            else resources.displayMetrics.widthPixels) - sidePad * 2).coerceAtLeast(dp(600))
        val spacing = when (layout) { 2 -> dp(24); 1 -> dp(12); else -> dp(16) }
        val heroH = when (layout) { 2 -> dp(320); 1 -> dp(210); else -> dp(262) }
        val heroW = (avail * 0.54f).toInt().coerceAtLeast(dp(220))
        val sideW = ((avail - heroW - spacing * 2) / 2).coerceAtLeast(dp(90))
        val rowLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            // Showcase: big breathing room around the hero so the
            // wallpaper is the star; Compact squeezes it down.
            setPadding(0, when (layout) { 2 -> dp(44); 1 -> dp(4); else -> dp(10) },
                0, if (layout == 2) dp(40) else spacing)
        }
        // Trailer-style "Jump back in" heading above the hero row.
        scrollContent.addView(TextView(this).apply {
            text = "Jump back in"
            textSize = if (layout == 1) 24f else 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
            setPadding(dp(2), if (layout == 2) dp(28) else dp(8), 0, dp(14))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        })
        val refs = mutableListOf<TileRef>()
        items.forEachIndexed { i, e ->
            val tile = if (i == 0) makeHeroTile(e) else makeTile(e, sideW)
            tile.layoutParams = LinearLayout.LayoutParams(
                if (i == 0) heroW else sideW, heroH).apply {
                if (i > 0) leftMargin = spacing
            }
            rowLayout.addView(tile)
            refs.add(TileRef(tile, e, "Hero"))
        }
        scrollContent.addView(rowLayout)
        rows.add(refs)
    }


    private fun drawableToBitmap(d: Drawable, size: Int = 512): Bitmap? {
        return try {
            if (d is BitmapDrawable && d.bitmap != null) return d.bitmap
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            d.setBounds(0, 0, size, size)
            d.draw(canvas)
            bmp
        } catch (e: Exception) { null }
    }

    // v1.5 solid filled artwork: custom cover > banner crop-fill >
    // icon artwork filling the tile (enlarged crop-fill backdrop +
    // large sharp icon) over an opaque gradient. Never transparent.
    private fun addArtwork(tile: FrameLayout, e: Entry, hero: Boolean) {
        val cover = coverFile(e.key)
        val hasCover = LibraryPrefs.hasCover(this, e.key) && cover.exists()
        if (hasCover) {
            val bmp = BitmapFactory.decodeFile(cover.absolutePath)
            if (bmp != null) {
                tile.addView(ImageView(this).apply {
                    layoutParams = FrameLayout.LayoutParams(-1, -1)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    alpha = 1f
                    setImageBitmap(bmp)
                })
                return
            }
        }
        // v1.5 branded cloud covers (drawn, no copyrighted assets):
        // Xbox Cloud Gaming / GeForce NOW / Steam Link always filled,
        // installed app or web shortcut alike.
        val brand = when {
            e.pkg == "com.microsoft.xboxone.smartglass" ||
                e.label.startsWith("Xbox Cloud") ->
                Triple("X", "XBOX", "CLOUD GAMING")
            e.pkg == "com.nvidia.geforcenow" ||
                e.label.startsWith("GeForce") ->
                Triple("G", "GEFORCE NOW", "CLOUD GAMING")
            e.pkg == "com.valvesoftware.steamlink" ||
                e.label.startsWith("Steam Link") ->
                Triple("S", "STEAM LINK", "STREAM YOUR PC")
            else -> null
        }
        if (brand != null) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(-1, -1)
                setPadding(dp(10), dp(14), dp(10), dp(52))
            }
            box.addView(TextView(this).apply {
                text = brand.first
                textSize = if (hero) 92f else 64f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setShadowLayer(14f, 0f, 4f, 0xAA000000.toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0x33000000)
                    setStroke(dp(3), 0xCCFFFFFF.toInt())
                }
                val sz = if (hero) dp(150) else dp(104)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            })
            box.addView(TextView(this).apply {
                text = brand.second
                textSize = if (hero) 26f else 18f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                letterSpacing = 0.12f
                setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setShadowLayer(8f, 0f, 2f, Color.BLACK)
                setPadding(0, dp(12), 0, 0)
            })
            box.addView(TextView(this).apply {
                text = brand.third
                textSize = if (hero) 14f else 11f
                letterSpacing = 0.3f
                setTextColor(0xFFDDDDDD.toInt()); gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            })
            tile.addView(box)
            return
        }
        if (e.banner != null) {
            tile.addView(ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(-1, -1)
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = 1f
                setImageDrawable(e.banner)
            })
            return
        }
        if (e.icon != null) {
            val bmp = drawableToBitmap(e.icon)
            if (bmp != null) {
                // Enlarged artwork fills every pixel of the tile.
                tile.addView(ImageView(this).apply {
                    layoutParams = FrameLayout.LayoutParams(-1, -1)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    alpha = 1f
                    setImageBitmap(bmp)
                })
                // Solid dark veil so the sharp icon + title stay readable.
                tile.addView(View(this).apply {
                    setBackgroundColor(0x66000000)
                    layoutParams = FrameLayout.LayoutParams(-1, -1)
                })
            }
            tile.addView(ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(-1, -1).apply {
                    if (hero) setMargins(dp(24), dp(18), dp(24), dp(84))
                    else setMargins(dp(8), dp(10), dp(8), dp(48))
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                alpha = 1f
                setImageDrawable(e.icon)
            })
            return
        }
        // Cloud / no-icon: big monogram on opaque branded gradient.
        tile.addView(TextView(this).apply {
            text = when {
                e.label.startsWith("Xbox") -> "X"
                e.label.startsWith("GeForce") -> "G"
                e.label.startsWith("Steam") -> "S"
                else -> e.label.trim().firstOrNull()?.uppercase() ?: "☁"
            }
            textSize = if (hero) 120f else 84f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setShadowLayer(12f, 0f, 4f, 0xAA000000.toInt())
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            setPadding(0, 0, 0, if (hero) dp(64) else dp(40))
        })
    }

    private fun makeHeroTile(e: Entry): View {
        val accent = Prefs.accent(this)
        val corner = dp(16).toFloat()
        val tile = FrameLayout(this).apply {
            isFocusable = false; isFocusableInTouchMode = false
            isClickable = true; isLongClickable = true
            background = coverBackground(e)
            foreground = coverBorder(accent, false)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, corner)
                }
            }
            clipToOutline = true
            elevation = dp(6).toFloat()
            setOnClickListener { v -> selectByView(v); launch(e) }
            setOnLongClickListener { v -> selectByView(v); tileMenu(e); true }
        }
        addArtwork(tile, e, hero = true)
        tile.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0x99000000.toInt()))
            layoutParams = FrameLayout.LayoutParams(-1, dp(130)).apply {
                gravity = Gravity.BOTTOM
            }
        })
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), 0, dp(22), dp(18))
            layoutParams = FrameLayout.LayoutParams(-1, -2).apply {
                gravity = Gravity.BOTTOM
            }
        }
        labels.addView(TextView(this).apply {
            text = e.label; textSize = 34f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
        })
        // Trailer-style accent bar under the hero title.
        labels.addView(View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(2).toFloat(); setColor(accent)
            }
            layoutParams = LinearLayout.LayoutParams(dp(120), dp(4)).apply {
                topMargin = dp(10)
            }
        })
        tile.addView(labels)
        if (e.cloud) tile.addView(badge("CLOUD", accent, Gravity.TOP or Gravity.START))
        else if (e.emulator) tile.addView(badge("EMULATOR", accent, Gravity.TOP or Gravity.START))
        if (LibraryPrefs.isFavorite(this, e.key))
            tile.addView(badge("★", accent, Gravity.TOP or Gravity.END))
        return tile
    }

    private fun addSection(name: String, items: List<Entry>) {
        if (items.isEmpty()) return
        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val layout = Prefs.homeLayout(this)
        if (layout != 2) section.addView(TextView(this).apply {
            // Showcase hides section labels for a cleaner wallpaper view.
            text = name.uppercase(); textSize = if (layout == 1) 13f else 15f
            setTextColor(0xFFEDEDED.toInt())
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.16f
            setShadowLayer(5f, 0f, 1f, Color.BLACK)
            setPadding(dp(2), if (layout == 1) dp(14) else dp(24), 0, dp(12))
        })
        // Compact packs one extra column; Showcase keeps columns but
        // smaller tiles + wider gaps so fewer rows fill the screen.
        val cols = if (layout == 1) minOf(10, Prefs.columns(this) + 1)
            else Prefs.columns(this)
        val spacing = when (layout) { 2 -> dp(26); 1 -> dp(12); else -> dp(16) }
        val sidePad = when (layout) { 2 -> dp(64); 1 -> dp(28); else -> dp(40) }
        val avail = ((if (contentWidthPx > 0) contentWidthPx
            else resources.displayMetrics.widthPixels) - sidePad * 2).coerceAtLeast(dp(600))
        // Cap tile width so low column counts can't make giant zoomed tiles
        val tileCap = when (layout) { 2 -> dp(155); 1 -> dp(150); else -> dp(200) }
        val tileW = minOf((avail - spacing * (cols - 1)) / cols, tileCap).coerceAtLeast(dp(90))
        items.chunked(cols).forEach { chunk ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, if (layout == 2) dp(10) else 0, 0,
                    if (layout == 2) dp(30) else spacing)
            }
            val refs = mutableListOf<TileRef>()
            chunk.forEachIndexed { i, e ->
                val tile = makeTile(e, tileW)
                tile.layoutParams = LinearLayout.LayoutParams(tileW, -2).apply {
                    if (i > 0) leftMargin = spacing
                }
                rowLayout.addView(tile)
                refs.add(TileRef(tile, e, name))
            }
            section.addView(rowLayout)
            rows.add(refs)
        }
        scrollContent.addView(section)
    }

    private fun loadEntries(): Pair<List<Entry>, List<Entry>> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)
        val hidden = Prefs.hidden(this)
        val overrides = TabPrefs.overrides(this)
        val apps = resolved
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in hidden }
            .map {
                val pkg = it.activityInfo.packageName
                val label = it.loadLabel(pm).toString()
                val installed = try { pm.getPackageInfo(pkg, 0).firstInstallTime }
                    catch (e: Exception) { 0L }
                val ai: ApplicationInfo? = try { pm.getApplicationInfo(pkg, 0) }
                    catch (e: Exception) { it.activityInfo.applicationInfo }
                val flags = ai?.flags ?: 0
                val isSystem = flags and ApplicationInfo.FLAG_SYSTEM != 0 ||
                    flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
                @Suppress("DEPRECATION")
                val isGame = ai?.category == ApplicationInfo.CATEGORY_GAME ||
                    flags and ApplicationInfo.FLAG_IS_GAME != 0
                val emulator = AppClassifier.isEmulator(pkg, label)
                val autoTab = AppClassifier.autoTab(pkg, label, isSystem, isGame)
                val key = "app:$pkg"
                val banner = try { ai?.loadBanner(pm) } catch (e: Exception) { null }
                Entry(label, pkg, null, it.loadIcon(pm), installed,
                    tab = overrides[key] ?: autoTab,
                    emulator = emulator, banner = banner)
            }
        val sorted = when (Prefs.sort(this)) {
            1 -> apps.sortedByDescending { it.label.lowercase() }
            2 -> apps.sortedByDescending { it.installTime }
            else -> apps.sortedBy { it.label.lowercase() }
        }
        val cloud = if (!Prefs.showCloud(this)) emptyList() else listOf(
            Entry("Xbox Cloud Gaming", "com.microsoft.xboxone.smartglass",
                "https://www.xbox.com/play", null, cloud = true, tab = Entry.TAB_GAMES),
            Entry("GeForce NOW", "com.nvidia.geforcenow",
                "https://play.geforcenow.com", null, cloud = true, tab = Entry.TAB_GAMES),
            Entry("Steam Link", "com.valvesoftware.steamlink",
                "https://store.steampowered.com/steamlink", null, cloud = true, tab = Entry.TAB_GAMES)
        )
        return cloud to sorted
    }

    private fun coverFile(key: String): File {
        val dir = File(filesDir, "covers").apply { mkdirs() }
        return File(dir, key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".img")
    }

    private fun launch(e: Entry) {
        if (e.pkg?.startsWith("ach:") == true) {
            when (e.pkg) {
                "ach:ra-connect", "ach:ta-connect" ->
                    startActivity(Intent(this, SettingsActivity::class.java))
                "ach:ra-refresh" -> { toast("Loading RetroAchievements…")
                    refreshRaStats(showToast = true) }
                else -> e.url?.let {
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
                    catch (ex: Exception) { toast("Couldn't open link") }
                }
            }
            return
        }
        player?.let { if (it.isPlaying) it.pause() }
        try {
            val launchIntent = e.pkg?.let { packageManager.getLaunchIntentForPackage(it) }
            when {
                launchIntent != null -> {
                    LibraryPrefs.recordLaunch(this, e.key)
                    lastFocusKey = e.key
                    startActivity(launchIntent)
                }
                e.url != null -> {
                    LibraryPrefs.recordLaunch(this, e.key)
                    lastFocusKey = e.key
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.url)))
                }
                else -> toast("${e.label} isn't installed")
            }
        } catch (ex: Exception) { toast("Couldn't launch ${e.label}") }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---- Tile options (Y button / long-press) ----
    private fun tileMenu(e: Entry) {
        val fav = LibraryPrefs.isFavorite(this, e.key)
        val hasCover = LibraryPrefs.hasCover(this, e.key) && coverFile(e.key).exists()
        val options = mutableListOf(
            if (fav) "★ Unpin from Favorites" else "☆ Pin to Favorites",
            "🌐 Get cover art online",
            "🖼 Set custom cover art"
        )
        if (hasCover) options.add("↩ Reset cover to icon")
        if (!e.cloud) {
            val tabNames = listOf("Games", "Apps", "System")
            for (t in 0..2) options.add(
                "⇥ Move to ${tabNames[t]}" + if (t == e.tab) " (current tab)" else "")
            if (TabPrefs.overrideFor(this, e.key) != null)
                options.add("⇥ Reset to auto tab")
        }
        options.add("▶ Launch")
        options.add("⚙ Launcher Settings")
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(if (e.cloud) e.label else
                "${e.label} — in ${listOf("Games", "Apps", "System")[e.tab]} tab")
            .setItems(options.toTypedArray()) { _, which ->
                val choice = options[which]
                when {
                    choice == "★ Unpin from Favorites" ||
                        choice == "☆ Pin to Favorites" -> togglePin(e)
                    choice == "🌐 Get cover art online" -> fetchCoverOnline(e)
                    choice == "🖼 Set custom cover art" -> pickCover(e)
                    choice == "↩ Reset cover to icon" -> {
                        coverFile(e.key).delete()
                        LibraryPrefs.setCover(this, e.key, false)
                        lastFocusKey = e.key; refresh()
                    }
                    choice.startsWith("⇥ Move to ") -> {
                        val dest = choice.removePrefix("⇥ Move to ")
                            .removeSuffix(" (current tab)")
                        val t = listOf("Games", "Apps", "System").indexOf(dest)
                        if (t == e.tab) {
                            toast("${e.label} is already in the $dest tab")
                        } else {
                            TabPrefs.setOverride(this, e.key, t)
                            toast("${e.label} moved to $dest tab")
                            // Tile left this tab (or arrived): land on first
                            // tile so selection is always sensible.
                            lastFocusKey = null; focusRow = 0; focusCol = 0
                            tabsSelected = false; settingsSelected = false
                            refresh()
                        }
                    }
                    choice == "⇥ Reset to auto tab" -> {
                        TabPrefs.setOverride(this, e.key, null)
                        toast("${e.label} back to automatic tab")
                        lastFocusKey = null; focusRow = 0; focusCol = 0; refresh()
                    }
                    choice == "▶ Launch" -> launch(e)
                    else -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }
            .setOnDismissListener { restoreFocusSoon() }
            .show()
    }

    // v1.5/v1.6: search Steam + App Store artwork by title. The dialog has
    // an editable search-title field (prefilled with the cleaned app title)
    // so a wrong match — e.g. Microsoft Edge returning Mirror's Edge — can
    // be fixed by editing the title and searching again without leaving.
    private fun fetchCoverOnline(e: Entry) {
        val preferAppStore = e.tab != Entry.TAB_GAMES && !e.emulator && !e.cloud
        val input = EditText(this).apply {
            setText(CoverArt.cleanTitle(e.label))
            setSelection(text.length)
            hint = "Search title"
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF888888.toInt())
            isFocusable = true
            setSingleLine(true)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val searchBtn = Button(this).apply {
            text = "Search"
            isFocusable = true
            setTextColor(Color.WHITE)
            setBackgroundColor(Prefs.accent(this@MainActivity))
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                leftMargin = dp(10)
            }
        }
        val status = TextView(this).apply {
            textSize = 14f; setTextColor(0xFFCCCCCC.toInt())
            setPadding(0, dp(8), 0, dp(4))
        }
        val grid = GridLayout(this).apply {
            columnCount = 3
            setPadding(0, dp(6), 0, dp(8))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(6))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(input); addView(searchBtn)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Wrong result? Edit the title above and search again."
                textSize = 12f; setTextColor(0xFF999999.toInt())
                setPadding(0, dp(4), 0, 0)
            })
            addView(status)
            addView(ScrollView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(-1, dp(300))
                addView(grid)
            })
        }
        var dialog: AlertDialog? = null
        var searchGen = 0

        fun runSearch() {
            val query = input.text.toString().trim()
            if (query.isEmpty()) {
                status.text = "Type a title to search for."
                input.requestFocus()
                return
            }
            val gen = ++searchGen
            status.text = "Searching cover art for \"$query\"\u2026"
            grid.removeAllViews()
            Thread {
                val candidates = CoverArt.search(query, preferAppStore)
                val loaded = candidates.mapNotNull { c ->
                    CoverArt.downloadBitmap(c.url)?.let { bmp -> c to bmp }
                }
                runOnUiThread {
                    if (isFinishing || isDestroyed || gen != searchGen) return@runOnUiThread
                    if (dialog?.isShowing != true) return@runOnUiThread
                    grid.removeAllViews()
                    if (loaded.isEmpty()) {
                        status.text = "No cover art found for \"$query\" " +
                            "(or no network). Try a different title above, " +
                            "or use Paste URL / Pick photo below."
                        return@runOnUiThread
                    }
                    status.text = "${loaded.size} result(s) for \"$query\" — " +
                        "A/tap applies. Wrong one? Edit the title and search again."
                    loaded.forEach { (cand, bmp) ->
                        val cell = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER_HORIZONTAL
                            setPadding(dp(6), dp(6), dp(6), dp(6))
                            isFocusable = true; isClickable = true
                            background = coverBorder(Prefs.accent(this@MainActivity), false)
                            setOnFocusChangeListener { v, has ->
                                v.background = coverBorder(Prefs.accent(this@MainActivity), has)
                            }
                            setOnClickListener {
                                if (CoverArt.saveCover(this@MainActivity, e.key, bmp)) {
                                    toast("Cover art set for ${e.label}")
                                    lastFocusKey = e.key; refresh()
                                } else toast("Couldn't save cover art")
                                dialog?.dismiss()
                            }
                        }
                        cell.addView(ImageView(this).apply {
                            layoutParams = LinearLayout.LayoutParams(dp(140), dp(196))
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            setImageBitmap(bmp)
                        })
                        cell.addView(TextView(this).apply {
                            text = "${cand.title}\n(${cand.source})"
                            textSize = 12f; gravity = Gravity.CENTER
                            maxLines = 3
                            layoutParams = LinearLayout.LayoutParams(dp(140), -2)
                        })
                        grid.addView(cell)
                    }
                }
            }.start()
        }

        searchBtn.setOnClickListener { runSearch() }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                runSearch(); true
            } else false
        }
        dialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Cover art for ${e.label}")
            .setView(content)
            .setPositiveButton("Paste image URL") { _, _ -> pasteCoverUrl(e) }
            .setNeutralButton("Pick photo") { _, _ -> pickCover(e) }
            .setNegativeButton("Cancel", null)
            .setOnDismissListener { restoreFocusSoon() }
            .create()
        dialog.show()
        searchBtn.post { searchBtn.requestFocus() }
        runSearch()
    }

    private fun pasteCoverUrl(e: Entry) {
        val input = EditText(this).apply {
            hint = "https://…/cover.jpg"
            inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
            isFocusable = true
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Cover art from URL")
            .setMessage("Paste a direct image link for ${e.label}.")
            .setView(input)
            .setPositiveButton("Download") { _, _ ->
                val url = input.text.toString().trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    toast("That doesn't look like an http(s) image link")
                    return@setPositiveButton
                }
                toast("Downloading cover…")
                Thread {
                    val bmp = CoverArt.downloadBitmap(url)
                    runOnUiThread {
                        if (bmp != null && CoverArt.saveCover(this, e.key, bmp)) {
                            toast("Cover art set for ${e.label}")
                            lastFocusKey = e.key; refresh()
                        } else toast("Couldn't download that cover")
                    }
                }.start()
            }
            .setNegativeButton("Cancel", null)
            .setOnDismissListener { restoreFocusSoon() }
            .show()
    }


    // v1.6 profile picture + gamertag in the header.
    private fun updateProfileHeader() {
        if (!::avatarView.isInitialized) return
        avatarView.setImageBitmap(
            AvatarLibrary.headerBitmap(this, Prefs.accent(this), dp(52)))
        if (::gamertagView.isInitialized)
            gamertagView.text = ProfilePrefs.gamertag(this)
    }

    private fun showProfileMenu() {
        ProfileUi.showChangePicture(this,
            onUpload = { pickProfilePhoto() },
            onChanged = { updateProfileHeader(); restoreFocusSoon() })
    }

    private fun pickProfilePhoto() {
        try {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, REQ_PROFILE)
        } catch (ex: Exception) { toast("No image picker available") }
    }

    private fun handleProfilePhoto(uri: Uri) {
        try {
            // Decode downsampled (max ~1024px) so a huge photo can't OOM.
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
            if (bmp != null && ProfilePrefs.savePhoto(this, bmp)) {
                toast("Profile picture set")
                updateProfileHeader()
            } else toast("That image couldn't be read")
        } catch (ex: Exception) { toast("Couldn't set profile picture") }
        restoreFocusSoon()
    }

    private fun togglePin(e: Entry) {
        val now = LibraryPrefs.toggleFavorite(this, e.key)
        toast(if (now) "Pinned ${e.label} to Favorites" else "Unpinned ${e.label}")
        lastFocusKey = e.key
        refresh()
    }

    private fun pickCover(e: Entry) {
        pendingCoverKey = e.key
        lastFocusKey = e.key
        try {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }, REQ_COVER)
        } catch (ex: Exception) { toast("No image picker available") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PROFILE) {
            val uri = data?.data
            if (resultCode == RESULT_OK && uri != null) handleProfilePhoto(uri)
            return
        }
        if (requestCode != REQ_COVER) return
        val key = pendingCoverKey ?: return
        pendingCoverKey = null
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                coverFile(key).outputStream().use { input.copyTo(it) }
            }
            if (BitmapFactory.decodeFile(coverFile(key).absolutePath) == null) {
                coverFile(key).delete(); toast("That image couldn't be read"); return
            }
            LibraryPrefs.setCover(this, key, true)
            toast("Cover art updated")
            lastFocusKey = key; refresh()
        } catch (ex: Exception) { toast("Couldn't set cover art") }
    }

    private fun restoreFocusSoon() {
        scrollContent.post { applySelection(); scrollSelectionIntoView() }
    }

    // ---- Explicit D-pad / controller navigation (v1.2.1) ----
    // Manual selection only: no Android view focus, no scale animation,
    // no bringToFront (which reordered tiles inside their row in v1.2).
    private fun updateSettingsButton() {
        if (!::settingsBtn.isInitialized) return
        settingsBtn.background = pillBackground(settingsSelected)
    }

    private fun applySelection() {
        val accent = Prefs.accent(this)
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, ref ->
                val sel = !settingsSelected && !tabsSelected && r == focusRow && c == focusCol
                ref.view.foreground = coverBorder(accent, sel)
                // Elevation lift only — never scale (v1.2 zoom bug).
                ref.view.elevation = if (sel) dp(12).toFloat() else dp(3).toFloat()
            }
        }
        updateSettingsButton()
        updateTabBar()
    }

    private fun scrollSelectionIntoView() {
        if (settingsSelected || tabsSelected || rows.isEmpty()) return
        val ref = rows.getOrNull(focusRow)?.getOrNull(focusCol) ?: return
        val rowLayout = ref.view.parent as? View ?: return
        val section = rowLayout.parent as? View ?: return
        val tileTop = section.top + rowLayout.top + ref.view.top
        val tileBottom = tileTop + ref.view.height
        val viewTop = scroll.scrollY
        val viewBottom = viewTop + scroll.height
        if (tileTop < viewTop + dp(4) || tileBottom > viewBottom - dp(4)) {
            scroll.smoothScrollTo(0, (tileTop - dp(56)).coerceAtLeast(0))
        }
    }

    private fun selectTile(r: Int, c: Int) {
        if (rows.isEmpty()) return
        focusRow = r.coerceIn(0, rows.lastIndex)
        focusCol = c.coerceIn(0, rows[focusRow].lastIndex)
        settingsSelected = false; tabsSelected = false
        lastFocusKey = rows[focusRow][focusCol].entry.key
        applySelection()
        scroll.post { scrollSelectionIntoView() }
    }

    private fun selectByView(v: View) {
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, ref ->
                if (ref.view == v) { selectTile(r, c); return }
            }
        }
    }

    private fun move(dr: Int, dc: Int) {
        if (settingsSelected) {
            if (dr > 0) { // down: Settings -> tabs
                settingsSelected = false; tabsSelected = true
                tabFocus = currentTab; applySelection()
            }
            return
        }
        if (tabsSelected) {
            when {
                dc != 0 -> {
                    val next = (tabFocus + dc).coerceIn(0, 4)
                    if (next != tabFocus) switchTab(next, focusTiles = false)
                }
                dr < 0 -> { // up: tabs -> Settings
                    tabsSelected = false; settingsSelected = true
                    applySelection(); scroll.smoothScrollTo(0, 0)
                }
                dr > 0 -> if (rows.isNotEmpty())
                    selectTile(0, focusCol.coerceAtMost(rows[0].lastIndex))
            }
            return
        }
        if (rows.isEmpty()) {
            if (dr < 0) { tabsSelected = true; tabFocus = currentTab; applySelection() }
            return
        }
        when {
            dc != 0 -> {
                var r = focusRow; var c = focusCol + dc
                if (c < 0) { if (r == 0) return; r--; c = rows[r].lastIndex }
                if (c > rows[r].lastIndex) {
                    if (r == rows.lastIndex) return; r++; c = 0
                }
                selectTile(r, c)
            }
            dr < 0 -> {
                if (focusRow == 0) { // up from top row -> tab bar
                    tabsSelected = true; tabFocus = currentTab
                    applySelection(); scroll.smoothScrollTo(0, 0); return
                }
                val r = focusRow - 1
                selectTile(r, focusCol.coerceAtMost(rows[r].lastIndex))
            }
            dr > 0 -> {
                if (focusRow == rows.lastIndex) return
                val r = focusRow + 1
                selectTile(r, focusCol.coerceAtMost(rows[r].lastIndex))
            }
        }
    }

    private fun focusedEntry(): Entry? =
        rows.getOrNull(focusRow)?.getOrNull(focusCol)?.entry

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { move(0, -1); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { move(0, 1); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { move(-1, 0); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { move(1, 0); return true }
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                switchTab((currentTab + 4) % 5, focusTiles = !tabsSelected)
                return true
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                switchTab((currentTab + 1) % 5, focusTiles = !tabsSelected)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                when {
                    settingsSelected -> settingsBtn.performClick()
                    tabsSelected -> if (rows.isNotEmpty())
                        selectTile(0, focusCol.coerceAtMost(rows[0].lastIndex))
                    else -> focusedEntry()?.let { launch(it) }
                }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (!settingsSelected && !tabsSelected)
                    focusedEntry()?.let {
                        if (it.pkg?.startsWith("ach:") != true) togglePin(it)
                    }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (!settingsSelected && !tabsSelected)
                    focusedEntry()?.let {
                        if (it.pkg?.startsWith("ach:") == true) {
                            toast("Refreshing RetroAchievements…")
                            refreshRaStats(showToast = true)
                        } else tileMenu(it)
                    }
                return true
            }
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BUTTON_START -> {
                startActivity(Intent(this, SettingsActivity::class.java)); return true
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B -> return true // home: swallow
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE) {
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val x = if (hatX != 0f) hatX else event.getAxisValue(MotionEvent.AXIS_X)
            val y = if (hatY != 0f) hatY else event.getAxisValue(MotionEvent.AXIS_Y)
            val now = System.currentTimeMillis()
            if (kotlin.math.abs(x) < 0.35f && kotlin.math.abs(y) < 0.35f) {
                stickNeutral = true
            } else if (stickNeutral || now - lastStickMove > 240) {
                if (kotlin.math.abs(x) > kotlin.math.abs(y))
                    move(0, if (x > 0) 1 else -1)
                else move(if (y > 0) 1 else -1, 0)
                lastStickMove = now; stickNeutral = false
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    // Portrait game-cover tile (~2:3; tile-size setting scales the ratio)
    inner class CoverTile(ctx: Context) : FrameLayout(ctx) {
        var aspect = 1.5f
        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val w = MeasureSpec.getSize(widthSpec)
            if (w > 0) super.onMeasure(widthSpec,
                MeasureSpec.makeMeasureSpec((w * aspect).toInt(), MeasureSpec.EXACTLY))
            else super.onMeasure(widthSpec, heightSpec)
        }
    }

    private fun makeTile(e: Entry, tileW: Int): View {
        val accent = Prefs.accent(this)
        val sizeIdx = Prefs.tileSize(this)
        val corner = dp(16).toFloat()
        val tile = CoverTile(this).apply {
            aspect = when (sizeIdx) { 0 -> 1.35f; 2 -> 1.65f; else -> 1.5f }
            isFocusable = false
            isFocusableInTouchMode = false
            isClickable = true
            isLongClickable = true
            background = coverBackground(e)
            foreground = coverBorder(accent, false)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, corner)
                }
            }
            clipToOutline = true
            elevation = dp(6).toFloat()
            setOnClickListener { v -> selectByView(v); launch(e) }
            setOnLongClickListener { v -> selectByView(v); tileMenu(e); true }
        }

        addArtwork(tile, e, hero = false)
        if (e.cloud) tile.addView(badge("CLOUD", accent, Gravity.TOP or Gravity.START))
        else if (e.emulator) tile.addView(badge("EMULATOR", accent, Gravity.TOP or Gravity.START))
        if (LibraryPrefs.isFavorite(this, e.key))
            tile.addView(badge("★", accent, Gravity.TOP or Gravity.END))

        tile.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0x66000000, 0xE6000000.toInt()))
            layoutParams = FrameLayout.LayoutParams(-1, dp(96)).apply {
                gravity = Gravity.BOTTOM
            }
        })
        tile.addView(TextView(this).apply {
            text = e.label
            textSize = when (sizeIdx) { 0 -> 13f; 2 -> 17f; else -> 15f }
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            maxLines = 2
            gravity = Gravity.START or Gravity.BOTTOM
            setTextColor(Color.WHITE)
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
            setPadding(dp(12), 0, dp(12), dp(10))
            layoutParams = FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.BOTTOM }
        })
        return tile
    }

    private fun badge(text: String, accent: Int, grav: Int): TextView =
        TextView(this).apply {
            this.text = text; textSize = 10f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.2f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat(); setColor(accent)
                setStroke(dp(1), 0x55FFFFFF)
            }
            layoutParams = FrameLayout.LayoutParams(-2, -2).apply {
                gravity = grav; setMargins(dp(10), dp(10), dp(10), 0)
            }
        }

    private fun coverBackground(e: Entry): GradientDrawable {
        val colors = when {
            e.cloud && e.label.startsWith("Xbox") ->
                intArrayOf(0xFF107C10.toInt(), 0xFF052E05.toInt())
            e.cloud && e.label.startsWith("GeForce") ->
                intArrayOf(0xFF76B900.toInt(), 0xFF101A00.toInt())
            e.cloud && e.label.startsWith("Steam") ->
                intArrayOf(0xFF1B78C0.toInt(), 0xFF0A1A2E.toInt())
            e.cloud -> intArrayOf(0xFF2A2A2A.toInt(), 0xFF000000.toInt())
            else -> {
                val hue = ((e.label.hashCode() and 0x7fffffff) % 360).toFloat()
                intArrayOf(
                    Color.HSVToColor(floatArrayOf(hue, 0.70f, 0.50f)),
                    Color.HSVToColor(floatArrayOf((hue + 40f) % 360f, 0.85f, 0.16f)))
            }
        }
        // v1.5: tiles always solid/opaque in every layout
        // (Showcase keeps spacing, but tiles are filled in).
        val tinted = IntArray(colors.size) { i ->
            (0xFF shl 24) or (colors[i] and 0x00FFFFFF)
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, tinted).apply {
            shape = GradientDrawable.RECTANGLE; cornerRadius = dp(16).toFloat()
        }
    }

    // v1.7: selected tile gets a trailer-style green glow — a soft outer
    // ring plus a crisp inner ring — with no scale/zoom of the tile.
    private fun coverBorder(accent: Int, selected: Boolean): Drawable {
        if (!selected) return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(0x00000000)
            setStroke(dp(1), 0x2EFFFFFF)
        }
        fun ring(strokeDp: Int, alpha: Int) = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(0x00000000)
            setStroke(dp(strokeDp), (alpha shl 24) or (accent and 0x00FFFFFF))
        }
        return LayerDrawable(arrayOf(ring(7, 0x59), ring(3, 0xFF)))
    }

    private fun pillBackground(selected: Boolean): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(999).toFloat()
            setColor(if (selected) Prefs.accent(this@MainActivity)
                else 0xCC141414.toInt())
            setStroke(dp(1), if (selected) 0xAAFFFFFF.toInt() else 0x33FFFFFF)
        }

    companion object { private const val REQ_COVER = 42; private const val REQ_PROFILE = 7001 }
}
private fun MainActivity.applyFilter() {
    // NOTE: filters apply to THIS launcher's visuals only. A normal Android
    // launcher cannot upscale/filter inside other apps or games system-wide
    // (that needs root/privileged access) — in games, enable FSR in-game or
    // in the streaming app's own settings.
    val f = FilterPrefs.filter(this)
    val sharpenAmt = FilterPrefs.sharpen(this) / 100f
    val matrix = ColorMatrix()
    when (f) {
        1 -> matrix.setSaturation(1.45f)                       // Vivid
        2 -> matrix.set(floatArrayOf(                          // Warm
            1.12f,0f,0f,0f,12f, 0f,1.0f,0f,0f,2f, 0f,0f,0.82f,0f,-8f, 0f,0f,0f,1f,0f))
        3 -> matrix.set(floatArrayOf(                          // Cool
            0.85f,0f,0f,0f,-6f, 0f,1.0f,0f,0f,2f, 0f,0f,1.18f,0f,14f, 0f,0f,0f,1f,0f))
        4 -> matrix.setSaturation(0f)                          // Grayscale
        5 -> matrix.setSaturation(1.15f)                       // CRT base
        6 -> {                                                 // FSR-style sharpen:
            // contrast + saturation lift scaled by slider (edge-sharpen look
            // for launcher wallpaper/tiles; not true FSR upscaling)
            val c = 1f + 0.45f * sharpenAmt
            val t = (1f - c) * 128f
            matrix.set(floatArrayOf(
                c,0f,0f,0f,t, 0f,c,0f,0f,t, 0f,0f,c,0f,t, 0f,0f,0f,1f,0f))
            val sat = ColorMatrix(); sat.setSaturation(1f + 0.35f * sharpenAmt)
            matrix.postConcat(sat)
        }
    }
    val colorFilter = ColorMatrixColorFilter(matrix)
    // Filter applies to the wallpaper only in v1.2.1 — never to the whole
    // UI column (that plus render scale made the screen look zoomed).
    // v1.4: target whichever background is showing (static or dynamic).
    val bg: View = if (dynamicView.visibility == View.VISIBLE) dynamicView else wallpaperView
    val other: View = if (bg === dynamicView) wallpaperView else dynamicView
    if (Build.VERSION.SDK_INT >= 31) other.setRenderEffect(null)
    if (bg === wallpaperView) wallpaperView.colorFilter = null
    if (Build.VERSION.SDK_INT >= 31 && f != 0) {
        bg.setRenderEffect(RenderEffect.createColorFilterEffect(colorFilter))
    } else {
        if (Build.VERSION.SDK_INT >= 31) bg.setRenderEffect(null)
        if (bg === wallpaperView)
            wallpaperView.colorFilter = if (f == 0) null else colorFilter
    }
    if (Build.VERSION.SDK_INT >= 31) columnView.setRenderEffect(null)
    columnView.scaleX = 1f
    columnView.scaleY = 1f
    // CRT scanlines overlay
    if (f == 5) {
        val bmp = android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888)
        val px = intArrayOf(0,0,0,0, 0,0,0,0, 0x55000000,0x55000000,0x55000000,0x55000000, 0,0,0,0)
        bmp.setPixels(px, 0, 4, 0, 0, 4, 4)
        val tile = BitmapDrawable(resources, bmp)
        tile.setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
        scanlineView.background = tile
        scanlineView.visibility = View.VISIBLE
    } else {
        scanlineView.visibility = View.GONE
    }
}
