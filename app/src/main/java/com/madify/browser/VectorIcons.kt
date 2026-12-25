package com.madify.browser

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable

/**
 * Crisp, uniform Lucide-style stroke icons drawn via Canvas so buttons never rely
 * on inconsistent Unicode font glyphs (fixes broken ↓, misaligned ⚙/◷/★, etc.).
 */
object VectorIcons {

    enum class Icon {
        HOME, MENU, PLUS, MINUS, FLAME, STAR, HISTORY,
        DOWNLOAD, SEARCH, TRANSLATE, SETTINGS, CLOSE, PIN, CHECK, GLOBE,
        BACK, FORWARD, REFRESH, PUZZLE, DESKTOP, MOON, BOOK, SHARE, COPY, PRINT, SHIELD, CAMERA
    }

    fun drawable(context: Context, icon: Icon, color: Int, sizeDp: Int = 20, strokeDp: Float = 1.9f): Drawable {
        val density = context.resources.displayMetrics.density
        val px = (sizeDp * density).toInt()
        val stroke = strokeDp * density
        return object : Drawable() {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            private val path = Path()

            override fun getIntrinsicWidth(): Int = px
            override fun getIntrinsicHeight(): Int = px

            override fun draw(canvas: Canvas) {
                val b = bounds
                val s = minOf(b.width(), b.height()).toFloat().coerceAtLeast(1f)
                val ox = b.left + (b.width() - s) / 2f
                val oy = b.top + (b.height() - s) / 2f
                fun x(v: Float) = ox + v * s / 24f
                fun y(v: Float) = oy + v * s / 24f
                path.reset()

                when (icon) {
                    Icon.HOME -> {
                        path.moveTo(x(3f), y(10.5f)); path.lineTo(x(12f), y(3.5f)); path.lineTo(x(21f), y(10.5f))
                        canvas.drawPath(path, p)
                        path.reset()
                        path.moveTo(x(5.5f), y(9.5f)); path.lineTo(x(5.5f), y(20f)); path.lineTo(x(18.5f), y(20f)); path.lineTo(x(18.5f), y(9.5f))
                        canvas.drawPath(path, p)
                    }
                    Icon.MENU -> {
                        canvas.drawCircle(x(12f), y(5.5f), s * 0.065f, fill)
                        canvas.drawCircle(x(12f), y(12f), s * 0.065f, fill)
                        canvas.drawCircle(x(12f), y(18.5f), s * 0.065f, fill)
                    }
                    Icon.PLUS -> {
                        canvas.drawLine(x(12f), y(5f), x(12f), y(19f), p)
                        canvas.drawLine(x(5f), y(12f), x(19f), y(12f), p)
                    }
                    Icon.MINUS -> {
                        canvas.drawLine(x(5f), y(12f), x(19f), y(12f), p)
                    }
                    Icon.CLOSE -> {
                        canvas.drawLine(x(6f), y(6f), x(18f), y(18f), p)
                        canvas.drawLine(x(18f), y(6f), x(6f), y(18f), p)
                    }
                    Icon.CHECK -> {
                        path.moveTo(x(5f), y(12.5f)); path.lineTo(x(10f), y(17.5f)); path.lineTo(x(19f), y(6.5f))
                        canvas.drawPath(path, p)
                    }
                    Icon.DOWNLOAD -> {
                        canvas.drawLine(x(12f), y(4f), x(12f), y(15f), p)
                        path.moveTo(x(7.5f), y(11f)); path.lineTo(x(12f), y(15.5f)); path.lineTo(x(16.5f), y(11f))
                        canvas.drawPath(path, p)
                        path.reset()
                        path.moveTo(x(4.5f), y(16.5f)); path.lineTo(x(4.5f), y(19.5f)); path.lineTo(x(19.5f), y(19.5f)); path.lineTo(x(19.5f), y(16.5f))
                        canvas.drawPath(path, p)
                    }
                    Icon.SEARCH -> {
                        canvas.drawCircle(x(10.8f), y(10.8f), s * 0.27f, p)
                        canvas.drawLine(x(15.5f), y(15.5f), x(20f), y(20f), p)
                    }
                    Icon.HISTORY -> {
                        val oval = RectF(x(4f), y(4f), x(20f), y(20f))
                        canvas.drawArc(oval, -60f, 300f, false, p)
                        path.moveTo(x(4f), y(5f)); path.lineTo(x(4f), y(9.5f)); path.lineTo(x(8.5f), y(9.5f))
                        canvas.drawPath(path, p)
                        path.reset()
                        path.moveTo(x(12f), y(7.5f)); path.lineTo(x(12f), y(12.2f)); path.lineTo(x(15.5f), y(14.2f))
                        canvas.drawPath(path, p)
                    }
                    Icon.STAR -> {
                        val pts = floatArrayOf(
                            12f, 3.2f, 14.7f, 8.7f, 20.8f, 9.6f, 16.4f, 13.9f, 17.4f, 20f,
                            12f, 17.1f, 6.6f, 20f, 7.6f, 13.9f, 3.2f, 9.6f, 9.3f, 8.7f
                        )
                        path.moveTo(x(pts[0]), y(pts[1]))
                        for (i in 2 until pts.size step 2) path.lineTo(x(pts[i]), y(pts[i + 1]))
                        path.close()
                        canvas.drawPath(path, p)
                    }
                    Icon.FLAME -> {
                        path.moveTo(x(12f), y(3.2f))
                        path.cubicTo(x(14.5f), y(7.2f), x(18.5f), y(9.6f), x(18.5f), y(14.2f))
                        path.cubicTo(x(18.5f), y(18.2f), x(15.6f), y(21f), x(12f), y(21f))
                        path.cubicTo(x(8.4f), y(21f), x(5.5f), y(18.2f), x(5.5f), y(14.2f))
                        path.cubicTo(x(5.5f), y(11.3f), x(7.2f), y(9.4f), x(8.4f), y(8.2f))
                        path.cubicTo(x(8.7f), y(10.5f), x(10.2f), y(11.3f), x(10.8f), y(9.3f))
                        path.cubicTo(x(11.3f), y(7.5f), x(12f), y(5.2f), x(12f), y(3.2f))
                        path.close()
                        canvas.drawPath(path, p)
                    }
                    Icon.SETTINGS -> {
                        canvas.drawCircle(x(12f), y(12f), s * 0.145f, p)
                        for (i in 0 until 8) {
                            val a = Math.toRadians(i * 45.0)
                            val r1 = s * 0.25f; val r2 = s * 0.36f
                            canvas.drawLine(
                                (x(12f) + Math.cos(a) * r1).toFloat(),
                                (y(12f) + Math.sin(a) * r1).toFloat(),
                                (x(12f) + Math.cos(a) * r2).toFloat(),
                                (y(12f) + Math.sin(a) * r2).toFloat(),
                                p
                            )
                        }
                        canvas.drawCircle(x(12f), y(12f), s * 0.255f, p)
                    }
                    Icon.TRANSLATE -> {
                        canvas.drawLine(x(4f), y(6.5f), x(13f), y(6.5f), p)
                        canvas.drawLine(x(8.5f), y(4f), x(8.5f), y(6.5f), p)
                        path.moveTo(x(6f), y(6.5f)); path.quadTo(x(7f), y(12f), x(11.5f), y(15f))
                        canvas.drawPath(path, p)
                        path.reset()
                        path.moveTo(x(11.2f), y(6.5f)); path.quadTo(x(9.5f), y(11.5f), x(5f), y(15f))
                        canvas.drawPath(path, p)
                        path.reset()
                        path.moveTo(x(13f), y(20f)); path.lineTo(x(16.5f), y(10.5f)); path.lineTo(x(20f), y(20f))
                        canvas.drawPath(path, p)
                        canvas.drawLine(x(14.3f), y(17f), x(18.7f), y(17f), p)
                    }
                    Icon.PIN -> {
                        path.moveTo(x(9f), y(4f)); path.lineTo(x(15f), y(4f)); path.lineTo(x(14f), y(10f))
                        path.lineTo(x(17.5f), y(13.5f)); path.lineTo(x(6.5f), y(13.5f)); path.lineTo(x(10f), y(10f))
                        path.close()
                        canvas.drawPath(path, p)
                        canvas.drawLine(x(12f), y(13.5f), x(12f), y(20.5f), p)
                    }
                    Icon.GLOBE -> {
                        canvas.drawCircle(x(12f), y(12f), s * 0.35f, p)
                        canvas.drawOval(RectF(x(8.2f), y(3.6f), x(15.8f), y(20.4f)), p)
                        canvas.drawLine(x(3.8f), y(12f), x(20.2f), y(12f), p)
                    }
                    Icon.BACK -> {
                        path.moveTo(x(15f), y(5f)); path.lineTo(x(8f), y(12f)); path.lineTo(x(15f), y(19f))
                        canvas.drawPath(path, p)
                    }
                    Icon.FORWARD -> {
                        path.moveTo(x(9f), y(5f)); path.lineTo(x(16f), y(12f)); path.lineTo(x(9f), y(19f))
                        canvas.drawPath(path, p)
                    }
                    Icon.REFRESH -> {
                        val oval = RectF(x(4.5f), y(4.5f), x(19.5f), y(19.5f))
                        canvas.drawArc(oval, -40f, 290f, false, p)
                        path.moveTo(x(15f), y(4f)); path.lineTo(x(19.5f), y(4.5f)); path.lineTo(x(19f), y(9f))
                        canvas.drawPath(path, p)
                    }
                    Icon.PUZZLE -> {
                        canvas.drawRoundRect(RectF(x(5f), y(7f), x(19f), y(20f)), s * 0.1f, s * 0.1f, p)
                        canvas.drawCircle(x(12f), y(5.5f), s * 0.11f, p)
                    }
                    Icon.DESKTOP -> {
                        canvas.drawRoundRect(RectF(x(3f), y(4.5f), x(21f), y(16f)), s * 0.08f, s * 0.08f, p)
                        canvas.drawLine(x(12f), y(16f), x(12f), y(19.5f), p)
                        canvas.drawLine(x(8f), y(19.5f), x(16f), y(19.5f), p)
                    }
                    Icon.MOON -> {
                        val oval = RectF(x(4.5f), y(4.5f), x(19.5f), y(19.5f))
                        canvas.drawArc(oval, 40f, 260f, false, p)
                        path.moveTo(x(16.5f), y(7.5f)); path.quadTo(x(11f), y(12f), x(16.5f), y(16.5f))
                        canvas.drawPath(path, p)
                    }
                    Icon.BOOK -> {
                        canvas.drawRoundRect(RectF(x(4.5f), y(4f), x(19.5f), y(20f)), s * 0.08f, s * 0.08f, p)
                        canvas.drawLine(x(8.5f), y(8.5f), x(15.5f), y(8.5f), p)
                        canvas.drawLine(x(8.5f), y(12.5f), x(15.5f), y(12.5f), p)
                        canvas.drawLine(x(8.5f), y(16f), x(13f), y(16f), p)
                    }
                    Icon.SHARE -> {
                        canvas.drawCircle(x(18f), y(6f), s * 0.1f, p)
                        canvas.drawCircle(x(6f), y(12f), s * 0.1f, p)
                        canvas.drawCircle(x(18f), y(18f), s * 0.1f, p)
                        canvas.drawLine(x(8.2f), y(10.9f), x(15.8f), y(7.1f), p)
                        canvas.drawLine(x(8.2f), y(13.1f), x(15.8f), y(16.9f), p)
                    }
                    Icon.COPY -> {
                        canvas.drawRoundRect(RectF(x(9f), y(9f), x(20f), y(20f)), s * 0.08f, s * 0.08f, p)
                        canvas.drawRoundRect(RectF(x(4f), y(4f), x(15f), y(15f)), s * 0.08f, s * 0.08f, p)
                    }
                    Icon.PRINT -> {
                        canvas.drawLine(x(7f), y(8f), x(7f), y(4f), p)
                        canvas.drawLine(x(7f), y(4f), x(17f), y(4f), p)
                        canvas.drawLine(x(17f), y(4f), x(17f), y(8f), p)
                        canvas.drawRoundRect(RectF(x(4f), y(8f), x(20f), y(16f)), s * 0.08f, s * 0.08f, p)
                        canvas.drawRoundRect(RectF(x(7f), y(14f), x(17f), y(20f)), s * 0.05f, s * 0.05f, p)
                    }
                    Icon.SHIELD -> {
                        path.moveTo(x(12f), y(3f)); path.lineTo(x(20f), y(6.5f)); path.lineTo(x(19f), y(13.5f))
                        path.quadTo(x(12f), y(21f), x(12f), y(21f))
                        path.quadTo(x(5f), y(13.5f), x(5f), y(13.5f))
                        path.lineTo(x(4f), y(6.5f)); path.close()
                        canvas.drawPath(path, p)
                    }
                    Icon.CAMERA -> {
                        canvas.drawRoundRect(RectF(x(3.5f), y(7f), x(20.5f), y(19f)), s * 0.1f, s * 0.1f, p)
                        canvas.drawCircle(x(12f), y(13f), s * 0.17f, p)
                        canvas.drawLine(x(8.5f), y(7f), x(10f), y(4.5f), p)
                        canvas.drawLine(x(10f), y(4.5f), x(14f), y(4.5f), p)
                        canvas.drawLine(x(14f), y(4.5f), x(15.5f), y(7f), p)
                    }
                }
            }

            override fun setAlpha(alpha: Int) { p.alpha = alpha; fill.alpha = alpha }
            override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf; fill.colorFilter = cf }
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
    }
}
