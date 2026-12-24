package com.jalite.gcloudlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// --- v1.6 profile: gamertag + profile picture ---
// Picture source: 0 = "J" monogram (default), 1 = built-in avatar library,
// 2 = uploaded photo (center-cropped square saved in internal storage).
object ProfilePrefs {
    private fun sp(c: Context) =
        c.getSharedPreferences("jalite_launcher", Context.MODE_PRIVATE)

    fun gamertag(c: Context): String =
        (sp(c).getString("gamertag", "Jalite") ?: "Jalite").ifBlank { "Jalite" }
    fun setGamertag(c: Context, v: String) =
        sp(c).edit().putString("gamertag", v.trim().take(24).ifBlank { "Jalite" }).apply()

    fun pictureType(c: Context) = sp(c).getInt("profile_type", 0).coerceIn(0, 2)
    fun avatarId(c: Context): String = sp(c).getString("profile_avatar", "") ?: ""

    fun setLibraryAvatar(c: Context, id: String) =
        sp(c).edit().putInt("profile_type", 1).putString("profile_avatar", id).apply()
    fun setPhoto(c: Context) = sp(c).edit().putInt("profile_type", 2).apply()
    fun resetToJ(c: Context) = sp(c).edit().putInt("profile_type", 0).apply()

    fun photoFile(c: Context) = File(c.filesDir, "profile.img")

    // Center-crop to a square, cap at 512px, save as PNG internally.
    fun savePhoto(c: Context, src: Bitmap): Boolean = try {
        val side = min(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        var square = Bitmap.createBitmap(src, x, y, side, side)
        if (side > 512) square = Bitmap.createScaledBitmap(square, 512, 512, true)
        FileOutputStream(photoFile(c)).use {
            square.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        setPhoto(c)
        true
    } catch (e: Exception) { false }

    fun loadPhoto(c: Context): Bitmap? = try {
        val f = photoFile(c)
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    } catch (e: Exception) { null }

    fun describe(c: Context): String = when (pictureType(c)) {
        1 -> AvatarLibrary.byId(avatarId(c))?.let { "${it.name} (${it.category})" }
            ?: "Avatar library"
        2 -> "Uploaded photo"
        else -> "J monogram"
    }
}

data class AvatarDef(
    val id: String, val name: String, val category: String,
    val bgTop: Int, val bgBottom: Int, val body: Int, val accent: Int,
    val kind: String
)

// Built-in avatar library: original creatures drawn with Canvas vector
// shapes at runtime — no image assets, nothing copyrighted.
object AvatarLibrary {
    val ALL: List<AvatarDef> = listOf(
        // Fantasy
        AvatarDef("dragon", "Dragon", "Fantasy",
            0xFF0B3D2E.toInt(), 0xFF06231A.toInt(), 0xFF2ECC71.toInt(), 0xFFF1C40F.toInt(), "dragon"),
        AvatarDef("wizard", "Wizard", "Fantasy",
            0xFF2C1B5E.toInt(), 0xFF150A33.toInt(), 0xFFF0C8A0.toInt(), 0xFF7B2CBF.toInt(), "wizard"),
        AvatarDef("elf", "Elf", "Fantasy",
            0xFF14532D.toInt(), 0xFF052E16.toInt(), 0xFFF5D0B0.toInt(), 0xFF52B043.toInt(), "elf"),
        AvatarDef("knight", "Knight", "Fantasy",
            0xFF334155.toInt(), 0xFF0F172A.toInt(), 0xFFC0C8D4.toInt(), 0xFFE81123.toInt(), "knight"),
        AvatarDef("phoenix", "Phoenix", "Fantasy",
            0xFF7C2D12.toInt(), 0xFF431407.toInt(), 0xFFF97316.toInt(), 0xFFFACC15.toInt(), "phoenix"),
        AvatarDef("unicorn", "Unicorn", "Fantasy",
            0xFF701A75.toInt(), 0xFF3B0764.toInt(), 0xFFFDF4FF.toInt(), 0xFFF472B6.toInt(), "unicorn"),
        AvatarDef("goblin", "Goblin", "Fantasy",
            0xFF3F6212.toInt(), 0xFF1A2E05.toInt(), 0xFF84CC16.toInt(), 0xFFF59E0B.toInt(), "goblin"),
        AvatarDef("fairy", "Fairy", "Fantasy",
            0xFF155E75.toInt(), 0xFF083344.toInt(), 0xFFFDE68A.toInt(), 0xFF67E8F9.toInt(), "fairy"),
        // Sci-Fi
        AvatarDef("robot", "Robot", "Sci-Fi",
            0xFF1E3A5F.toInt(), 0xFF0A1628.toInt(), 0xFF94A3B8.toInt(), 0xFF38BDF8.toInt(), "robot"),
        AvatarDef("alien", "Alien", "Sci-Fi",
            0xFF052E2B.toInt(), 0xFF02120F.toInt(), 0xFF4ADE80.toInt(), 0xFF0F172A.toInt(), "alien"),
        AvatarDef("astronaut", "Astronaut", "Sci-Fi",
            0xFF1E293B.toInt(), 0xFF020617.toInt(), 0xFFF8FAFC.toInt(), 0xFFF97316.toInt(), "astronaut"),
        AvatarDef("cyborg", "Cyborg", "Sci-Fi",
            0xFF3B0764.toInt(), 0xFF17032B.toInt(), 0xFFD8B4FE.toInt(), 0xFF22D3EE.toInt(), "cyborg"),
        AvatarDef("pilot", "Star Pilot", "Sci-Fi",
            0xFF7F1D1D.toInt(), 0xFF2A0A0A.toInt(), 0xFFF0C8A0.toInt(), 0xFFFACC15.toInt(), "pilot"),
        AvatarDef("robocat", "Android Cat", "Sci-Fi",
            0xFF312E81.toInt(), 0xFF14102E.toInt(), 0xFFA5B4FC.toInt(), 0xFFF472B6.toInt(), "robocat"),
        // Action / Adventure
        AvatarDef("ninja", "Ninja", "Action / Adventure",
            0xFF18181B.toInt(), 0xFF09090B.toInt(), 0xFF27272A.toInt(), 0xFFE81123.toInt(), "ninja"),
        AvatarDef("pirate", "Pirate", "Action / Adventure",
            0xFF451A03.toInt(), 0xFF1C0A02.toInt(), 0xFFF0C8A0.toInt(), 0xFFFACC15.toInt(), "pirate"),
        AvatarDef("hero", "Superhero", "Action / Adventure",
            0xFF1D4ED8.toInt(), 0xFF0A1F4D.toInt(), 0xFFF0C8A0.toInt(), 0xFFE81123.toInt(), "hero"),
        AvatarDef("explorer", "Explorer", "Action / Adventure",
            0xFF713F12.toInt(), 0xFF2E1A04.toInt(), 0xFFF0C8A0.toInt(), 0xFFA16207.toInt(), "explorer"),
        AvatarDef("viking", "Viking", "Action / Adventure",
            0xFF374151.toInt(), 0xFF111827.toInt(), 0xFFF0C8A0.toInt(), 0xFFB45309.toInt(), "viking"),
        AvatarDef("cowboy", "Cowboy", "Action / Adventure",
            0xFF9A3412.toInt(), 0xFF431407.toInt(), 0xFFF0C8A0.toInt(), 0xFF78350F.toInt(), "cowboy"),
        // Gaming
        AvatarDef("ghost", "Controller Ghost", "Gaming",
            0xFF107C10.toInt(), 0xFF052E05.toInt(), 0xFFF8FAFC.toInt(), 0xFF52B043.toInt(), "ghost"),
        AvatarDef("pixel", "Pixel Hero", "Gaming",
            0xFF0F766E.toInt(), 0xFF04211E.toInt(), 0xFFFACC15.toInt(), 0xFFE81123.toInt(), "pixel")
    )

    fun byId(id: String): AvatarDef? = ALL.firstOrNull { it.id == id }
    fun categories(): List<String> = ALL.map { it.category }.distinct()

    // Render one avatar as a circular bitmap of sizePx.
    fun render(def: AvatarDef, sizePx: Int): Bitmap {
        val s = sizePx.coerceAtLeast(48)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val u = s / 100f // unit: design on a 100x100 grid
        fun p(color: Int, style: Paint.Style = Paint.Style.FILL) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; this.style = style
        }
        // Circular clip + background gradient + soft glow
        val clip = Path().apply { addCircle(50f * u, 50f * u, 50f * u, Path.Direction.CW) }
        cv.clipPath(clip)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, s.toFloat(),
                def.bgTop, def.bgBottom, Shader.TileMode.CLAMP)
        }
        cv.drawRect(0f, 0f, s.toFloat(), s.toFloat(), bgPaint)
        cv.drawCircle(50f * u, 42f * u, 34f * u,
            p(Color.argb(46, Color.red(def.accent), Color.green(def.accent), Color.blue(def.accent))))
        // Sparkles
        val spark = p(0xAAFFFFFF.toInt())
        listOf(18f to 22f, 82f to 18f, 74f to 78f, 22f to 80f, 88f to 48f).forEach { (x, y) ->
            cv.drawCircle(x * u, y * u, 1.6f * u, spark)
        }

        val body = p(def.body); val acc = p(def.accent)
        val dark = p(0xFF141414.toInt()); val white = p(Color.WHITE)
        fun circ(x: Float, y: Float, r: Float, paint: Paint) =
            cv.drawCircle(x * u, y * u, r * u, paint)
        fun oval(x: Float, y: Float, rx: Float, ry: Float, paint: Paint) =
            cv.drawOval(RectF((x - rx) * u, (y - ry) * u, (x + rx) * u, (y + ry) * u), paint)
        fun tri(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, paint: Paint) {
            val path = Path().apply {
                moveTo(x1 * u, y1 * u); lineTo(x2 * u, y2 * u); lineTo(x3 * u, y3 * u); close()
            }
            cv.drawPath(path, paint)
        }
        fun rect(x: Float, y: Float, w: Float, h: Float, paint: Paint, r: Float = 0f) {
            if (r > 0) cv.drawRoundRect(RectF(x * u, y * u, (x + w) * u, (y + h) * u),
                r * u, r * u, paint)
            else cv.drawRect(x * u, y * u, (x + w) * u, (y + h) * u, paint)
        }
        fun eyes(y: Float = 50f, gap: Float = 11f, r: Float = 3.4f, paint: Paint = dark) {
            circ(50f - gap, y, r, paint); circ(50f + gap, y, r, paint)
            circ(50f - gap + 1.1f, y - 1.1f, r * 0.35f, white)
            circ(50f + gap + 1.1f, y - 1.1f, r * 0.35f, white)
        }
        fun smile(y: Float = 63f, w: Float = 9f) {
            val paint = p(0xFF141414.toInt(), Paint.Style.STROKE).apply {
                strokeWidth = 2.6f * u; strokeCap = Paint.Cap.ROUND
            }
            cv.drawArc(RectF((50f - w) * u, (y - w * 0.7f) * u, (50f + w) * u, (y + w * 0.7f) * u),
                25f, 130f, false, paint)
        }
        fun face(rx: Float = 25f, ry: Float = 26f, cy: Float = 54f) = oval(50f, cy, rx, ry, body)

        when (def.kind) {
            "dragon" -> {
                tri(28f, 30f, 16f, 8f, 38f, 22f, acc); tri(72f, 30f, 84f, 8f, 62f, 22f, acc) // horns
                tri(24f, 48f, 8f, 38f, 22f, 62f, body); tri(76f, 48f, 92f, 38f, 78f, 62f, body) // ears
                face(); oval(50f, 68f, 14f, 10f, p(0xFFA7F3D0.toInt())) // snout
                circ(44f, 66f, 2f, dark); circ(56f, 66f, 2f, dark)
                tri(44f, 74f, 47f, 74f, 45.5f, 79f, white); tri(53f, 74f, 56f, 74f, 54.5f, 79f, white)
                eyes(48f); circ(50f, 30f, 4f, acc)
            }
            "wizard" -> {
                face(23f, 25f, 58f)
                tri(50f, 4f, 26f, 44f, 74f, 44f, acc) // hat
                oval(50f, 45f, 30f, 6f, acc)
                circ(50f, 22f, 3.5f, p(0xFFFACC15.toInt()))
                oval(50f, 78f, 16f, 15f, white) // beard
                eyes(56f)
            }
            "elf" -> {
                tri(27f, 46f, 8f, 30f, 28f, 60f, body); tri(73f, 46f, 92f, 30f, 72f, 60f, body) // long ears
                face(23f, 26f)
                oval(50f, 33f, 24f, 12f, p(0xFFFACC15.toInt())) // hair
                rect(26f, 36f, 48f, 5f, acc, 2f) // circlet
                circ(50f, 38.5f, 3f, p(0xFF38BDF8.toInt()))
                eyes(); smile()
            }
            "knight" -> {
                rect(27f, 24f, 46f, 56f, body, 14f) // helmet
                rect(44f, 8f, 12f, 22f, acc, 5f) // plume
                rect(34f, 46f, 32f, 7f, dark, 3f) // visor slit
                circ(43f, 49.5f, 2.2f, white); circ(57f, 49.5f, 2.2f, white)
                rect(47f, 56f, 6f, 16f, p(0xFF8A94A6.toInt()), 2f)
                rect(36f, 76f, 28f, 4f, p(0xFF8A94A6.toInt()), 2f)
            }
            "phoenix" -> {
                for (i in -2..2) { // flame crest
                    val x = 50f + i * 11f
                    tri(x - 6f, 34f, x, 10f + kotlin.math.abs(i) * 5f, x + 6f, 34f,
                        if (i % 2 == 0) acc else body)
                }
                face(23f, 25f, 56f)
                tri(42f, 62f, 58f, 62f, 50f, 76f, p(0xFFFACC15.toInt())) // beak
                eyes(52f)
                tri(26f, 62f, 10f, 84f, 30f, 80f, body); tri(74f, 62f, 90f, 84f, 70f, 80f, body)
            }
            "unicorn" -> {
                tri(26f, 38f, 16f, 20f, 34f, 30f, body); tri(74f, 38f, 84f, 20f, 66f, 30f, body)
                tri(50f, 2f, 43f, 30f, 57f, 30f, p(0xFFFACC15.toInt())) // horn
                oval(30f, 52f, 10f, 24f, acc); oval(70f, 52f, 10f, 24f, p(0xFFA78BFA.toInt())) // mane
                face(22f, 27f, 56f)
                oval(50f, 72f, 12f, 9f, p(0xFFFBCFE8.toInt()))
                circ(45f, 71f, 1.8f, dark); circ(55f, 71f, 1.8f, dark)
                eyes(52f)
            }
            "goblin" -> {
                tri(27f, 44f, 4f, 34f, 26f, 60f, body); tri(73f, 44f, 96f, 34f, 74f, 60f, body) // big ears
                face(24f, 25f)
                oval(50f, 62f, 6f, 8f, body) // nose
                eyes(48f, 12f, 4f, p(0xFFFACC15.toInt()))
                smile(68f, 12f)
                tri(40f, 72f, 44f, 72f, 42f, 66f, white); tri(56f, 72f, 60f, 72f, 58f, 66f, white) // fangs up
                circ(50f, 30f, 4f, acc)
            }
            "fairy" -> {
                oval(24f, 46f, 16f, 26f, p(0x9967E8F9.toInt())); oval(76f, 46f, 16f, 26f, p(0x9967E8F9.toInt())) // wings
                face(21f, 23f, 56f)
                oval(50f, 38f, 22f, 11f, p(0xFFF472B6.toInt())) // hair
                circ(50f, 30f, 4f, acc)
                eyes(54f); smile(65f, 7f)
                circ(36f, 62f, 4f, p(0x66F472B6.toInt())); circ(64f, 62f, 4f, p(0x66F472B6.toInt()))
            }
            "robot" -> {
                rect(47f, 8f, 6f, 14f, body, 2f); circ(50f, 8f, 5f, acc) // antenna
                rect(25f, 24f, 50f, 52f, body, 10f)
                rect(18f, 44f, 7f, 16f, acc, 3f); rect(75f, 44f, 7f, 16f, acc, 3f) // ear pods
                rect(32f, 40f, 36f, 18f, dark, 8f) // face screen
                circ(42f, 49f, 4f, acc); circ(58f, 49f, 4f, acc)
                rect(40f, 66f, 20f, 4f, dark, 2f)
                circ(50f, 30f, 3f, acc)
            }
            "alien" -> {
                oval(50f, 50f, 27f, 32f, body) // big head
                oval(38f, 52f, 8f, 12f, dark); oval(62f, 52f, 8f, 12f, dark) // almond eyes
                circ(41f, 47f, 2.4f, white); circ(65f, 47f, 2.4f, white)
                smile(72f, 6f)
                circ(50f, 24f, 3f, p(0xFFA7F3D0.toInt()))
            }
            "astronaut" -> {
                circ(50f, 52f, 34f, body) // helmet
                oval(50f, 54f, 24f, 22f, p(0xFF1E3A5F.toInt())) // visor
                oval(42f, 46f, 10f, 7f, p(0x8838BDF8.toInt())) // reflection
                eyes(56f, 9f, 3f, white)
                rect(36f, 84f, 28f, 8f, acc, 3f)
                circ(80f, 30f, 4f, acc)
            }
            "cyborg" -> {
                face(24f, 27f)
                oval(50f, 34f, 25f, 12f, p(0xFF334155.toInt())) // hair/metal top
                rect(50f, 28f, 25f, 52f, p(0xFF94A3B8.toInt()), 10f) // metal half
                circ(61f, 50f, 5f, dark); circ(61f, 50f, 3f, acc) // robot eye
                circ(39f, 50f, 3.4f, dark); circ(40.1f, 48.9f, 1.2f, white)
                rect(56f, 66f, 14f, 3.5f, dark, 1.5f)
                smile(66f, 7f)
            }
            "pilot" -> {
                face(23f, 25f, 56f)
                oval(50f, 36f, 26f, 13f, acc) // helmet cap
                rect(28f, 44f, 44f, 12f, dark, 6f) // goggles band
                circ(40f, 50f, 6f, p(0xFF38BDF8.toInt())); circ(60f, 50f, 6f, p(0xFF38BDF8.toInt()))
                smile(68f)
                rect(38f, 82f, 24f, 6f, p(0xFFE81123.toInt()), 3f) // scarf
            }
            "robocat" -> {
                tri(30f, 36f, 24f, 12f, 44f, 26f, body); tri(70f, 36f, 76f, 12f, 56f, 26f, body) // ears
                tri(31f, 31f, 28f, 19f, 39f, 26f, acc); tri(69f, 31f, 72f, 19f, 61f, 26f, acc)
                face(26f, 24f, 56f)
                oval(39f, 54f, 5f, 7f, dark); oval(61f, 54f, 5f, 7f, dark)
                circ(40.5f, 51f, 1.8f, acc); circ(62.5f, 51f, 1.8f, acc)
                tri(46f, 64f, 54f, 64f, 50f, 69f, acc) // nose
                val whisker = p(0xFFCBD5E1.toInt(), Paint.Style.STROKE).apply { strokeWidth = 1.6f * u }
                cv.drawLine(14f * u, 62f * u, 34f * u, 65f * u, whisker)
                cv.drawLine(86f * u, 62f * u, 66f * u, 65f * u, whisker)
                circ(50f, 38f, 3.5f, acc)
            }
            "ninja" -> {
                face(25f, 27f)
                rect(25f, 42f, 50f, 17f, p(0xFFF0C8A0.toInt())) // eye band skin
                rect(25f, 34f, 50f, 8f, acc) // headband
                tri(75f, 38f, 92f, 30f, 78f, 48f, acc) // knot tails
                eyes(50f, 11f, 3.6f)
                rect(38f, 68f, 24f, 4f, p(0xFF3F3F46.toInt()), 2f)
            }
            "pirate" -> {
                face(23f, 25f, 58f)
                oval(50f, 36f, 32f, 13f, dark) // hat brim
                oval(50f, 30f, 20f, 12f, dark)
                circ(50f, 30f, 5f, white); circ(48f, 29f, 1.4f, dark); circ(52f, 29f, 1.4f, dark) // skull
                circ(39f, 56f, 7f, dark) // eye patch
                val strap = p(0xFF141414.toInt(), Paint.Style.STROKE).apply { strokeWidth = 3f * u }
                cv.drawLine(30f * u, 44f * u, 46f * u, 62f * u, strap)
                circ(61f, 56f, 3.4f, dark); circ(62.1f, 54.9f, 1.2f, white)
                oval(50f, 80f, 15f, 11f, p(0xFF3F2A1A.toInt())) // beard
                circ(72f, 68f, 3.5f, acc) // earring
            }
            "hero" -> {
                face(23f, 26f)
                oval(50f, 34f, 24f, 12f, p(0xFF1F2937.toInt())) // hair
                rect(27f, 44f, 46f, 14f, acc, 7f) // mask
                oval(40f, 51f, 5.5f, 3.6f, white); oval(60f, 51f, 5.5f, 3.6f, white)
                smile(68f)
                tri(38f, 88f, 62f, 88f, 50f, 78f, acc) // cape collar
            }
            "explorer" -> {
                face(23f, 25f, 58f)
                oval(50f, 40f, 34f, 9f, acc) // hat brim
                oval(50f, 33f, 21f, 13f, acc)
                rect(29f, 40f, 42f, 5f, p(0xFF5B3A12.toInt()))
                eyes(56f); smile(67f)
                rect(36f, 84f, 28f, 7f, p(0xFF365314.toInt()), 3f)
            }
            "viking" -> {
                tri(28f, 34f, 10f, 18f, 30f, 50f, white); tri(72f, 34f, 90f, 18f, 70f, 50f, white) // horns
                face(23f, 25f, 58f)
                oval(50f, 38f, 25f, 12f, p(0xFF6B7280.toInt())) // helmet
                rect(25f, 42f, 50f, 6f, p(0xFF4B5563.toInt()))
                oval(50f, 80f, 17f, 14f, acc) // beard
                eyes(56f)
            }
            "cowboy" -> {
                face(23f, 25f, 58f)
                oval(50f, 38f, 36f, 10f, acc) // hat brim
                oval(50f, 30f, 20f, 13f, acc)
                rect(30f, 38f, 40f, 5f, p(0xFF451A03.toInt()))
                eyes(56f); smile(67f)
                tri(38f, 84f, 62f, 84f, 50f, 94f, p(0xFFE81123.toInt())) // bandana
            }
            "ghost" -> {
                // Ghost body with wavy bottom
                val path = Path().apply {
                    moveTo(26f * u, 88f * u)
                    lineTo(26f * u, 46f * u)
                    arcTo(RectF(26f * u, 14f * u, 74f * u, 62f * u), 180f, 180f)
                    lineTo(74f * u, 88f * u)
                    lineTo(64f * u, 79f * u); lineTo(54f * u, 88f * u)
                    lineTo(45f * u, 79f * u); lineTo(35f * u, 88f * u)
                    close()
                }
                cv.drawPath(path, body)
                eyes(46f, 10f, 4f)
                oval(50f, 60f, 5f, 7f, dark) // o mouth
                circ(35f, 58f, 4.5f, p(0x66F472B6.toInt())); circ(65f, 58f, 4.5f, p(0x66F472B6.toInt()))
                // Mini controller badge
                rect(36f, 68f, 28f, 13f, acc, 6f)
                circ(44f, 74.5f, 2.4f, white); circ(57f, 72f, 1.8f, white); circ(60f, 76f, 1.8f, white)
            }
            "pixel" -> {
                // Blocky pixel face
                val px = 8f
                fun block(gx: Int, gy: Int, color: Int) =
                    rect(18f + gx * px, 18f + gy * px, px, px, p(color))
                for (gx in 1..6) for (gy in 1..6) block(gx, gy, def.body)
                for (gx in 1..6) block(gx, 0, def.accent) // cap row
                block(0, 1, def.accent); block(7, 1, def.accent)
                block(2, 3, 0xFF141414.toInt()); block(5, 3, 0xFF141414.toInt()) // eyes
                block(3, 5, 0xFF141414.toInt()); block(4, 5, 0xFF141414.toInt()) // mouth
                block(1, 4, 0xFFF472B6.toInt()); block(6, 4, 0xFFF472B6.toInt()) // cheeks
            }
            else -> { face(); eyes(); smile() }
        }
        // White ring
        val ring = p(0xFFFFFFFF.toInt(), Paint.Style.STROKE).apply { strokeWidth = 3.5f * u }
        cv.drawCircle(50f * u, 50f * u, 48f * u, ring)
        return bmp
    }

    // Header picture for the current profile selection (photo / avatar / J).
    fun headerBitmap(c: Context, accent: Int, sizePx: Int): Bitmap {
        val s = sizePx.coerceAtLeast(48)
        when (ProfilePrefs.pictureType(c)) {
            2 -> ProfilePrefs.loadPhoto(c)?.let { photo ->
                val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
                val cv = Canvas(bmp)
                val clip = Path().apply {
                    addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW)
                }
                cv.clipPath(clip)
                val side = min(photo.width, photo.height)
                val src = android.graphics.Rect(
                    (photo.width - side) / 2, (photo.height - side) / 2,
                    (photo.width + side) / 2, (photo.height + side) / 2)
                cv.drawBitmap(photo, src, RectF(0f, 0f, s.toFloat(), s.toFloat()),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE; style = Paint.Style.STROKE
                    strokeWidth = s * 0.035f
                }
                cv.drawCircle(s / 2f, s / 2f, s * 0.48f, ring)
                return bmp
            }
            1 -> byId(ProfilePrefs.avatarId(c))?.let { return render(it, s) }
        }
        // Default "J" monogram on accent circle.
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = accent
        cv.drawCircle(s / 2f, s / 2f, s / 2f, paint)
        paint.color = Color.WHITE
        paint.style = Paint.Style.STROKE; paint.strokeWidth = s * 0.04f
        cv.drawCircle(s / 2f, s / 2f, s * 0.47f, paint)
        paint.style = Paint.Style.FILL
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        paint.textSize = s * 0.52f
        paint.textAlign = Paint.Align.CENTER
        val initial = ProfilePrefs.gamertag(c).firstOrNull()?.uppercase() ?: "J"
        val fm = paint.fontMetrics
        cv.drawText(initial, s / 2f, s / 2f - (fm.ascent + fm.descent) / 2f, paint)
        return bmp
    }
}
