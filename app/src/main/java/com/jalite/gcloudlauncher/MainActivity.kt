package com.jalite.gcloudlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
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
    val cloud: Boolean = false
) {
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
    private lateinit var statusView: TextView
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
    private var contentWidthPx = 0

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // v1.2.1 one-time repair: v1.2 could look zoomed-in on device
        // (whole-UI render scale + oversized tiles). Reset those prefs.
        val sp = getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)
        if (!sp.getBoolean("v121_fix", false)) {
            val e = sp.edit().putInt("render_scale", 100).putBoolean("v121_fix", true)
            if (sp.getInt("columns", 6) < 5) e.putInt("columns", 6)
            if (sp.getInt("tile", 1) > 1) e.putInt("tile", 1)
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

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.START
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            setPadding(dp(36), dp(20), dp(36), dp(16))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            minimumHeight = dp(56)
        }
        // Xbox Series X style profile block: avatar circle + gamertag
        val avatar = TextView(this).apply {
            text = "J"; textSize = 22f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(Prefs.accent(this@MainActivity))
                setStroke(dp(2), Color.WHITE)
            }
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            minimumWidth = dp(160)
        }
        titleBox.addView(TextView(this).apply {
            text = "Jalite"; textSize = 24f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        })
        titleBox.addView(TextView(this).apply {
            text = "Jalite Launcher"; textSize = 13f
            setTextColor(0xFFAAAAAA.toInt())
        })
        header.addView(avatar); header.addView(titleBox)
        statusView = TextView(this).apply {
            textSize = 16f; setTextColor(0xFFCCCCCC.toInt()); gravity = Gravity.END
            setPadding(0, 0, dp(18), 0)
        }
        clock = TextView(this).apply {
            text = SimpleDateFormat("EEE MMM d   h:mm a", Locale.US).format(Date())
            textSize = 20f; setTextColor(0xFFCCCCCC.toInt()); gravity = Gravity.END
            setPadding(0, 0, dp(18), 0)
        }
        settingsBtn = Button(this).apply {
            text = "⚙  Settings"
            isFocusable = false; isFocusableInTouchMode = false
            setTextColor(Color.WHITE)
            setBackgroundColor(0x33FFFFFF)
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        header.addView(statusView)
        header.addView(clock); header.addView(settingsBtn)
        column.addView(header)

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
            setPadding(0, dp(6), 0, dp(24))
        }
        scroll.addView(scrollContent)
        column.addView(scroll)

        val hint = TextView(this).apply {
            text = "D-pad / stick move  •  A launch  •  X pin favorite  •  Y tile options  •  Menu Settings"
            textSize = 13f; setTextColor(0xFF999999.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        column.addView(hint)
        columnView = column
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
        var battery = ""
        try {
            val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (pct in 0..100) battery = "🔋 $pct%" + if (charging) " ⚡" else ""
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
        statusView.text = listOf(battery, wifi).filter { it.isNotEmpty() }.joinToString("   ")
    }

    // Fit the UI column into the chosen aspect (16:9 default), centered
    // with letterbox bars — never scaled/zoomed. Fill = whole screen.
    private fun applyScreenSize() {
        // Use the measured window size when available; displayMetrics can
        // report portrait/zero values before layout on some devices, which
        // previously could shrink/center the whole UI column.
        val dm = resources.displayMetrics
        val sw = if (::root.isInitialized && root.width > 0) root.width else dm.widthPixels
        val sh = if (::root.isInitialized && root.height > 0) root.height else dm.heightPixels
        if (sw <= 0 || sh <= 0) {
            columnView.layoutParams = FrameLayout.LayoutParams(-1, -1)
            contentWidthPx = dm.widthPixels
            return
        }
        val ratio = when (Prefs.screenSize(this)) {
            1 -> 16f / 10f
            2 -> 4f / 3f
            3 -> null
            else -> 16f / 9f
        }
        val screenRatio = sw.toFloat() / sh.toFloat()
        if (ratio == null || kotlin.math.abs(screenRatio - ratio) < 0.02f) {
            // Fill, or chosen aspect matches the panel (16:9 on G Cloud):
            // plain full-screen, header pinned to the top.
            contentWidthPx = sw
            columnView.layoutParams = FrameLayout.LayoutParams(-1, -1)
        } else {
            var cw = sw; var ch = (sw / ratio).toInt()
            if (ch > sh) { ch = sh; cw = (sh * ratio).toInt() }
            // Defensive floor: never let the UI column collapse.
            cw = cw.coerceAtLeast(sw / 2); ch = ch.coerceAtLeast(sh / 2)
            contentWidthPx = cw
            columnView.layoutParams = FrameLayout.LayoutParams(cw, ch).apply {
                gravity = Gravity.CENTER
            }
        }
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
        applyScreenSize()
        // Re-apply once the window is measured (first resume can run pre-layout).
        root.post { applyScreenSize() }
        // v1.4 home layout: Showcase gets wider side margins so more
        // wallpaper shows around the tiles.
        val sidePad = when (Prefs.homeLayout(this)) { 2 -> dp(64); 1 -> dp(28); else -> dp(36) }
        columnView.setPadding(sidePad, dp(20), sidePad, dp(16))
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
        // Series X hero: most recent (else favorite/cloud/first app),
        // large wide tile + next two entries beside it.
        val heroPool = (recent + favorites + cloud + apps).distinctBy { it.key }
        if (heroPool.isNotEmpty()) addHero(heroPool.take(3))
        if (favorites.isNotEmpty()) addSection("★ Favorites", favorites)
        if (recent.isNotEmpty()) addSection("Recently Played", recent)
        if (cloud.isNotEmpty()) addSection("Cloud Gaming", cloud)
        if (apps.isNotEmpty()) addSection("All Apps", apps)
        if (rows.isEmpty()) addSection("Cloud Gaming", fallbackCloud())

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
        settingsSelected = false
        applySelection()
        scrollContent.post { scrollSelectionIntoView() }
    }

    private fun addHero(items: List<Entry>) {
        val layout = Prefs.homeLayout(this)
        val sidePad = when (layout) { 2 -> dp(64); 1 -> dp(28); else -> dp(36) }
        val avail = (if (contentWidthPx > 0) contentWidthPx
            else resources.displayMetrics.widthPixels) - sidePad * 2
        val spacing = when (layout) { 2 -> dp(22); 1 -> dp(10); else -> dp(14) }
        val heroH = when (layout) { 2 -> dp(300); 1 -> dp(195); else -> dp(235) }
        val heroW = (avail * 0.52f).toInt()
        val sideW = ((avail - heroW - spacing * 2) / 2).coerceAtLeast(dp(90))
        val rowLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            // Showcase: big breathing room around the hero so the
            // wallpaper is the star; Compact squeezes it down.
            setPadding(0, when (layout) { 2 -> dp(44); 1 -> dp(4); else -> dp(10) },
                0, if (layout == 2) dp(40) else spacing)
        }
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

    private fun makeHeroTile(e: Entry): View {
        val accent = Prefs.accent(this)
        val corner = dp(10).toFloat()
        val cover = coverFile(e.key)
        val hasCover = LibraryPrefs.hasCover(this, e.key) && cover.exists()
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
            elevation = dp(2).toFloat()
            setOnClickListener { v -> selectByView(v); launch(e) }
            setOnLongClickListener { v -> selectByView(v); tileMenu(e); true }
        }
        if (hasCover) {
            val bmp = BitmapFactory.decodeFile(cover.absolutePath)
            if (bmp != null) tile.addView(ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(-1, -1)
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = when (Prefs.homeLayout(this@MainActivity)) {
                    2 -> 0.85f; 1 -> 0.94f; else -> 1f }
                setImageBitmap(bmp)
            })
        } else if (e.icon != null) {
            tile.addView(ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(-1, -1).apply {
                    setMargins(dp(16), dp(16), dp(16), dp(72))
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(e.icon)
            })
        }
        tile.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0x99000000.toInt()))
            layoutParams = FrameLayout.LayoutParams(-1, dp(110)).apply {
                gravity = Gravity.BOTTOM
            }
        })
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), 0, dp(18), dp(14))
            layoutParams = FrameLayout.LayoutParams(-1, -2).apply {
                gravity = Gravity.BOTTOM
            }
        }
        labels.addView(TextView(this).apply {
            text = "Jump back in"; textSize = 13f
            setTextColor(accent)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.1f
        })
        labels.addView(TextView(this).apply {
            text = e.label; textSize = 30f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            maxLines = 1
            setShadowLayer(8f, 0f, 2f, Color.BLACK)
        })
        tile.addView(labels)
        if (e.cloud) tile.addView(badge("CLOUD", accent, Gravity.TOP or Gravity.START))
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
            text = name; textSize = if (layout == 1) 15f else 17f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.08f
            setPadding(dp(2), if (layout == 1) dp(10) else dp(16), 0, dp(10))
        })
        // Compact packs one extra column; Showcase keeps columns but
        // smaller tiles + wider gaps so fewer rows fill the screen.
        val cols = if (layout == 1) minOf(10, Prefs.columns(this) + 1)
            else Prefs.columns(this)
        val spacing = when (layout) { 2 -> dp(24); 1 -> dp(10); else -> dp(14) }
        val sidePad = when (layout) { 2 -> dp(64); 1 -> dp(28); else -> dp(36) }
        val avail = (if (contentWidthPx > 0) contentWidthPx
            else resources.displayMetrics.widthPixels) - sidePad * 2
        // Cap tile width so low column counts can't make giant zoomed tiles
        val tileCap = when (layout) { 2 -> dp(155); 1 -> dp(150); else -> dp(200) }
        val tileW = minOf((avail - spacing * (cols - 1)) / cols, tileCap)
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
        val apps = resolved
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in hidden }
            .map {
                val pkg = it.activityInfo.packageName
                val installed = try { pm.getPackageInfo(pkg, 0).firstInstallTime }
                    catch (e: Exception) { 0L }
                Entry(it.loadLabel(pm).toString(), pkg, null, it.loadIcon(pm), installed)
            }
        val sorted = when (Prefs.sort(this)) {
            1 -> apps.sortedByDescending { it.label.lowercase() }
            2 -> apps.sortedByDescending { it.installTime }
            else -> apps.sortedBy { it.label.lowercase() }
        }
        val cloud = if (!Prefs.showCloud(this)) emptyList() else listOf(
            Entry("Xbox Cloud Gaming", "com.microsoft.xboxone.smartglass",
                "https://www.xbox.com/play", null, cloud = true),
            Entry("GeForce NOW", "com.nvidia.geforcenow",
                "https://play.geforcenow.com", null, cloud = true),
            Entry("Steam Link", "com.valvesoftware.steamlink",
                "https://store.steampowered.com/steamlink", null, cloud = true)
        )
        return cloud to sorted
    }

    private fun coverFile(key: String): File {
        val dir = File(filesDir, "covers").apply { mkdirs() }
        return File(dir, key.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".img")
    }

    private fun launch(e: Entry) {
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
            "🖼 Set custom cover art"
        )
        if (hasCover) options.add("↩ Reset cover to icon")
        options.add("▶ Launch")
        options.add("⚙ Launcher Settings")
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(e.label)
            .setItems(options.toTypedArray()) { _, which ->
                when (options[which]) {
                    "★ Unpin from Favorites", "☆ Pin to Favorites" -> togglePin(e)
                    "🖼 Set custom cover art" -> pickCover(e)
                    "↩ Reset cover to icon" -> {
                        coverFile(e.key).delete()
                        LibraryPrefs.setCover(this, e.key, false)
                        lastFocusKey = e.key; refresh()
                    }
                    "▶ Launch" -> launch(e)
                    else -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }
            .setOnDismissListener { restoreFocusSoon() }
            .show()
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
        settingsBtn.setBackgroundColor(
            if (settingsSelected) Prefs.accent(this) else 0x33FFFFFF)
    }

    private fun applySelection() {
        val accent = Prefs.accent(this)
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, ref ->
                ref.view.foreground = coverBorder(
                    accent, !settingsSelected && r == focusRow && c == focusCol)
            }
        }
        updateSettingsButton()
    }

    private fun scrollSelectionIntoView() {
        if (settingsSelected || rows.isEmpty()) return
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
        settingsSelected = false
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
            if (dr > 0 && rows.isNotEmpty())
                selectTile(0, focusCol.coerceAtMost(rows[0].lastIndex))
            return
        }
        if (rows.isEmpty()) return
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
                if (focusRow == 0) {
                    settingsSelected = true; applySelection()
                    scroll.smoothScrollTo(0, 0); return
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
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                if (settingsSelected) settingsBtn.performClick()
                else focusedEntry()?.let { launch(it) }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (!settingsSelected) focusedEntry()?.let { togglePin(it) }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (!settingsSelected) focusedEntry()?.let { tileMenu(it) }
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
        val corner = dp(10).toFloat()
        val cover = coverFile(e.key)
        val hasCover = LibraryPrefs.hasCover(this, e.key) && cover.exists()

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
            elevation = dp(2).toFloat()
            setOnClickListener { v -> selectByView(v); launch(e) }
            setOnLongClickListener { v -> selectByView(v); tileMenu(e); true }
        }

        if (hasCover) {
            val bmp = BitmapFactory.decodeFile(cover.absolutePath)
            if (bmp != null) tile.addView(ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(-1, -1)
                scaleType = ImageView.ScaleType.CENTER_CROP
                alpha = when (Prefs.homeLayout(this@MainActivity)) {
                    2 -> 0.85f; 1 -> 0.94f; else -> 1f }
                setImageBitmap(bmp)
            })
        } else {
            tile.addView(TextView(this).apply {
                text = e.label.trim().firstOrNull()?.uppercase() ?: "?"
                textSize = when (sizeIdx) { 0 -> 72f; 2 -> 120f; else -> 96f }
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(0x2EFFFFFF); gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(-1, -1)
                setPadding(0, 0, 0, dp(36))
            })
            if (e.icon != null) {
                tile.addView(ImageView(this).apply {
                    layoutParams = FrameLayout.LayoutParams(-1, -1).apply {
                        setMargins(dp(10), dp(12), dp(10), dp(44))
                    }
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(e.icon)
                })
            } else {
                tile.addView(TextView(this).apply {
                    text = when {
                        e.label.startsWith("Xbox") -> "X"
                        e.label.startsWith("GeForce") -> "G"
                        e.label.startsWith("Steam") -> "S"
                        else -> e.label.trim().firstOrNull()?.uppercase() ?: "☁"
                    }
                    textSize = when (sizeIdx) { 0 -> 64f; 2 -> 104f; else -> 84f }
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    setShadowLayer(12f, 0f, 4f, 0xAA000000.toInt())
                    layoutParams = FrameLayout.LayoutParams(-1, -1)
                    setPadding(0, 0, 0, dp(40))
                })
            }
        }
        if (e.cloud) tile.addView(badge("CLOUD", accent, Gravity.TOP or Gravity.START))
        if (LibraryPrefs.isFavorite(this, e.key))
            tile.addView(badge("★", accent, Gravity.TOP or Gravity.END))

        tile.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0x00000000, 0x66000000, 0xE6000000.toInt()))
            layoutParams = FrameLayout.LayoutParams(-1, dp(84)).apply {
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
            setPadding(dp(10), 0, dp(10), dp(8))
            layoutParams = FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.BOTTOM }
        })
        return tile
    }

    private fun badge(text: String, accent: Int, grav: Int): TextView =
        TextView(this).apply {
            this.text = text; textSize = 10f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.2f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(4).toFloat(); setColor(accent)
            }
            layoutParams = FrameLayout.LayoutParams(-2, -2).apply {
                gravity = grav; setMargins(dp(8), dp(8), dp(8), 0)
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
                    Color.HSVToColor(floatArrayOf(hue, 0.65f, 0.42f)),
                    Color.HSVToColor(floatArrayOf((hue + 40f) % 360f, 0.8f, 0.10f)))
            }
        }
        // Compact/Showcase: translucent tile backs so wallpaper shows through.
        val alpha = when (Prefs.homeLayout(this)) { 2 -> 175; 1 -> 225; else -> 255 }
        val tinted = IntArray(colors.size) { i ->
            (alpha shl 24) or (colors[i] and 0x00FFFFFF)
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, tinted).apply {
            shape = GradientDrawable.RECTANGLE; cornerRadius = dp(10).toFloat()
        }
    }

    private fun coverBorder(accent: Int, selected: Boolean): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(0x00000000)
            if (selected) setStroke(dp(4), accent)
            else setStroke(dp(1), 0x44FFFFFF)
        }

    companion object { private const val REQ_COVER = 42 }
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
