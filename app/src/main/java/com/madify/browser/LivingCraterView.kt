package com.madify.browser

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import java.util.concurrent.Executors
import kotlin.math.*

/**
 * Exact procedural pixel renderer ported from Madify-Source/src/scene.rs
 * Supports all 6 built-in scenes: 0 Kawah, 1 Bara, 2 Aurora, 3 Batik Api, 4 Samudra, 5 Nebula.
 * Renders off-main-thread into a smooth filtered Bitmap for crisp 60fps performance on Android.
 */
class LivingCraterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var wallpaperIndex: Int = 0
        set(value) {
            val v = value.coerceIn(0, 5)
            if (field != v) { field = v; scheduleRender() }
        }

    /** Memory heat 0f..1f (only changes Kawah/Living Crater eruption). */
    var heat: Float = 0.35f
        set(value) {
            val v = value.coerceIn(0f, 1f)
            if (abs(field - v) >= 0.08f) {
                field = v
                if (wallpaperIndex == 0) scheduleRender()
            }
        }

    var liveTime: Boolean = true
        set(value) {
            if (field != value) { field = value; scheduleRender() }
        }

    private val executor = Executors.newSingleThreadExecutor()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var renderedBitmap: Bitmap? = null
    private var renderToken = 0
    private var lastW = 0
    private var lastH = 0

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && (w != lastW || h != lastH)) {
            lastW = w
            lastH = h
            scheduleRender()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = renderedBitmap
        if (bmp != null) {
            canvas.drawBitmap(bmp, null, Rect(0, 0, width, height), bitmapPaint)
        } else {
            canvas.drawColor(0xFF12101A.toInt())
        }
    }

    private fun scheduleRender() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val scene = wallpaperIndex
        val ht = heat
        val ph = if (liveTime) phase(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) else 2
        val token = ++renderToken

        // Render at ~360px height keeping aspect ratio for crisp fast procedural graphics
        val rh = 320
        val rw = ((w.toFloat() / h.toFloat()) * rh).toInt().coerceIn(120, 640)

        executor.execute {
            val pixels = renderPixels(scene, ht, ph, rw, rh)
            val bmp = Bitmap.createBitmap(pixels, rw, rh, Bitmap.Config.ARGB_8888)
            post {
                if (token == renderToken) {
                    renderedBitmap = bmp
                    invalidate()
                }
            }
        }
    }

    companion object {
        private val SKY = arrayOf(
            intArrayOf(0x26305e, 0x5b5290, 0xb8708f, 0xf09a78, 0xffd39a),
            intArrayOf(0x17447e, 0x2f6ea6, 0x6fa3c2, 0xc9b9ac, 0xf0a47a),
            intArrayOf(0x1b1240, 0x55215f, 0xad365c, 0xec643e, 0xffae52),
            intArrayOf(0x0a0716, 0x1c0f33, 0x4a1741, 0x9a2b3f, 0xe8643a)
        )

        private fun phase(hour: Int): Int = when (hour) {
            in 5..9 -> 0
            in 10..15 -> 1
            in 16..18 -> 2
            else -> 3
        }

        private fun hash(x: Int, y: Int): Float {
            var h = (x * 374761393) xor (y * 668265263)
            h = (h xor (h ushr 13)) * 1274126177
            return ((h xor (h ushr 16)) and 0xFFFF).toFloat() / 65535f
        }

        private fun noise(x: Float, y: Float): Float {
            val xi = floor(x)
            val yi = floor(y)
            val fx = x - xi
            val fy = y - yi
            val ux = fx * fx * (3f - 2f * fx)
            val uy = fy * fy * (3f - 2f * fy)
            val i = xi.toInt()
            val j = yi.toInt()
            val a = hash(i, j) + (hash(i + 1, j) - hash(i, j)) * ux
            val b = hash(i, j + 1) + (hash(i + 1, j + 1) - hash(i, j + 1)) * ux
            return a + (b - a) * uy
        }

        private fun fbm(x0: Float, y0: Float, octaves: Int): Float {
            var x = x0; var y = y0; var sum = 0f; var amp = 0.5f
            for (k in 0 until octaves) {
                sum += noise(x, y) * amp
                val nx = x * 1.6f - y * 1.2f + 7.3f
                val ny = x * 1.2f + y * 1.6f + 3.1f
                x = nx; y = ny; amp *= 0.5f
            }
            return sum
        }

        private fun smooth(a: Float, b: Float, v: Float): Float {
            val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        private fun fract(v: Float): Float = v - floor(v)

        private fun hex(c: Int): FloatArray = floatArrayOf(
            ((c ushr 16) and 255) / 255f,
            ((c ushr 8) and 255) / 255f,
            (c and 255) / 255f
        )

        private fun mix(a: FloatArray, b: FloatArray, t: Float): FloatArray = floatArrayOf(
            a[0] + (b[0] - a[0]) * t,
            a[1] + (b[1] - a[1]) * t,
            a[2] + (b[2] - a[2]) * t
        )

        private fun add(a: FloatArray, b: FloatArray, k: Float): FloatArray = floatArrayOf(
            a[0] + b[0] * k,
            a[1] + b[1] * k,
            a[2] + b[2] * k
        )

        private fun ramp(stops: IntArray, t: Float): FloatArray {
            val p = t.coerceIn(0f, 1f) * (stops.size - 1)
            val i = p.toInt().coerceAtMost(stops.size - 2)
            return mix(hex(stops[i]), hex(stops[i + 1]), p - i)
        }

        private fun stars(x: Float, y: Float, density: Float): Float {
            val gx = x * 90f; val gy = y * 90f
            val i = floor(gx).toInt(); val j = floor(gy).toInt()
            if (hash(i, j) > density) return 0f
            val cx = 0.2f + 0.6f * hash(i + 91, j)
            val cy = 0.2f + 0.6f * hash(i, j + 57)
            val dx = gx - i - cx; val dy = gy - j - cy
            val d = sqrt(dx * dx + dy * dy)
            return smooth(0.13f, 0f, d) * (0.35f + 0.65f * hash(i + 13, j + 29))
        }

        private fun ridge(x: Float, seed: Float, base: Float, amp: Float, scale: Float): Float =
            base - amp * fbm(x * scale + seed, seed * 1.7f, 4)

        private fun kawah(x: Float, y: Float, ar: Float, heat: Float, phase: Int): FloatArray {
            val power = 0.4f + heat * 1.2f
            val cx = ar * 0.72f
            val dx = x - cx
            val top = 0.40f
            var c = ramp(SKY[phase.coerceIn(0, 3)], (y / 0.82f).coerceAtLeast(0f).pow(1.35f))
            val starMul = floatArrayOf(0.25f, 0f, 0.4f, 1f)[phase.coerceIn(0, 3)]
            c = add(c, floatArrayOf(1f, 0.95f, 0.9f), stars(x, y, 0.16f) * smooth(0.55f, 0.1f, y) * starMul)

            val rise = (top - y).coerceAtLeast(0f)
            val width = (0.05f + rise * 0.55f) * (0.6f + 0.4f * power)
            val sway = (fbm(y * 3f, 4f, 3) - 0.45f) * rise * 1.6f
            val s = fbm(x * 5f + 2f, y * 5f + 9f, 4)
            val plume = smooth(1f, 0.1f, abs((dx - sway) / width)) * smooth(0.28f, 0.72f, s + 0.12f) * smooth(0f, 0.03f, rise)
            val lit = exp(-rise * 6f / power)
            c = mix(c, mix(hex(0x2a1a38), hex(0xff8a3c), lit), plume * 0.85f)
            val glow = exp(-sqrt((dx * 2.6f).pow(2) + ((y - top) * 3.2f).pow(2)) * 4.2f)
            c = add(c, hex(0xff6a24), glow * 0.9f * power)

            val far = ridge(x, 11f, 0.80f, 0.16f, 2.6f)
            if (y > far) c = mix(hex(0x5a1f45), hex(0x7d2b45), smooth(far, 1f, y))

            val flank = 0.052f + (y - top).coerceAtLeast(0f).pow(1.45f) * 1.55f
            val rough = (fbm(x * 14f, y * 14f, 3) - 0.47f) * 0.05f
            val rim = top + 0.012f * sin(dx * 70f) + abs(dx) * 0.12f
            if (y > rim && abs(dx) + rough < flank) {
                val side = smooth(-0.35f, 0.45f, dx + rough * 4f)
                c = mix(hex(0x2b1430), hex(0x120a1c), side)
                val down = y - top
                val flows = arrayOf(floatArrayOf(3f, 0.02f, 0.55f), floatArrayOf(8f, -0.22f, 0.34f), floatArrayOf(15f, 0.27f, 0.40f))
                for (fl in flows) {
                    val path = fl[1] * down + (fbm(down * 9f, fl[0], 3) - 0.45f) * 0.16f * smooth(0f, 0.12f, down)
                    val d = abs(dx - path)
                    val fade = smooth(fl[2] * power, 0f, down) * power.coerceAtMost(1f)
                    c = add(c, hex(0xff4a12), exp(-d * 55f / power) * fade * 0.75f)
                    c = add(c, hex(0xffd060), smooth(0.0065f * power, 0f, d) * fade)
                }
                c = add(c, hex(0xff7a2c), smooth(0.05f, 0f, down) * 0.8f)
            }
            val near = ridge(x, 31f, 0.98f, 0.17f, 3.4f) - 0.012f * noise(x * 90f, 2f)
            if (y > near) c = mix(hex(0x0d0714), hex(0x050308), smooth(near, 1f, y))
            val e = stars(x * 0.8f + y * 0.25f, y * 0.9f + 7f, 0.05f) * smooth(0.55f, 0.1f, abs(dx)) * smooth(0.02f, 0.2f, y)
            return add(c, hex(0xffa040), e * 1.2f * power)
        }

        private fun bara(x: Float, y: Float, ar: Float): FloatArray {
            val up = 1f - y
            val w = fbm(x * 2.2f, y * 1.6f + 4f, 3) - 0.47f
            val w2 = fbm(x * 3f + 5f, y * 2.2f + 1f, 3) - 0.47f
            val u = x + w * 0.75f + w2 * 0.25f
            val tongues = fbm(u * 3.2f, y * 0.9f + 11f, 4)
            val line = sin(u * 21f + w2 * 9f) * 0.5f + 0.5f
            val side = (abs(x / ar - 0.5f) * 1.7f).pow(2) * 0.35f
            val heat = tongues * 1.55f + side - up * 1.18f + 0.02f
            val f = smooth(0f, 0.85f, heat)
            var c = ramp(intArrayOf(0x0b0610, 0x2c0a22, 0x8a1240, 0xe5303a, 0xff7a2c, 0xffc648), f * (0.80f + 0.20f * line))
            c = add(c, hex(0xffb050), line.pow(14) * f * 0.35f)
            val e = stars(x + w * 0.3f, y * 0.8f + 3f, 0.10f) * smooth(0f, 0.5f, y)
            return add(c, hex(0xff9a40), e * (1f - f))
        }

        private fun aurora(x: Float, y: Float): FloatArray {
            val shore = 0.74f
            val water = y > shore
            val ripple = if (water) (noise(x * 14f, (y - shore) * 160f) - 0.5f) * 0.035f else 0f
            val sx = if (water) x + ripple else x
            val sy = if (water) shore - (y - shore) * 1.7f else y
            var c = ramp(intArrayOf(0x050a1f, 0x0a1a3a, 0x12385a, 0x1f5f6b), sy / shore)
            c = add(c, floatArrayOf(0.9f, 0.95f, 1f), stars(sx, sy, 0.22f) * if (water) 0.2f else 0.9f)
            val bands = arrayOf(
                floatArrayOf(0.30f, 2f, 0x2bf0a5.toFloat(), 0x7a3cff.toFloat()),
                floatArrayOf(0.42f, 9f, 0x31d6ff.toFloat(), 0xff4fa0.toFloat()),
                floatArrayOf(0.22f, 17f, 0x9dff6a.toFloat(), 0x2a7bff.toFloat())
            )
            for (b in bands) {
                val band = b[0] + (fbm(sx * 1.3f + b[1], b[1], 3) - 0.47f) * 0.55f
                val h = band - sy
                val rays = 0.45f + 0.55f * noise(sx * 26f + h * 2f + b[1], b[1])
                val body = smooth(-0.015f, 0.02f, h) * exp(-h.coerceAtLeast(0f) * 6.5f)
                c = add(c, mix(hex(b[2].toInt()), hex(b[3].toInt()), smooth(0f, 0.26f, h)), body * rays * 0.75f)
            }
            val far = ridge(sx, 21f, 0.76f, 0.32f, 2.1f)
            if (sy > far) c = mix(hex(0x10243f), hex(0x5f9fb5), smooth(0.07f, 0f, sy - far) * 0.55f)
            val near = ridge(sx, 44f, 0.80f, 0.17f, 4f) - 0.022f * noise(sx * 120f, 5f)
            if (sy > near) c = hex(0x04101a)
            if (water) c = mix(c, hex(0x03101d), 0.35f + 0.3f * smooth(shore, 1f, y))
            return c
        }

        private fun batik(x: Float, y: Float, ar: Float): FloatArray {
            val n = 6f
            val warp = (fbm(x * 1.4f, y * 1.4f, 3) - 0.45f) * 0.10f
            val fx = fract((x + warp) * n) - 0.5f
            val fy = fract((y + warp * 0.6f) * n) - 0.5f
            val light = smooth(0.95f, 0f, abs(x / ar - y * 0.55f - 0.18f) * 1.3f)
            var c = mix(hex(0x14060d), hex(0x5a1020), 0.15f + 0.85f * light)
            val gold = mix(hex(0x6e3414), hex(0xffc65a), 0.12f + 0.88f * light)
            val ember = mix(hex(0x4a0f1c), hex(0xff5a2a), 0.10f + 0.90f * light)
            val a = (fx + fy) * 0.7071f; val b = (fx - fy) * 0.7071f
            fun petal(al: Float, ac: Float) = ((abs(al) - 0.36f) / 0.29f).pow(2) + (ac / 0.165f).pow(2)
            val p = sqrt(min(petal(a, b), petal(b, a)))
            c = mix(c, ember, smooth(1f, 0.94f, p) * 0.55f)
            c = mix(c, gold, smooth(0.10f, 0.04f, abs(p - 0.93f)))
            c = mix(c, gold, smooth(0.34f, 0.26f, p) * 0.9f)
            val dots = hypot(fract(fx * 8f) - 0.5f, fract(fy * 8f) - 0.5f)
            c = mix(c, gold, smooth(0.16f, 0.08f, dots) * smooth(1.12f, 1.3f, p) * 0.7f)
            c = mix(c, gold, smooth(0.075f, 0.06f, hypot(fx, fy)))
            return add(c, floatArrayOf(1f, 0.8f, 0.6f), (fbm(x * 40f, y * 40f, 2) - 0.4f) * 0.05f)
        }

        private fun samudra(x: Float, y: Float, ar: Float): FloatArray {
            var c = ramp(intArrayOf(0x0a1030, 0x23265c, 0x6b3f86, 0xf07f6a, 0xffd08a), y / 0.62f)
            c = add(c, floatArrayOf(1f, 1f, 1f), stars(x, y, 0.14f) * smooth(0.35f, 0f, y))
            val mx = ar * 0.70f; val my = 0.30f
            val d = hypot(x - mx, y - my)
            c = add(c, hex(0xffc48a), exp(-d * 5f) * 0.6f)
            val crater = fbm((x - mx) * 11f + 3f, (y - my) * 11f + 8f, 3)
            c = mix(c, mix(hex(0xffe9c4), hex(0xf2b98a), smooth(0.4f, 0.62f, crater)), smooth(0.152f, 0.148f, d))
            val cols = arrayOf(
                0x3e5f9e to 0xffc9a0, 0x2f5296 to 0xf6b8a8, 0x21468a to 0x9fd0e8,
                0x17386f to 0x6fc2e0, 0x0f2a57 to 0x46a5cf, 0x081a3c to 0x2f86b5
            )
            for (i in cols.indices) {
                val k = i.toFloat()
                val size = 0.020f + k * 0.011f
                val f = 9.5f / (1f + k * 0.42f)
                val ph = x * f + k * 2.1f + (fbm(x * 0.9f, k * 5f, 2) - 0.4f) * 3f
                val wave = 1f - (sin(ph) * 0.5f + 0.5f).pow(0.6f) * 2f
                val line = 0.585f + k * 0.073f + wave * size
                if (y > line) {
                    val t = y - line
                    c = mix(hex(cols[i].first), hex(0x050f26), smooth(0f, 0.30f, t))
                    val stripe = fract((t - 0.012f) * (75f - k * 6f))
                    c = mix(c, hex(cols[i].second), smooth(0.16f, 0f, abs(stripe - 0.5f)) * smooth(0.085f, 0f, t) * 0.42f)
                    c = mix(c, hex(cols[i].second), smooth(0.0065f, 0.002f, t) * 0.95f)
                }
            }
            val shine = smooth(0.13f, 0f, abs(x - mx) * (1.25f - y * 0.4f)) * smooth(0.6f, 0.64f, y)
            return add(c, hex(0xffc890), shine * smooth(0.55f, 0.8f, noise(x * 30f, y * 130f)) * 0.55f)
        }

        private fun nebula(x: Float, y: Float, ar: Float): FloatArray {
            val px = x * 1.7f; val py = y * 1.7f
            val qx = fbm(px, py, 3); val qy = fbm(px + 5.2f, py + 1.3f, 3)
            val rx = fbm(px + 3.6f * qx + 1.7f, py + 3.6f * qy + 9.2f, 3)
            val ry = fbm(px + 3.6f * qx + 8.3f, py + 3.6f * qy + 2.8f, 3)
            val f = fbm(px + 3.4f * rx, py + 3.4f * ry, 4)
            var c = ramp(intArrayOf(0x070512, 0x1b0d3f, 0x5b1470, 0xd12a6a, 0xff7a3c, 0xffd27a), smooth(0.22f, 0.78f, f))
            c = mix(c, hex(0x12b5c9), smooth(0.46f, 0.68f, ry) * 0.55f * smooth(0.65f, 0.4f, f))
            c = mix(c, hex(0x05030d), smooth(0.50f, 0.32f, qx) * 0.8f)
            c = add(c, floatArrayOf(1f, 0.95f, 1f), stars(x, y, 0.26f) * smooth(0.65f, 0.35f, f))
            val v = ((x / ar - 0.5f).pow(2) + (y - 0.5f).pow(2)) * 1.1f
            return mix(c, floatArrayOf(0f, 0f, 0.02f), v.coerceAtMost(0.7f))
        }

        fun renderPixels(scene: Int, heat: Float, phase: Int, w: Int, h: Int): IntArray {
            val out = IntArray(w * h)
            val k = 1f / h.toFloat()
            val ar = w.toFloat() / h.toFloat()
            for (y in 0 until h) {
                val fy = y * k
                val rowOff = y * w
                for (x in 0 until w) {
                    val fx = x * k
                    val rgb = when (scene) {
                        0 -> kawah(fx, fy, ar, heat, phase)
                        1 -> bara(fx, fy, ar)
                        2 -> aurora(fx, fy)
                        3 -> batik(fx, fy, ar)
                        4 -> samudra(fx, fy, ar)
                        else -> nebula(fx, fy, ar)
                    }
                    val d = (hash(x, y) - 0.5f) * (1f / 255f)
                    val r = ((rgb[0] + d).coerceIn(0f, 1f) * 255f).toInt()
                    val g = ((rgb[1] + d).coerceIn(0f, 1f) * 255f).toInt()
                    val b = ((rgb[2] + d).coerceIn(0f, 1f) * 255f).toInt()
                    out[rowOff + x] = Color.rgb(r, g, b)
                }
            }
            return out
        }
    }
}
