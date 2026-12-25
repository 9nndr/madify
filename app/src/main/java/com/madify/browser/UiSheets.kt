package com.madify.browser

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.SimpleDateFormat
import java.util.*

/**
 * Custom Madify-styled BottomSheet panels (replaces plain AlertDialogs).
 * Fully theme-aware (12 gradients + Dark/Light/AMOLED) and RTL-aware (6 languages).
 */
class UiSheets(
    private val activity: Activity,
    private val store: BrowserStore,
    private val downloader: MadifyDownloader,
    private val onThemeChanged: () -> Unit,
    private val onOpenUrl: (String) -> Unit,
    private val onNewTab: () -> Unit,
    private val onNewEmber: () -> Unit,
    private val onSwitchTab: (Int) -> Unit,
    private val onCloseTab: (Int) -> Unit,
    private val onTogglePin: (Int) -> Unit,
    private val onSleepOthers: () -> Unit,
    private val onBookmarkPage: () -> Unit,
    private val onFindInPage: () -> Unit,
    private val onTranslate: () -> Unit,
    private val onZoomChange: (Int) -> Unit,
    private val getTabs: () -> List<BrowserTab>,
    private val getActiveTabIndex: () -> Int,
    private val getCurrentZoom: () -> Int,
    private val getDetectedMedia: () -> List<String>,
    private val getUsedMb: () -> Long,
    private val getFreeRamMb: () -> Long
) {
    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt()
    private fun pal(): Palette = ThemeRegistry.palette(activity, store.settings.mode, store.settings.accent)
    private fun theme(): MadifyTheme = ThemeRegistry.themeAt(store.settings.accent)

    private fun newSheet(): Pair<BottomSheetDialog, LinearLayout> {
        val p = pal()
        val dialog = BottomSheetDialog(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (LangManager.isRtl()) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setPadding(dp(16), dp(12), dp(16), dp(20))
            background = GradientDrawable().apply {
                setColor(p.surface)
                cornerRadii = floatArrayOf(dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat(), 0f, 0f, 0f, 0f)
            }
        }
        val handle = View(activity).apply {
            background = GradientDrawable().apply { setColor(p.border); cornerRadius = dp(3).toFloat() }
        }
        root.addView(handle, LinearLayout.LayoutParams(dp(42), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(12)
        })
        dialog.setContentView(root)
        return dialog to root
    }

    private fun gradientCard(start: Int, end: Int, radiusDp: Int = 14): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
            cornerRadius = dp(radiusDp).toFloat()
        }

    private fun cardBg(color: Int, borderColor: Int? = null, radiusDp: Int = 14): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (borderColor != null) setStroke(dp(1), borderColor)
        }

    private fun titleText(text: String, sizeSp: Float = 18f, color: Int = pal().text, bold: Boolean = true): TextView =
        TextView(activity).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun gradButton(label: String, onClick: () -> Unit): TextView {
        val t = theme()
        return TextView(activity).apply {
            text = label
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(11), dp(16), dp(11))
            background = gradientCard(t.start, t.end, 14)
            setOnClickListener { onClick() }
        }
    }

    private fun chip(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        val p = pal(); val t = theme()
        return TextView(activity).apply {
            text = label
            textSize = 12f
            setTextColor(if (selected) Color.WHITE else p.text)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = if (selected) gradientCard(t.start, t.end, 16) else cardBg(p.card, p.border, 16)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }

    // -------------------------------------------------------------------------
    // Main Menu Sheet (Gradient Banner + Action Tiles + Zoom Row)
    // -------------------------------------------------------------------------
    fun showMainMenu() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()

        val banner = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = gradientCard(t.start, t.end, 16)
        }
        banner.addView(titleText("Madify  v1.2.1", 17f, Color.WHITE), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        banner.addView(titleText(store.activeProfile, 12f, 0xEEFFFFFF.toInt(), false))
        root.addView(banner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        val tileRow1 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val tiles1 = listOf(
            "＋\n${LangManager.tr("Tab baru")}" to { dialog.dismiss(); onNewTab() },
            "🔥\n${LangManager.tr("Tab Bara")}" to { dialog.dismiss(); onNewEmber() },
            "★\n${LangManager.tr("Bookmark")}" to { dialog.dismiss(); showBookmarks() },
            "◷\n${LangManager.tr("Riwayat")}" to { dialog.dismiss(); showHistory() }
        )
        tiles1.forEach { (lbl, act) ->
            tileRow1.addView(quickTile(lbl, p, act), LinearLayout.LayoutParams(0, dp(68), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(tileRow1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val tileRow2 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val tiles2 = listOf(
            "↓\n${LangManager.tr("Unduhan")}" to { dialog.dismiss(); showDownloads() },
            "⌕\n${LangManager.tr("Cari di halaman")}" to { dialog.dismiss(); onFindInPage() },
            "文A\n${LangManager.tr("Terjemahkan")}" to { dialog.dismiss(); onTranslate() },
            "⚙\n${LangManager.tr("Pengaturan")}" to { dialog.dismiss(); showSettings() }
        )
        tiles2.forEach { (lbl, act) ->
            tileRow2.addView(quickTile(lbl, p, act), LinearLayout.LayoutParams(0, dp(68), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(tileRow2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        // Bookmark current page row
        val starBtn = TextView(activity).apply {
            text = "★  ${LangManager.tr("Bookmark halaman")}"
            textSize = 14f
            setTextColor(p.text)
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = cardBg(p.card, p.border, 12)
            setOnClickListener { dialog.dismiss(); onBookmarkPage() }
        }
        root.addView(starBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        // Zoom Row
        val zoomRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = cardBg(p.card, p.border, 12)
        }
        val zoomLabel = titleText("${getCurrentZoom()}%", 14f, p.text)
        zoomRow.addView(titleText("Zoom", 13f, p.dim, false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        zoomRow.addView(chip("−", false) { onZoomChange(-15); zoomLabel.text = "${getCurrentZoom()}%" })
        zoomRow.addView(zoomLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8); marginEnd = dp(8) })
        zoomRow.addView(chip("+", false) { onZoomChange(+15); zoomLabel.text = "${getCurrentZoom()}%" })
        root.addView(zoomRow)
        dialog.show()
    }

    private fun quickTile(label: String, p: Palette, onClick: () -> Unit): TextView = TextView(activity).apply {
        text = label
        textSize = 11.5f
        setTextColor(p.text)
        gravity = Gravity.CENTER
        background = cardBg(p.card, p.border, 12)
        setOnClickListener { onClick() }
    }

    // -------------------------------------------------------------------------
    // Fire Meter Sheet (Live RAM Gauge + Ceiling + Sleep All + Awake Sites)
    // -------------------------------------------------------------------------
    fun showFireMeter() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()
        val used = getUsedMb()
        val free = getFreeRamMb()
        val limit = store.settings.memLimitMb

        root.addView(titleText("🔥  ${LangManager.tr("Pemakaian memori")}", 18f, p.text))
        root.addView(titleText(LangManager.holdUnits("$used MB / ${if (limit > 0) "$limit MB" else "∞"}  ·  Free: $free MB"), 13f, p.dim, false).apply {
            setPadding(0, dp(4), 0, dp(12))
        })

        val gauge = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = if (limit > 0) ((used * 100L) / limit).toInt().coerceIn(4, 100) else 25
            progressDrawable = gradientCard(t.start, t.end, 6)
        }
        root.addView(gauge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)).apply { bottomMargin = dp(16) })

        root.addView(titleText(LangManager.tr("Batas memori"), 13f, p.dim, false).apply { setPadding(0, 0, 0, dp(8)) })
        val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0L to "∞", 500L to "500 MB", 800L to "800 MB", 1500L to "1500 MB").forEach { (mb, lbl) ->
            chipRow.addView(chip(lbl, store.settings.memLimitMb == mb) {
                store.settings.memLimitMb = mb; store.saveSettings(); dialog.dismiss(); showFireMeter()
            })
        }
        root.addView(chipRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })

        root.addView(gradButton("💤  ${LangManager.tr("Tidurkan semua tab lain sekarang, tanpa menutupnya")}") {
            onSleepOthers(); dialog.dismiss()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // Tab Switcher Sheet (Normal / Pinned / Sleeping / Ember Countdown)
    // -------------------------------------------------------------------------
    fun showTabs() {
        val (dialog, root) = newSheet()
        val p = pal()
        val list = getTabs()
        val activeIdx = getActiveTabIndex()

        val header = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(titleText("${LangManager.tr("Tab baru")} (${list.size})", 18f, p.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(chip("🔥 ${LangManager.tr("Tab Bara")}", false) { dialog.dismiss(); onNewEmber() })
        header.addView(chip("＋", true) { dialog.dismiss(); onNewTab() })
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        list.forEachIndexed { idx, tab ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = if (idx == activeIdx) cardBg(p.card, theme().start, 14) else cardBg(p.card, p.border, 14)
                setOnClickListener { dialog.dismiss(); onSwitchTab(idx) }
            }
            val badge = when {
                tab.isEmber -> {
                    val leftMin = ((tab.emberExpiresAt - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
                    "🔥 ${leftMin}m "
                }
                tab.pinned -> "📌 "
                tab.sleeping -> "💤 "
                else -> ""
            }
            val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            info.addView(titleText("$badge${tab.title}", 14f, p.text))
            info.addView(titleText(tab.url, 11f, p.dim, false).apply { maxLines = 1 })
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(activity).apply {
                text = "📌"; textSize = 15f; setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener { onTogglePin(idx); dialog.dismiss(); showTabs() }
            })
            row.addView(TextView(activity).apply {
                text = "✕"; textSize = 16f; setTextColor(p.dim); setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener { onCloseTab(idx); dialog.dismiss(); if (getTabs().isNotEmpty()) showTabs() }
            })
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // Full 9-Section Settings Sheet (Matches Madify UI)
    // -------------------------------------------------------------------------
    fun showSettings(initialSection: Int = 0) {
        val (dialog, root) = newSheet()
        val p = pal()
        val sectionKeys = listOf("Tampilan", "Khas Madify", "Performa", "Privasi", "Umum", "Akun", "DNS", "Tentang")
        var current = initialSection.coerceIn(0, sectionKeys.lastIndex)

        root.addView(titleText("⚙  ${LangManager.tr("Pengaturan")}", 19f, p.text).apply { setPadding(0, 0, 0, dp(10)) })

        val tabScroll = HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false }
        val tabRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val bodyContainer = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun renderTabs() {
            tabRow.removeAllViews()
            sectionKeys.forEachIndexed { idx, key ->
                tabRow.addView(chip(LangManager.tr(key), idx == current) {
                    current = idx
                    renderTabs()
                    renderBody(bodyContainer, current, dialog)
                })
            }
        }

        renderTabs()
        tabScroll.addView(tabRow)
        root.addView(tabScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        val bodyScroll = ScrollView(activity)
        bodyScroll.addView(bodyContainer)
        renderBody(bodyContainer, current, dialog)
        root.addView(bodyScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380)))
        dialog.show()
    }

    private fun renderBody(box: LinearLayout, section: Int, dialog: BottomSheetDialog) {
        box.removeAllViews()
        val p = pal()
        when (section) {
            0 -> { // Appearance: 12 themes, 4 modes, 6 wallpapers
                box.addView(titleText("12 Themes", 13f, p.dim, false).apply { setPadding(0, 0, 0, dp(8)) })
                for (rowIdx in 0..2) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (colIdx in 0..3) {
                        val idx = rowIdx * 4 + colIdx
                        val th = ThemeRegistry.THEMES[idx]
                        val swatch = TextView(activity).apply {
                            text = if (store.settings.accent == idx) "✓ ${th.name}" else th.name
                            textSize = 11f
                            setTextColor(Color.WHITE)
                            gravity = Gravity.CENTER
                            background = gradientCard(th.start, th.end, 12)
                            setOnClickListener {
                                store.settings.accent = idx; store.saveSettings(); onThemeChanged()
                                dialog.dismiss(); showSettings(0)
                            }
                        }
                        row.addView(swatch, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(6); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }

                box.addView(titleText("Mode", 13f, p.dim, false).apply { setPadding(0, dp(10), 0, dp(8)) })
                val modeRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf("System", "Dark", "Light", "AMOLED").forEachIndexed { idx, lbl ->
                    modeRow.addView(chip(lbl, store.settings.mode == idx) {
                        store.settings.mode = idx; store.saveSettings(); onThemeChanged()
                        dialog.dismiss(); showSettings(0)
                    })
                }
                box.addView(modeRow)

                box.addView(titleText("Wallpaper (6 Procedural)", 13f, p.dim, false).apply { setPadding(0, dp(12), 0, dp(8)) })
                val currentWall = store.settings.wallpaper.removePrefix("tema:").toIntOrNull() ?: 0
                for (r in 0..1) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        row.addView(chip(ThemeRegistry.WALLPAPER_NAMES[idx], currentWall == idx) {
                            store.settings.wallpaper = "tema:$idx"; store.saveSettings(); onThemeChanged()
                            dialog.dismiss(); showSettings(0)
                        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }
            }
            1 -> { // Khas Madify: Ember burn time, Live Crater
                box.addView(titleText(LangManager.tr("Tab Bara: waktu hangus"), 14f, p.text).apply { setPadding(0, 0, 0, dp(8)) })
                val burnRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(5L, 10L, 30L, 60L).forEach { m ->
                    burnRow.addView(chip("$m min", store.settings.burnMin == m) {
                        store.settings.burnMin = m; store.saveSettings(); renderBody(box, 1, dialog)
                    })
                }
                box.addView(burnRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })
                box.addView(toggleRow("Living Crater (Time & RAM reactive)", store.settings.liveWall) {
                    store.settings.liveWall = it; store.saveSettings(); onThemeChanged()
                })
            }
            2 -> { // Performance
                box.addView(titleText(LangManager.tr("Batas memori"), 14f, p.text).apply { setPadding(0, 0, 0, dp(8)) })
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(0L to "∞", 500L to "500 MB", 800L to "800 MB", 1500L to "1500 MB").forEach { (mb, lbl) ->
                    row.addView(chip(lbl, store.settings.memLimitMb == mb) {
                        store.settings.memLimitMb = mb; store.saveSettings(); renderBody(box, 2, dialog)
                    })
                }
                box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
                box.addView(toggleRow("Restore tabs on startup", store.settings.restore) {
                    store.settings.restore = it; store.saveSettings()
                })
            }
            3 -> { // Privacy
                box.addView(toggleRow(LangManager.tr("Blokir iklan dan pelacak"), store.settings.adblock) {
                    store.settings.adblock = it; store.saveSettings()
                })
                box.addView(toggleRow("Block media autoplay", store.settings.noAutoplay) {
                    store.settings.noAutoplay = it; store.saveSettings()
                })
                box.addView(gradButton(LangManager.tr("Hapus riwayat")) {
                    store.history.clear(); store.saveHistory()
                    Toast.makeText(activity, LangManager.tr("Hapus semua"), Toast.LENGTH_SHORT).show()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            }
            4 -> { // General: Language & Search engine
                box.addView(titleText(LangManager.tr("Bahasa"), 14f, p.text).apply { setPadding(0, 0, 0, dp(8)) })
                for (r in 0..1) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        row.addView(chip(LangManager.LANGS[idx].first, store.settings.lang == idx) {
                            store.settings.lang = idx; LangManager.set(idx); store.saveSettings(); onThemeChanged()
                            dialog.dismiss(); showSettings(4)
                        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }
                box.addView(titleText(LangManager.tr("Mesin pencari"), 14f, p.text).apply { setPadding(0, dp(12), 0, dp(8)) })
                val engRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                BrowserStore.ENGINES.take(3).forEachIndexed { idx, (name, _) ->
                    engRow.addView(chip(name, store.settings.engine == idx) {
                        store.settings.engine = idx; store.saveSettings(); onThemeChanged(); renderBody(box, 4, dialog)
                    })
                }
                box.addView(engRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                val engRow2 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                BrowserStore.ENGINES.drop(3).forEachIndexed { i, (name, _) ->
                    val idx = i + 3
                    engRow2.addView(chip(name, store.settings.engine == idx) {
                        store.settings.engine = idx; store.saveSettings(); onThemeChanged(); renderBody(box, 4, dialog)
                    })
                }
                box.addView(engRow2)
            }
            5 -> { // Account / Profiles
                box.addView(titleText(LangManager.tr("Profil"), 14f, p.text).apply { setPadding(0, 0, 0, dp(8)) })
                store.profiles.forEach { prof ->
                    val item = TextView(activity).apply {
                        text = if (prof == store.activeProfile) "✓  $prof" else "○  $prof"
                        textSize = 14f
                        setTextColor(p.text)
                        setPadding(dp(14), dp(11), dp(14), dp(11))
                        background = cardBg(p.card, if (prof == store.activeProfile) theme().start else p.border, 12)
                        setOnClickListener {
                            store.switchProfile(prof); onThemeChanged(); dialog.dismiss(); showSettings(5)
                        }
                    }
                    box.addView(item, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
                val newName = EditText(activity).apply {
                    hint = LangManager.tr("Profil baru"); setTextColor(p.text); setHintTextColor(p.dim)
                    setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.card, p.border, 12)
                }
                box.addView(newName, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(8) })
                box.addView(gradButton(LangManager.tr("Simpan")) {
                    val n = newName.text.toString().trim()
                    if (n.isNotEmpty()) { store.switchProfile(n); onThemeChanged(); renderBody(box, 5, dialog) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            6 -> { // DNS (DoH)
                ThemeRegistry.DNS_PRESETS.forEachIndexed { idx, preset ->
                    val row = TextView(activity).apply {
                        text = "${if (store.settings.dns == idx) "✓ " else ""}${preset.name}  ·  ${preset.desc}"
                        textSize = 13f
                        setTextColor(p.text)
                        setPadding(dp(14), dp(10), dp(14), dp(10))
                        background = cardBg(p.card, if (store.settings.dns == idx) theme().start else p.border, 12)
                        setOnClickListener {
                            store.settings.dns = idx; store.saveSettings(); renderBody(box, 6, dialog)
                        }
                    }
                    box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
                box.addView(gradButton("Open Android Private DNS") {
                    runCatching { activity.startActivity(Intent(AndroidSettings.ACTION_WIRELESS_SETTINGS)) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
            7 -> { // About
                box.addView(titleText("Madify Android v1.2.1", 17f, p.text))
                box.addView(titleText("Clean-room Android replica built with replica-skill.\nEngine: Android Chromium WebView\nThemes: 12 exact gradients from Madify-Source\nWallpapers: 6 procedural fbm shaders\nLanguages: 6 (incl. Arabic RTL)\nAdblock: ${BrowserStore.BLOCKED.size} domains", 13f, p.dim, false).apply {
                    setPadding(0, dp(8), 0, dp(8))
                })
            }
        }
    }

    private fun toggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
        val p = pal()
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = cardBg(p.card, p.border, 12)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            addView(titleText(label, 13.5f, p.text, false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Switch(activity).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            })
        }
    }

    // -------------------------------------------------------------------------
    // Bookmarks, History & Internal Resumable Downloads Sheets
    // -------------------------------------------------------------------------
    fun showBookmarks() {
        val (dialog, root) = newSheet()
        val p = pal()
        root.addView(titleText("★  ${LangManager.tr("Bookmark")} (${store.bookmarks.size})", 18f, p.text).apply { setPadding(0, 0, 0, dp(10)) })
        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        store.bookmarks.forEachIndexed { idx, bm ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = cardBg(p.card, p.border, 12)
                setOnClickListener { dialog.dismiss(); onOpenUrl(bm.url) }
            }
            val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            info.addView(titleText(bm.title.ifBlank { bm.url }, 14f, p.text))
            info.addView(titleText(bm.url, 11f, p.dim, false).apply { maxLines = 1 })
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(TextView(activity).apply {
                text = "✕"; textSize = 15f; setTextColor(p.dim); setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener { store.bookmarks.removeAt(idx); store.saveBookmarks(); dialog.dismiss(); showBookmarks() }
            })
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        dialog.show()
    }

    fun showHistory() {
        val (dialog, root) = newSheet()
        val p = pal()
        val hdr = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(titleText("◷  ${LangManager.tr("Riwayat")} (${store.history.size})", 18f, p.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hdr.addView(chip(LangManager.tr("Hapus semua"), false) { store.history.clear(); store.saveHistory(); dialog.dismiss() })
        root.addView(hdr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val fmt = SimpleDateFormat("HH:mm · d MMM", Locale.getDefault())
        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        store.history.take(80).forEach { v ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = cardBg(p.card, p.border, 12)
                setOnClickListener { dialog.dismiss(); onOpenUrl(v.url) }
            }
            row.addView(titleText(v.title, 13.5f, p.text))
            row.addView(titleText("${fmt.format(Date(v.time * 1000L))}  ·  ${v.url}", 11f, p.dim, false).apply { maxLines = 1 })
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        dialog.show()
    }

    fun showDownloads() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()
        root.addView(titleText("↓  ${LangManager.tr("Unduhan")}", 18f, p.text).apply { setPadding(0, 0, 0, dp(10)) })

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun render() {
            col.removeAllViews()
            if (downloader.items.isEmpty() && getDetectedMedia().isEmpty()) {
                col.addView(titleText("No downloads yet.", 13f, p.dim, false).apply { setPadding(dp(4), dp(16), dp(4), dp(16)) })
            }
            downloader.items.forEach { item ->
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = cardBg(p.card, p.border, 12)
                }
                card.addView(titleText(item.fileName, 13.5f, p.text))
                val meta = "${MadifyDownloader.fmtSize(item.doneBytes)} / ${MadifyDownloader.fmtSize(item.totalBytes)}" +
                    if (item.state == DlState.RUNNING) " · ${MadifyDownloader.fmtSize(item.speedBps)}/s · ETA ${item.etaText()}" else " · ${item.state.name}"
                card.addView(titleText(LangManager.holdUnits(meta), 11.5f, p.dim, false).apply { setPadding(0, dp(2), 0, dp(6)) })
                card.addView(ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100; progress = item.progress(); progressDrawable = gradientCard(t.start, t.end, 4)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)).apply { bottomMargin = dp(8) })
                val btns = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                if (item.state == DlState.RUNNING) {
                    btns.addView(chip("Pause", false) { downloader.pause(item) })
                } else if (item.state == DlState.PAUSED || item.state == DlState.FAILED) {
                    btns.addView(chip("Resume", true) { downloader.resume(item) })
                }
                btns.addView(chip(LangManager.tr("Hapus"), false) { downloader.remove(item) })
                card.addView(btns)
                col.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
            val media = getDetectedMedia()
            if (media.isNotEmpty()) {
                col.addView(titleText("Detected Media / HLS (${media.size})", 13f, p.accent).apply { setPadding(0, dp(8), 0, dp(6)) })
                media.forEach { url ->
                    val btn = TextView(activity).apply {
                        text = "↓  ${url.takeLast(48)}"
                        textSize = 12f; setTextColor(p.text)
                        setPadding(dp(12), dp(9), dp(12), dp(9))
                        background = cardBg(p.card, theme().start, 10)
                        setOnClickListener {
                            downloader.start(url, "media_${System.currentTimeMillis()}.mp4")
                            render()
                        }
                    }
                    col.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
            }
        }
        render()
        downloader.onUpdate = { activity.runOnUiThread { if (dialog.isShowing) render() } }
        dialog.setOnDismissListener { downloader.onUpdate = null }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        dialog.show()
    }
}
