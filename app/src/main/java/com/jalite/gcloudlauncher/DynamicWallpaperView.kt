package com.jalite.gcloudlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated dynamic wallpaper rendered behind the home UI (v1.4).
 *
 * Efficiency: capped at ~30fps via a delayed runnable, animation only runs
 * while the view is attached + visible and [start] was called (activity
 * resumed), paints/paths/particle arrays are preallocated and reused, and
 * nothing is allocated in onDraw. No view focus / touch handling, so it can
 * never interfere with the manual D-pad selection model.
 *
 * Modes:
 *  - animated style (Prefs.DYNAMIC_STYLES) drawn over a dark accent gradient
 *  - image effect (Prefs.IMAGE_EFFECTS) drawn over a bitmap (custom /
 *    downloaded wallpaper) or the built-in gradient colors
 */
class DynamicWallpaperView(ctx: Context) : View(ctx) {

    // Config (set via configure*)
    private var imageMode = false
    private var style = 0          // animated style index
    private var effect = 0         // image effect index
    private var accent = 0xFF107C10.toInt()
    private var speedPct = 40      // 0..100
    private var intensityPct = 50  // 0..100
    private var bitmap: Bitmap? = null
    private var baseColors: IntArray = intArrayOf(Color.BLACK, 0xFF0B3D0B.toInt())

    // Derived colors, refreshed on config change
    private var accentLight = accent
    private var accentDark = accent
    private var bgShader: LinearGradient? = null
    private var glowShader: RadialGradient? = null
    private var baseShader: LinearGradient? = null

    // Animation state
    private var running = false
    private var t = 0f             // animation clock, seconds (scaled by speed)
    private var lastFrameMs = 0L
    private val frameRunnable = Runnable { tick() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val dstRect = RectF()
    private val srcRect = Rect()

    // Preallocated particle/star fields (normalized 0..1 coordinates)
    private val maxParticles = 220
    private val px = FloatArray(maxParticles)
    private val py = FloatArray(maxParticles)
    private val pSpeed = FloatArray(maxParticles)
    private val pSize = FloatArray(maxParticles)
    private val pPhase = FloatArray(maxParticles)

    init {
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        val rnd = Random(1337)
        for (i in 0 until maxParticles) {
            px[i] = rnd.nextFloat()
            py[i] = rnd.nextFloat()
            pSpeed[i] = 0.4f + rnd.nextFloat() * 1.2f
            pSize[i] = 0.6f + rnd.nextFloat() * 1.8f
            pPhase[i] = rnd.nextFloat() * (2f * PI.toFloat())
        }
    }

    fun configureAnimated(styleIdx: Int, accentColor: Int, speed: Int, intensity: Int) {
        imageMode = false
        style = styleIdx
        applyCommon(accentColor, speed, intensity)
    }

    fun configureImageEffect(
        effectIdx: Int, bmp: Bitmap?, gradientColors: IntArray,
        accentColor: Int, speed: Int, intensity: Int
    ) {
        imageMode = true
        effect = effectIdx
        bitmap = bmp
        baseColors = gradientColors
        applyCommon(accentColor, speed, intensity)
    }

    private fun applyCommon(accentColor: Int, speed: Int, intensity: Int) {
        accent = accentColor
        speedPct = speed.coerceIn(0, 100)
        intensityPct = intensity.coerceIn(0, 100)
        accentLight = blend(accent, Color.WHITE, 0.45f)
        accentDark = blend(accent, Color.BLACK, 0.72f)
        bgShader = null; glowShader = null; baseShader = null
        invalidate()
    }

    fun start() {
        if (running) return
        running = true
        lastFrameMs = 0L
        schedule()
    }

    fun stop() {
        running = false
        removeCallbacks(frameRunnable)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (running) schedule()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameRunnable)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) { lastFrameMs = 0L; if (running) schedule() }
        else removeCallbacks(frameRunnable)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) { lastFrameMs = 0L; if (running) schedule() }
        else removeCallbacks(frameRunnable)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bgShader = null; glowShader = null; baseShader = null
    }

    private fun schedule() {
        removeCallbacks(frameRunnable)
        if (running && visibility == VISIBLE && isAttachedToWindow)
            postDelayed(frameRunnable, FRAME_MS)
    }

    private fun tick() {
        if (!running) return
        val now = System.currentTimeMillis()
        if (lastFrameMs != 0L) {
            // Clamp dt so returning from another app never jumps the scene.
            val dt = min((now - lastFrameMs) / 1000f, 0.1f)
            t += dt * (speedPct / 50f) // 0 = frozen, 50 = 1x, 100 = 2x
        }
        lastFrameMs = now
        invalidate()
        schedule()
    }

    private fun blend(a: Int, b: Int, f: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt()
        return Color.rgb(r, g, bl)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)

    private fun particleCount(): Int =
        (20 + intensityPct * (maxParticles - 20) / 100).coerceIn(0, maxParticles)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (imageMode) drawImageMode(canvas, w, h) else drawAnimated(canvas, w, h)
    }

    private fun ensureBgShader(w: Float, h: Float): LinearGradient {
        var s = bgShader
        if (s == null) {
            s = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(Color.BLACK, accentDark, Color.BLACK),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            bgShader = s
        }
        return s
    }

    // ---------- Animated styles ----------
    private fun drawAnimated(canvas: Canvas, w: Float, h: Float) {
        paint.style = Paint.Style.FILL
        paint.shader = ensureBgShader(w, h)
        paint.alpha = 255
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        when (style) {
            1 -> drawWaves(canvas, w, h)
            2 -> drawRings(canvas, w, h)
            3 -> drawStarfield(canvas, w, h)
            4 -> drawNeonGrid(canvas, w, h)
            else -> drawParticles(canvas, w, h, overlay = false)
        }
    }

    private fun drawParticles(canvas: Canvas, w: Float, h: Float, overlay: Boolean) {
        val n = particleCount()
        val baseAlpha = if (overlay) 90 else 60
        val alphaRange = if (overlay) 140 else 170
        paint.style = Paint.Style.FILL
        for (i in 0 until n) {
            // Drift right + gentle sine bob; wrap around the edges.
            val x = frac(px[i] + t * 0.012f * pSpeed[i]) * w
            val y = frac(py[i] + sin(t * 0.5f * pSpeed[i] + pPhase[i]) * 0.012f) * h
            val twinkle = 0.55f + 0.45f * sin(t * 1.6f * pSpeed[i] + pPhase[i])
            val r = pSize[i] * (1.6f + intensityPct / 45f)
            // Soft glow halo, then bright core (accent-tinted, some white).
            paint.color = withAlpha(accent, (baseAlpha * twinkle).toInt())
            canvas.drawCircle(x, y, r * 3.2f, paint)
            paint.color = withAlpha(
                if (i % 5 == 0) Color.WHITE else accentLight,
                (baseAlpha + alphaRange * twinkle).toInt())
            canvas.drawCircle(x, y, r, paint)
        }
    }

    private fun drawWaves(canvas: Canvas, w: Float, h: Float) {
        val layers = 4
        val ampBase = h * (0.02f + intensityPct / 100f * 0.07f)
        paint.style = Paint.Style.FILL
        for (layer in 0 until layers) {
            val baseY = h * (0.52f + layer * 0.13f)
            val amp = ampBase * (0.7f + layer * 0.35f)
            val phase = t * (0.35f + layer * 0.14f) + layer * 1.7f
            val freq = (1.4f + layer * 0.55f) * (2f * PI.toFloat()) / w
            path.reset()
            path.moveTo(0f, h)
            var x = 0f
            while (x <= w) {
                val y = baseY + sin(x * freq + phase) * amp +
                    sin(x * freq * 0.37f - phase * 0.6f) * amp * 0.6f
                path.lineTo(x, y)
                x += w / 48f
            }
            path.lineTo(w, h); path.close()
            val color = blend(accentDark, accent, 0.25f + layer * 0.22f)
            paint.color = withAlpha(color, 70 + layer * 42)
            canvas.drawPath(path, paint)
        }
        // Thin bright crest line on the front wave.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = withAlpha(accentLight, 120 + intensityPct)
        path.reset()
        var x = 0f
        val baseY = h * 0.91f
        val amp = ampBase * 1.75f
        val phase = t * 0.77f + 5.1f
        val freq = 3.05f * (2f * PI.toFloat()) / w
        while (x <= w) {
            val y = baseY + sin(x * freq + phase) * amp +
                sin(x * freq * 0.37f - phase * 0.6f) * amp * 0.6f
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += w / 48f
        }
        canvas.drawPath(path, paint)
    }

    private fun drawRings(canvas: Canvas, w: Float, h: Float) {
        val cx = w * 0.72f; val cy = h * 0.42f
        val maxR = max(w, h) * 0.85f
        val rings = 5 + intensityPct / 14 // 5..12
        paint.style = Paint.Style.STROKE
        for (i in 0 until rings) {
            val p = frac(t * 0.055f + i.toFloat() / rings)
            val r = p * maxR
            val alpha = ((1f - p) * (90 + intensityPct * 1.4f)).toInt()
            paint.strokeWidth = 2f + (1f - p) * 5f
            paint.color = withAlpha(if (i % 3 == 0) accentLight else accent, alpha)
            canvas.drawCircle(cx, cy, r, paint)
        }
        // Pulsing core glow.
        val pulse = 0.5f + 0.5f * sin(t * 1.8f)
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(accent, (36 + pulse * 60).toInt())
        canvas.drawCircle(cx, cy, h * (0.10f + pulse * 0.035f), paint)
        paint.color = withAlpha(accentLight, (90 + pulse * 110).toInt())
        canvas.drawCircle(cx, cy, h * 0.028f, paint)
    }

    private fun drawStarfield(canvas: Canvas, w: Float, h: Float) {
        val cx = w / 2f; val cy = h / 2f
        val n = particleCount()
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        for (i in 0 until n) {
            // Each star flies outward from the center; depth cycles 0..1.
            val depth = frac(pPhase[i] / (2f * PI.toFloat()) + t * 0.045f * pSpeed[i])
            val angle = pPhase[i] * 7.13f
            val dist = depth * depth // accelerate toward viewer
            val x = cx + cos(angle) * dist * w * 0.72f
            val y = cy + sin(angle) * dist * h * 0.72f
            val prevDist = max(0f, dist - 0.012f - depth * 0.03f)
            val pxPrev = cx + cos(angle) * prevDist * w * 0.72f
            val pyPrev = cy + sin(angle) * prevDist * h * 0.72f
            val alpha = (depth * (120 + intensityPct * 1.3f)).toInt().coerceIn(0, 255)
            paint.strokeWidth = 0.8f + depth * (1.6f + intensityPct / 40f)
            paint.color = withAlpha(if (i % 4 == 0) accentLight else Color.WHITE, alpha)
            canvas.drawLine(pxPrev, pyPrev, x, y, paint)
        }
    }

    private fun drawNeonGrid(canvas: Canvas, w: Float, h: Float) {
        val horizon = h * 0.58f
        val cx = w / 2f
        // Retro sun / glow at the horizon.
        val pulse = 0.5f + 0.5f * sin(t * 1.2f)
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(accent, (40 + pulse * 40).toInt())
        canvas.drawCircle(cx, horizon, h * 0.30f, paint)
        paint.color = withAlpha(blend(accent, Color.WHITE, 0.25f), 150 + intensityPct / 2)
        canvas.drawCircle(cx, horizon, h * 0.16f, paint)
        // Sky stars (upper half only).
        val n = particleCount() / 2
        for (i in 0 until n) {
            val x = px[i] * w
            val y = py[i] * horizon * 0.92f
            val tw = 0.5f + 0.5f * sin(t * 2f * pSpeed[i] + pPhase[i])
            paint.color = withAlpha(Color.WHITE, (50 + tw * 130).toInt())
            canvas.drawCircle(x, y, pSize[i] * 0.9f, paint)
        }
        // Ground fill below horizon.
        paint.color = withAlpha(Color.BLACK, 150)
        canvas.drawRect(0f, horizon, w, h, paint)
        // Perspective verticals converging at the vanishing point.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        val cols = 14
        for (i in -cols..cols) {
            val xBottom = cx + i * (w / 9f)
            val fade = 1f - kotlin.math.abs(i).toFloat() / (cols + 1)
            paint.color = withAlpha(accent, (60 + fade * (90 + intensityPct)).toInt())
            canvas.drawLine(cx + i * (w * 0.012f), horizon, xBottom, h, paint)
        }
        // Horizontal lines rushing toward the viewer.
        val rows = 12
        for (i in 0 until rows) {
            val p = frac(i.toFloat() / rows + t * 0.14f)
            val y = horizon + p * p * (h - horizon)
            paint.strokeWidth = 1f + p * 3.5f
            paint.color = withAlpha(accentLight, (p * (110 + intensityPct * 1.4f)).toInt())
            canvas.drawLine(0f, y, w, y, paint)
        }
        // Horizon line.
        paint.strokeWidth = 3f
        paint.color = withAlpha(accentLight, 200)
        canvas.drawLine(0f, horizon, w, horizon, paint)
    }

    // ---------- Image effects ----------
    private fun drawImageMode(canvas: Canvas, w: Float, h: Float) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            drawBitmapCover(canvas, bmp, w, h, kenBurns = effect == 0)
        } else {
            // Built-in gradient base (still animates under the effect).
            paint.style = Paint.Style.FILL
            var bs = baseShader
            if (bs == null) {
                bs = LinearGradient(0f, 0f, w, h, baseColors, null, Shader.TileMode.CLAMP)
                baseShader = bs
            }
            val pan = if (effect == 0) sin(t * 0.05f) * w * 0.06f else 0f
            paint.shader = bs
            paint.alpha = 255
            canvas.save()
            canvas.translate(pan, 0f)
            canvas.drawRect(-w * 0.1f, 0f, w * 1.1f, h, paint)
            canvas.restore()
            paint.shader = null
        }
        when (effect) {
            1 -> drawParticles(canvas, w, h, overlay = true)
            2 -> drawGlowPulse(canvas, w, h)
            // 0 = Ken Burns: the motion is in the bitmap transform itself;
            // a faint particle layer at high intensity adds life.
            else -> if (intensityPct >= 70) drawParticles(canvas, w, h, overlay = true)
        }
    }

    private fun drawBitmapCover(canvas: Canvas, bmp: Bitmap, w: Float, h: Float, kenBurns: Boolean) {
        val bw = bmp.width.toFloat(); val bh = bmp.height.toFloat()
        // Cover-fit scale, plus Ken Burns zoom breathing 1.08x..1.20x and a
        // slow pan. This is the wallpaper image only — never the UI.
        val zoom = if (kenBurns) {
            1.08f + (0.5f + 0.5f * sin(t * 0.07f)) * (0.05f + intensityPct / 100f * 0.10f)
        } else 1f
        val scale = max(w / bw, h / bh) * zoom
        val dw = bw * scale; val dh = bh * scale
        val panX = if (kenBurns) sin(t * 0.045f) * (dw - w) * 0.32f else 0f
        val panY = if (kenBurns) cos(t * 0.036f) * (dh - h) * 0.32f else 0f
        val left = (w - dw) / 2f + panX
        val top = (h - dh) / 2f + panY
        srcRect.set(0, 0, bmp.width, bmp.height)
        dstRect.set(left, top, left + dw, top + dh)
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = null
        paint.isFilterBitmap = true
        canvas.drawBitmap(bmp, srcRect, dstRect, paint)
    }

    private fun drawGlowPulse(canvas: Canvas, w: Float, h: Float) {
        var s = glowShader
        if (s == null) {
            s = RadialGradient(
                w * 0.72f, h * 0.38f, max(w, h) * 0.75f,
                intArrayOf(withAlpha(accent, 170), withAlpha(accent, 0)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
            glowShader = s
        }
        val pulse = 0.5f + 0.5f * sin(t * 1.5f)
        paint.style = Paint.Style.FILL
        paint.shader = s
        paint.alpha = (40 + pulse * (60 + intensityPct * 1.2f)).toInt().coerceIn(0, 255)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.alpha = 255
        // Expanding ring accent, synced loosely with the pulse.
        val p = frac(t * 0.09f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = withAlpha(accentLight, ((1f - p) * 140).toInt())
        canvas.drawCircle(w * 0.72f, h * 0.38f, p * max(w, h) * 0.55f, paint)
    }

    private fun frac(v: Float): Float = v - kotlin.math.floor(v)

    companion object {
        private const val FRAME_MS = 33L // ~30fps cap
    }
}
