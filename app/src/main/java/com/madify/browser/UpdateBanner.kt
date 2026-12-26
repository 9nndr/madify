package com.madify.browser

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The in-app update card.
 *
 * It is a strip between the top bar and the page, never a popup: the app stays usable while it
 * is there, and ignoring it costs nothing. Arabic, because the app is Arabic first.
 *
 * States: idle (an update is known) -> downloading -> (needs permission) -> ready.
 * The last step is always Android's own confirmation dialog, and the card says so.
 */
class UpdateBanner(
    private val activity: Activity,
    private val updater: Updater,
    private val paletteProvider: () -> Palette
) : LinearLayout(activity) {

    private val titleView = TextView(activity)
    private val detailView = TextView(activity)
    private val actionView = TextView(activity)
    private val cancelView = TextView(activity)

    private var release: UpdateRelease? = null
    private var cancelFlag: AtomicBoolean? = null
    private var lastFile: java.io.File? = null
    private var state = STATE_IDLE

    companion object {
        private const val STATE_IDLE = 0
        private const val STATE_DOWNLOADING = 1
        private const val STATE_PERMISSION = 2
        private const val STATE_READY = 3
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(9), dp(10), dp(9))
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        visibility = View.GONE

        val col = LinearLayout(activity).apply { orientation = VERTICAL }
        titleView.apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        detailView.apply {
            textSize = 11f
            setTextColor(0xCCFFFFFF.toInt())
        }
        col.addView(titleView)
        col.addView(detailView)
        addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        actionView.apply {
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            setOnClickListener { onAction() }
        }
        cancelView.apply {
            text = "إلغاء"
            textSize = 11.5f
            setTextColor(0xBBFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(7), dp(4), dp(7))
            visibility = View.GONE
            setOnClickListener { cancelFlag?.set(true) }
        }
        addView(actionView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
        addView(cancelView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        applyPalette()
    }

    fun applyPalette() {
        val p = paletteProvider()
        background = GradientDrawable().apply {
            setColor(p.card)
            setStroke(dp(1), p.accent)
        }
        actionView.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(ThemeRegistry.themeAt(0).start, ThemeRegistry.themeAt(0).end)).apply {
            cornerRadius = dp(14).toFloat()
        }
        detailView.setTextColor(p.dim)
        titleView.setTextColor(p.text)
    }

    fun showRelease(r: UpdateRelease) {
        release = r
        state = STATE_IDLE
        titleView.text = "تحديث متاح · ${r.versionName}"
        detailView.text = "${sizeText(r.sizeBytes)} · أندرويد يطلب تأكيدك قبل التثبيت"
        actionView.text = "تحديث"
        actionView.visibility = View.VISIBLE
        cancelView.visibility = View.GONE
        applyPalette()
        visibility = View.VISIBLE
    }

    fun hide() {
        cancelFlag?.set(true)
        visibility = View.GONE
    }

    /** Start the download as if the card's action had been tapped (used from Settings). */
    fun beginDownload() {
        if (visibility != View.VISIBLE) return
        onAction()
    }

    private fun onAction() {
        val r = release ?: return
        when (state) {
            STATE_IDLE -> {
                if (!updater.canInstall()) { showPermission(); return }
                startDownload(r)
            }
            STATE_PERMISSION -> {
                updater.openUnknownSourcesSettings()
                state = STATE_IDLE
                actionView.text = "تحديث"
                detailView.text = "بعد السماح، اضغط تحديث مرة أخرى"
            }
            STATE_READY -> {
                val f = lastFile ?: return
                if (!updater.install(f)) {
                    titleView.text = "تعذّر فتح المثبّت"
                    detailView.text = "جرّب مرة أخرى من الإعدادات"
                }
            }
        }
    }

    private fun startDownload(r: UpdateRelease) {
        state = STATE_DOWNLOADING
        val flag = AtomicBoolean(false)
        cancelFlag = flag
        titleView.text = "جارٍ تنزيل التحديث…"
        detailView.text = "0%"
        actionView.visibility = View.GONE
        cancelView.visibility = View.VISIBLE
        updater.download(
            r, flag,
            onProgress = { pct ->
                activity.runOnUiThread {
                    if (state == STATE_DOWNLOADING) {
                        detailView.text = "$pct%"
                    }
                }
            },
            onDone = { file ->
                activity.runOnUiThread {
                    lastFile = file
                    state = STATE_READY
                    cancelView.visibility = View.GONE
                    actionView.visibility = View.VISIBLE
                    actionView.text = "تثبيت"
                    titleView.text = "التحديث جاهز"
                    detailView.text = "أكمل التثبيت من نافذة أندرويد · ${sizeText(file.length())}"
                    if (!updater.install(file)) {
                        titleView.text = "تعذّر فتح المثبّت"
                        detailView.text = "اضغط تثبيت للمحاولة مرة أخرى"
                    }
                }
            },
            onError = { msg ->
                activity.runOnUiThread {
                    if (msg == "cancelled") {
                        showRelease(r)
                    } else {
                        state = STATE_IDLE
                        cancelView.visibility = View.GONE
                        actionView.visibility = View.VISIBLE
                        actionView.text = "إعادة المحاولة"
                        titleView.text = "تعذّر التحديث"
                        detailView.text = msg
                    }
                }
            }
        )
    }

    private fun showPermission() {
        state = STATE_PERMISSION
        titleView.text = "السماح بالتثبيت مرة واحدة"
        detailView.text = "أندرويد يحتاج إلى إذن لتثبيت تحديث من داخل Madify"
        actionView.text = "فتح الإعدادات"
        actionView.visibility = View.VISIBLE
        cancelView.visibility = View.GONE
    }

    private fun sizeText(bytes: Long): String {
        if (bytes <= 0) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f ميجابايت", mb)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
