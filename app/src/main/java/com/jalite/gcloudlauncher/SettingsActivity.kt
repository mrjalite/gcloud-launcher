package com.jalite.gcloudlauncher

import android.app.Activity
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
        rowButton("Grid columns: ${Prefs.columns(this)}   (tap to change)") {
            val next = if (Prefs.columns(this) >= 10) 3 else Prefs.columns(this) + 1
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
        val wallName = if (Prefs.useCustomWallpaper(this)) "Custom photo"
            else Prefs.WALLPAPERS[Prefs.wallpaperIdx(this).coerceIn(0, Prefs.WALLPAPERS.lastIndex)].first
        rowButton("Wallpaper: $wallName   (tap for next built-in)") {
            val next = (Prefs.wallpaperIdx(this) + 1) % Prefs.WALLPAPERS.size
            Prefs.setWallpaperIdx(this, next); rebuild()
        }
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
        container.addView(TextView(this).apply {
            text = "Launcher render scale: ${FilterPrefs.renderScale(this@SettingsActivity)}%"
            textSize = 16f; setTextColor(Color.WHITE); setPadding(0, dp(8), 0, 0)
        })
        container.addView(SeekBar(this).apply {
            max = 40; progress = FilterPrefs.renderScale(this@SettingsActivity) - 80
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) FilterPrefs.setRenderScale(this@SettingsActivity, p + 80)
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

        header("Done")
        rowButton("Back to home screen") { finish() }
        container.post {
            (container.getChildAt(1) as? View)?.requestFocus()
        }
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
                Toast.makeText(this, "Wallpaper set", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Couldn't load that image", Toast.LENGTH_SHORT).show()
            }
            rebuild()
        }
    }
}
