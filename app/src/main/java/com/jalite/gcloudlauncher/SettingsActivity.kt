package com.jalite.gcloudlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : Activity() {

    private lateinit var container: LinearLayout
    private val pickCode = 42
    private val pickMusicCode = 43

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val scroll = ScrollView(this).apply { setBackgroundColor(0xFF0A0A0A.toInt()) }
        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(40), dp(24), dp(40), dp(40))
        }
        scroll.addView(container)
        setContentView(scroll)
        rebuild()
    }

    private fun header(text: String) {
        container.addView(TextView(this).apply {
            this.text = text
            textSize = 22f
            setTextColor(Prefs.accent(this@SettingsActivity))
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setPadding(0, dp(22), 0, dp(8))
        })
    }

    private fun rowButton(label: String, onClick: () -> Unit) {
        container.addView(Button(this).apply {
            text = label
            isFocusable = true
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFF1E1E1E.toInt())
            layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener { onClick() }
        })
    }

    private fun slider(label: String, value: Int, max: Int, onChange: (Int) -> Unit) {
        container.addView(TextView(this).apply {
            text = "$label: $value%"
            textSize = 16f; setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, 0)
        })
        container.addView(SeekBar(this).apply {
            this.max = max
            progress = value
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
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
        container.removeAllViews()
        container.addView(TextView(this).apply {
            text = "JALITE LAUNCHER SETTINGS"
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = 0.12f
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
        container.addView(TextView(this).apply {
            text = "Normal = Series X home. Compact = smaller tiles, extra column. " +
                "Showcase = smaller translucent tiles, no section labels, big hero " +
                "spacing — maximum wallpaper visible. D-pad works the same in all three."
            textSize = 14f; setTextColor(0xFFBBBBBB.toInt())
            setPadding(0, 0, 0, dp(8))
        })
        rowButton("Screen size: ${Prefs.SCREEN_SIZES[Prefs.screenSize(this)]}   (tap to change)") {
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
            Prefs.setWallpaperType(this,
                (Prefs.wallpaperType(this) + 1) % Prefs.WALLPAPER_TYPES.size)
            rebuild()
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
                container.addView(TextView(this).apply {
                    text = "Animates your custom/downloaded wallpaper image " +
                        "(or the built-in gradient if none is set)."
                    textSize = 14f; setTextColor(0xFFBBBBBB.toInt())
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
            if (Prefs.wallpaperType(this) == 1) Prefs.setWallpaperType(this, 0)
            rebuild()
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
        container.addView(TextView(this).apply {
            text = "Wallpaper dim: ${Prefs.dim(this@SettingsActivity)}%"
            textSize = 16f; setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, 0)
        })
        container.addView(SeekBar(this).apply {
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
                Toast.makeText(this, "${preset.name} theme applied", Toast.LENGTH_SHORT).show()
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
        container.addView(TextView(this).apply {
            text = "Music volume: ${MusicPrefs.volume(this@SettingsActivity)}%"
            textSize = 16f; setTextColor(Color.WHITE)
            setPadding(0, dp(8), 0, 0)
        })
        container.addView(SeekBar(this).apply {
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
        container.addView(TextView(this).apply {
            text = "These filters sharpen/color THIS launcher's wallpaper and tiles. " +
                "Android does not let a launcher apply FSR upscaling inside other " +
                "apps or games (that needs root). For games, turn on FSR / " +
                "upscaling inside the game or in Xbox Cloud, GeForce NOW, or " +
                "Steam Link settings."
            textSize = 14f; setTextColor(0xFFBBBBBB.toInt())
            setPadding(0, 0, 0, dp(8))
        })
        rowButton("Filter: ${FilterPrefs.NAMES[FilterPrefs.filter(this)]}   (tap to change)") {
            FilterPrefs.setFilter(this, (FilterPrefs.filter(this) + 1) % FilterPrefs.NAMES.size)
            rebuild()
        }
        container.addView(TextView(this).apply {
            text = "FSR-style sharpening: ${FilterPrefs.sharpen(this@SettingsActivity)}%"
            textSize = 16f; setTextColor(Color.WHITE); setPadding(0, dp(8), 0, 0)
        })
        container.addView(SeekBar(this).apply {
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

        header("Hidden apps (uncheck to show on home screen)")
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        val hidden = Prefs.hidden(this)
        for (app in apps) {
            val pkg = app.activityInfo.packageName
            container.addView(CheckBox(this).apply {
                text = "Hide ${app.loadLabel(pm)}"
                textSize = 16f
                setTextColor(Color.WHITE)
                isFocusable = true
                isChecked = pkg in hidden
                layoutParams = LinearLayout.LayoutParams(-1, dp(46))
                setOnCheckedChangeListener { _, checked ->
                    val h = Prefs.hidden(this@SettingsActivity)
                    if (checked) h.add(pkg) else h.remove(pkg)
                    Prefs.setHidden(this@SettingsActivity, h)
                }
            })
        }

        header("Updates")
        rowButton("Check for updates") { checkForUpdates() }

        header("Done")
        rowButton("Back to home screen") { finish() }
        container.post {
            (container.getChildAt(1) as? View)?.requestFocus()
        }
    }

    // Official Xbox wallpapers page in the browser. No scraping / fake
    // catalog: Joseph picks an image there, then either downloads the file
    // and uses the photo picker, or copies the image link and uses
    // "Download wallpaper from URL" below.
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
                    if (Prefs.wallpaperType(this) == 1)
                        Prefs.setWallpaperType(this, 0)
                    Toast.makeText(this,
                        "Wallpaper downloaded and set", Toast.LENGTH_LONG).show()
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

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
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
                if (Prefs.wallpaperType(this) == 1) Prefs.setWallpaperType(this, 0)
                Toast.makeText(this, "Wallpaper set", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Couldn't load that image", Toast.LENGTH_SHORT).show()
            }
            rebuild()
        }
    }
}
