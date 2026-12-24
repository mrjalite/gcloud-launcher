package com.jalite.gcloudlauncher

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// v1.6 shared profile UI: change-picture menu, avatar library picker,
// gamertag editor. Used by the home header (tap avatar) and Settings.
object ProfileUi {

    private fun dp(a: Activity, v: Int) =
        (v * a.resources.displayMetrics.density).toInt()

    fun showChangePicture(a: Activity, onUpload: () -> Unit, onChanged: () -> Unit) {
        val options = arrayOf(
            "Upload photo…",
            "Choose avatar from library…",
            "Edit gamertag…",
            "Reset to J"
        )
        AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("${ProfilePrefs.gamertag(a)} — profile picture")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> onUpload()
                    1 -> showAvatarPicker(a, onChanged)
                    2 -> showGamertagEditor(a, onChanged)
                    3 -> {
                        ProfilePrefs.resetToJ(a)
                        Toast.makeText(a, "Profile picture reset to J",
                            Toast.LENGTH_SHORT).show()
                        onChanged()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun showGamertagEditor(a: Activity, onChanged: () -> Unit) {
        val input = EditText(a).apply {
            setText(ProfilePrefs.gamertag(a))
            setSelection(text.length)
            setTextColor(Color.WHITE)
            hint = "Gamertag"
            setHintTextColor(0xFF888888.toInt())
            isFocusable = true
            setSingleLine(true)
        }
        AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Edit gamertag")
            .setMessage("Shown next to your profile picture on the home screen.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                ProfilePrefs.setGamertag(a, input.text.toString())
                Toast.makeText(a, "Gamertag: ${ProfilePrefs.gamertag(a)}",
                    Toast.LENGTH_SHORT).show()
                onChanged()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // Avatar library picker: category sections, grid of circular avatars.
    // Cells are focusable so D-pad moves through them; A/tap selects.
    fun showAvatarPicker(a: Activity, onChanged: () -> Unit) {
        val density = a.resources.displayMetrics.density
        val cellDp = 104
        val cols = 5
        val content = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(a, 18), dp(a, 8), dp(a, 18), dp(a, 18))
        }
        var dialog: AlertDialog? = null
        var firstCell: View? = null
        var selectedCell: View? = null
        val currentId = if (ProfilePrefs.pictureType(a) == 1)
            ProfilePrefs.avatarId(a) else ""

        fun cellBackground(focused: Boolean, selected: Boolean) =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * density
                setColor(if (focused) 0x33FFFFFF else 0x00000000)
                when {
                    focused -> setStroke(dp(a, 3), Prefs.accent(a))
                    selected -> setStroke(dp(a, 2), 0xFF52B043.toInt())
                    else -> setStroke(dp(a, 1), 0x33FFFFFF)
                }
            }

        for (category in AvatarLibrary.categories()) {
            content.addView(TextView(a).apply {
                text = category
                textSize = 17f
                setTextColor(Prefs.accent(a))
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setPadding(dp(a, 4), dp(a, 14), 0, dp(a, 6))
            })
            val defs = AvatarLibrary.ALL.filter { it.category == category }
            var row: LinearLayout? = null
            defs.forEachIndexed { i, def ->
                if (i % cols == 0) {
                    row = LinearLayout(a).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(-1, -2)
                    }
                    content.addView(row)
                }
                val selected = def.id == currentId
                val cell = LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    isFocusable = true
                    isFocusableInTouchMode = false
                    isClickable = true
                    setPadding(dp(a, 6), dp(a, 8), dp(a, 6), dp(a, 6))
                    layoutParams = LinearLayout.LayoutParams(
                        dp(a, cellDp), -2).apply {
                        rightMargin = dp(a, 8); bottomMargin = dp(a, 8)
                    }
                    background = cellBackground(false, selected)
                    setOnFocusChangeListener { v, hasFocus ->
                        v.background = cellBackground(hasFocus, selected)
                    }
                    setOnClickListener {
                        ProfilePrefs.setLibraryAvatar(a, def.id)
                        Toast.makeText(a, "Avatar set: ${def.name}",
                            Toast.LENGTH_SHORT).show()
                        dialog?.dismiss()
                        onChanged()
                    }
                }
                cell.addView(ImageView(a).apply {
                    setImageBitmap(AvatarLibrary.render(def, dp(a, 72)))
                    layoutParams = LinearLayout.LayoutParams(dp(a, 72), dp(a, 72))
                    contentDescription = def.name
                })
                cell.addView(TextView(a).apply {
                    text = def.name + if (selected) "  ✓" else ""
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    maxLines = 2
                    setPadding(0, dp(a, 4), 0, 0)
                })
                row?.addView(cell)
                if (firstCell == null) firstCell = cell
                if (selected) selectedCell = cell
            }
        }

        val scroll = ScrollView(a).apply { addView(content) }
        dialog = AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Choose avatar (${AvatarLibrary.ALL.size} built in)")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        // D-pad starts on the current avatar if one is set, else the first.
        (selectedCell ?: firstCell)?.post {
            (selectedCell ?: firstCell)?.requestFocus()
        }
    }
}
