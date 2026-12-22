package com.jalite.gcloudlauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.media.MediaPlayer
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class Entry(
    val label: String,
    val pkg: String?,          // null = web shortcut
    val url: String?,
    val icon: Drawable?,
    val installTime: Long = 0L,
    val cloud: Boolean = false
)

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    lateinit var wallpaperView: ImageView
    private lateinit var dimView: View
    lateinit var scanlineView: View
    lateinit var columnView: LinearLayout
    private lateinit var grid: GridView
    private lateinit var clock: TextView
    private var entries: List<Entry> = emptyList()
    private val timer = Timer()
    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        startMusic()
    }

    override fun onPause() {
        super.onPause()
        player?.let { if (it.isPlaying) it.pause() }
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
            player?.apply {
                isLooping = true
                setVolume(vol, vol)
                start()
            }
        } catch (e: Exception) { /* music is optional; never crash home */ }
    }

    private fun stopMusic() {
        try { player?.stop() } catch (e: Exception) {}
        player?.release(); player = null
    }

    override fun onDestroy() {
        stopMusic()
        timer.cancel()
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        root = FrameLayout(this)
        wallpaperView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        dimView = View(this).apply { layoutParams = FrameLayout.LayoutParams(-1, -1) }
        scanlineView = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            visibility = View.GONE
        }
        root.addView(wallpaperView)
        root.addView(dimView)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            setPadding(dp(36), dp(20), dp(36), dp(16))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "JALITE"
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.18f
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        clock = TextView(this).apply {
            textSize = 20f
            setTextColor(0xFFCCCCCC.toInt())
            gravity = Gravity.END
        }
        val settingsBtn = Button(this).apply {
            text = "⚙  Settings"
            isFocusable = true
            setTextColor(Color.WHITE)
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        header.addView(title)
        header.addView(clock)
        header.addView(settingsBtn)
        column.addView(header)

        grid = GridView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            horizontalSpacing = dp(14)
            verticalSpacing = dp(14)
            setPadding(0, dp(18), 0, 0)
            clipToPadding = false
            clipChildren = false
            isFocusable = true
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        column.addView(grid)

        val hint = TextView(this).apply {
            text = "D-pad / stick to move  •  A to launch  •  Menu or Y for Settings"
            textSize = 13f
            setTextColor(0xFF999999.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        column.addView(hint)
        columnView = column
        root.addView(column)
        root.addView(scanlineView)
        setContentView(root)

        timer.scheduleAtFixedRate(object : TimerTask() {
            override fun run() {
                runOnUiThread {
                    clock.text = SimpleDateFormat("EEE MMM d   h:mm a", Locale.US).format(Date())
                }
            }
        }, 0, 10_000)
    }

    private fun refresh() {
        // Wallpaper
        val custom = File(filesDir, "wallpaper.img")
        if (Prefs.useCustomWallpaper(this) && custom.exists()) {
            val bmp = BitmapFactory.decodeFile(custom.absolutePath)
            if (bmp != null) {
                wallpaperView.setImageDrawable(BitmapDrawable(resources, bmp))
            } else {
                wallpaperView.setImageDrawable(Prefs.wallpaperDrawable(this))
            }
        } else {
            wallpaperView.setImageDrawable(Prefs.wallpaperDrawable(this))
        }
        dimView.setBackgroundColor(Prefs.dimColor(this))
        applyFilter()

        entries = loadEntries()
        grid.numColumns = Prefs.columns(this)
        grid.adapter = TileAdapter()
        grid.setOnItemClickListener { _, _, pos, _ -> launch(entries[pos]) }
        grid.post { if (entries.isNotEmpty()) grid.setSelection(0) }
    }

    private fun loadEntries(): List<Entry> {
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
                val installed = try {
                    pm.getPackageInfo(pkg, 0).firstInstallTime
                } catch (e: Exception) { 0L }
                Entry(
                    label = it.loadLabel(pm).toString(),
                    pkg = pkg, url = null,
                    icon = it.loadIcon(pm),
                    installTime = installed
                )
            }
        val sorted = when (Prefs.sort(this)) {
            1 -> apps.sortedByDescending { it.label.lowercase() }
            2 -> apps.sortedByDescending { it.installTime }
            else -> apps.sortedBy { it.label.lowercase() }
        }
        if (!Prefs.showCloud(this)) return sorted
        val cloud = listOf(
            Entry("Xbox Cloud Gaming", "com.microsoft.xboxone.smartglass",
                "https://www.xbox.com/play", null, cloud = true),
            Entry("GeForce NOW", "com.nvidia.geforcenow",
                "https://play.geforcenow.com", null, cloud = true),
            Entry("Steam Link", "com.valvesoftware.steamlink",
                "https://store.steampowered.com/steamlink", null, cloud = true)
        )
        return cloud + sorted
    }

    private fun launch(e: Entry) {
        player?.let { if (it.isPlaying) it.pause() }
        try {
            val launchIntent = e.pkg?.let { packageManager.getLaunchIntentForPackage(it) }
            when {
                launchIntent != null -> startActivity(launchIntent)
                e.url != null -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.url)))
                else -> toast("${e.label} isn't installed")
            }
        } catch (ex: Exception) {
            toast("Couldn't launch ${e.label}")
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_START -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                return true
            }
            KeyEvent.KEYCODE_BACK -> return true // home launcher: swallow back
        }
        return super.onKeyDown(keyCode, event)
    }

    // Portrait game-cover tile: height is locked to ~2:3 of its width
    // (tile-size setting scales the ratio slightly: S 1.35, M 1.5, L 1.65).
    inner class CoverTile(ctx: android.content.Context) : FrameLayout(ctx) {
        var aspect = 1.5f
        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val w = MeasureSpec.getSize(widthSpec)
            if (w > 0) {
                val h = (w * aspect).toInt()
                super.onMeasure(widthSpec,
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
            } else super.onMeasure(widthSpec, heightSpec)
        }
    }

    inner class TileAdapter : BaseAdapter() {
        override fun getCount() = entries.size
        override fun getItem(pos: Int) = entries[pos]
        override fun getItemId(pos: Int) = pos.toLong()

        override fun getView(pos: Int, convertView: View?, parent: ViewGroup?): View {
            val e = entries[pos]
            val accent = Prefs.accent(this@MainActivity)
            val sizeIdx = Prefs.tileSize(this@MainActivity)
            val corner = dp(10).toFloat()

            val tile = CoverTile(this@MainActivity).apply {
                aspect = when (sizeIdx) { 0 -> 1.35f; 2 -> 1.65f; else -> 1.5f }
                isFocusable = true
                isClickable = true
                layoutParams = AbsListView.LayoutParams(-1, -2)
                background = coverBackground(e)
                foreground = coverBorder(accent, e.cloud)
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, o: Outline) {
                        o.setRoundRect(0, 0, v.width, v.height, corner)
                    }
                }
                clipToOutline = true
                elevation = dp(4).toFloat()
                setOnClickListener { launch(e) }
                setOnFocusChangeListener { v, hasFocus ->
                    val sc = if (hasFocus) 1.05f else 1.0f
                    v.animate().scaleX(sc).scaleY(sc).setDuration(120).start()
                    v.elevation = if (hasFocus) dp(10).toFloat() else dp(4).toFloat()
                    if (hasFocus) v.bringToFront()
                }
            }

            // Watermark initial behind the art, cover-style
            val initial = TextView(this@MainActivity).apply {
                text = e.label.trim().firstOrNull()?.uppercase() ?: "?"
                textSize = when (sizeIdx) { 0 -> 72f; 2 -> 120f; else -> 96f }
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(0x2EFFFFFF)
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(-1, -1)
                setPadding(0, 0, 0, dp(36))
            }
            tile.addView(initial)

            if (e.icon != null) {
                // App icon as the cover art, filling most of the card
                val art = ImageView(this@MainActivity).apply {
                    layoutParams = FrameLayout.LayoutParams(-1, -1).apply {
                        setMargins(dp(10), dp(12), dp(10), dp(44))
                    }
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(e.icon)
                }
                tile.addView(art)
            } else {
                // Cloud cover: big branded monogram
                val mono = TextView(this@MainActivity).apply {
                    text = when {
                        e.label.startsWith("Xbox") -> "X"
                        e.label.startsWith("GeForce") -> "G"
                        e.label.startsWith("Steam") -> "S"
                        else -> e.label.trim().firstOrNull()?.uppercase() ?: "☁"
                    }
                    textSize = when (sizeIdx) { 0 -> 64f; 2 -> 104f; else -> 84f }
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setShadowLayer(12f, 0f, 4f, 0xAA000000.toInt())
                    layoutParams = FrameLayout.LayoutParams(-1, -1)
                    setPadding(0, 0, 0, dp(40))
                }
                tile.addView(mono)
                val badge = TextView(this@MainActivity).apply {
                    text = "CLOUD"
                    textSize = 10f
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    letterSpacing = 0.2f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(4).toFloat()
                        setColor(accent)
                    }
                    layoutParams = FrameLayout.LayoutParams(-2, -2).apply {
                        gravity = Gravity.TOP or Gravity.START
                        setMargins(dp(8), dp(8), 0, 0)
                    }
                }
                tile.addView(badge)
            }

            // Bottom title scrim (transparent -> black)
            val scrim = View(this@MainActivity).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(0x00000000, 0x66000000, 0xE6000000.toInt()))
                layoutParams = FrameLayout.LayoutParams(-1, dp(84)).apply {
                    gravity = Gravity.BOTTOM
                }
            }
            tile.addView(scrim)

            val label = TextView(this@MainActivity).apply {
                text = e.label
                textSize = when (sizeIdx) { 0 -> 13f; 2 -> 17f; else -> 15f }
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                maxLines = 2
                gravity = Gravity.START or Gravity.BOTTOM
                setTextColor(Color.WHITE)
                setShadowLayer(6f, 0f, 2f, Color.BLACK)
                setPadding(dp(10), 0, dp(10), dp(8))
                layoutParams = FrameLayout.LayoutParams(-1, -2).apply {
                    gravity = Gravity.BOTTOM
                }
            }
            tile.addView(label)
            return tile
        }

        // Cover-art backdrop: branded gradients for cloud, a stable
        // per-app hue gradient for installed apps.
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
                        Color.HSVToColor(floatArrayOf((hue + 40f) % 360f, 0.8f, 0.10f))
                    )
                }
            }
            return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
            }
        }

        // Border / focus ring drawn as foreground so art stays full-bleed
        private fun coverBorder(accent: Int, cloud: Boolean): StateListDrawable {
            fun ring(strokeW: Int, stroke: Int, fill: Int = 0x00000000) =
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(fill)
                    if (strokeW > 0) setStroke(dp(strokeW), stroke)
                }
            return StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed),
                    ring(3, Color.WHITE, 0x33000000))
                addState(intArrayOf(android.R.attr.state_focused), ring(3, accent))
                addState(intArrayOf(), ring(1, 0x44FFFFFF))
            }
        }
    }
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
    if (Build.VERSION.SDK_INT >= 31 && f != 0) {
        val effect = RenderEffect.createColorFilterEffect(colorFilter)
        wallpaperView.setRenderEffect(effect)
        columnView.setRenderEffect(effect)
        wallpaperView.colorFilter = null
    } else {
        if (Build.VERSION.SDK_INT >= 31) {
            wallpaperView.setRenderEffect(null)
            columnView.setRenderEffect(null)
        }
        wallpaperView.colorFilter = if (f == 0) null else colorFilter
    }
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
    // Launcher render scale (UI/wallpaper scale, 80-120%)
    val scale = FilterPrefs.renderScale(this) / 100f
    columnView.scaleX = scale
    columnView.scaleY = scale
}
