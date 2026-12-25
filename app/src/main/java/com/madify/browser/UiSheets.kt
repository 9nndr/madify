package com.madify.browser

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings as AndroidSettings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.SimpleDateFormat
import java.util.*

/**
 * Polished Madify BottomSheet panels with crisp VectorIcons, balanced RTL spacing,
 * symmetric grids, and full Arabic/multilingual labels.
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
    private fun rtl(): Boolean = LangManager.isRtl()

    private fun newSheet(): Pair<BottomSheetDialog, LinearLayout> {
        val p = pal()
        val dialog = BottomSheetDialog(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (rtl()) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setPadding(dp(16), dp(10), dp(16), dp(22))
            background = GradientDrawable().apply {
                setColor(p.surface)
                cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), 0f, 0f, 0f, 0f)
            }
        }
        val handle = View(activity).apply {
            background = GradientDrawable().apply { setColor(p.border); cornerRadius = dp(3).toFloat() }
        }
        root.addView(handle, LinearLayout.LayoutParams(dp(40), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14)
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

    private fun label(text: String, sizeSp: Float = 14f, color: Int = pal().text, bold: Boolean = false): TextView =
        TextView(activity).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }

    private fun iconView(icon: VectorIcons.Icon, color: Int, sizeDp: Int = 20): ImageView =
        ImageView(activity).apply {
            setImageDrawable(VectorIcons.drawable(activity, icon, color, sizeDp))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }

    private fun roundIconBtn(icon: VectorIcons.Icon, color: Int, bgColor: Int, borderColor: Int? = null, sizeDp: Int = 34, onClick: () -> Unit): FrameLayout =
        FrameLayout(activity).apply {
            background = cardBg(bgColor, borderColor, sizeDp / 2)
            addView(iconView(icon, color, 16), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
            setOnClickListener { onClick() }
        }

    private fun gradButton(text: String, onClick: () -> Unit): TextView {
        val t = theme()
        return TextView(activity).apply {
            this.text = text
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = gradientCard(t.start, t.end, 14)
            setOnClickListener { onClick() }
        }
    }

    private fun chip(text: String, selected: Boolean, centered: Boolean = false, onClick: () -> Unit): TextView {
        val p = pal(); val t = theme()
        return TextView(activity).apply {
            this.text = text
            textSize = 12f
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            gravity = if (centered) Gravity.CENTER else Gravity.CENTER_VERTICAL
            setTextColor(if (selected) Color.WHITE else p.text)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = if (selected) gradientCard(t.start, t.end, 14) else cardBg(p.card, p.border, 14)
            setOnClickListener { onClick() }
        }
    }

    private fun sheetHeader(icon: VectorIcons.Icon, title: String, accentColor: Int = pal().text): LinearLayout {
        val p = pal()
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(iconView(icon, accentColor, 20), LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
            addView(label(title, 18f, p.text, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    // -------------------------------------------------------------------------
    // Main Menu Sheet (Fixed banner spacing, crisp vector icons, balanced Zoom)
    // -------------------------------------------------------------------------
    fun showMainMenu() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()

        // Gradient ribbon header with clean profile pill on opposite side
        val banner = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = gradientCard(t.start, t.end, 16)
        }
        val brandBox = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(label("Madify", 17f, Color.WHITE, true))
            addView(label("v1.2.1", 11.5f, 0xDDFFFFFF.toInt(), false).apply {
                setPadding(dp(8), dp(2), dp(8), dp(2))
            })
        }
        val profilePill = label(store.activeProfile, 11.5f, Color.WHITE, true).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = cardBg(0x33000000, 0x44FFFFFF, 12)
        }
        banner.addView(brandBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        banner.addView(profilePill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(10)
        })
        root.addView(banner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        })

        // Uniform 4x2 tile grid with crisp vector icons
        val row1 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            Triple(VectorIcons.Icon.PLUS, LangManager.tr("Tab baru")) { dialog.dismiss(); onNewTab() },
            Triple(VectorIcons.Icon.FLAME, LangManager.tr("Tab Bara")) { dialog.dismiss(); onNewEmber() },
            Triple(VectorIcons.Icon.STAR, LangManager.tr("Bookmark")) { dialog.dismiss(); showBookmarks() },
            Triple(VectorIcons.Icon.HISTORY, LangManager.tr("Riwayat")) { dialog.dismiss(); showHistory() }
        ).forEachIndexed { idx, (ic, txt, act) ->
            row1.addView(menuTile(ic, txt, if (idx == 1) p.accent else p.text, p, act),
                LinearLayout.LayoutParams(0, dp(76), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(row1, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val row2 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            Triple(VectorIcons.Icon.DOWNLOAD, LangManager.tr("Unduhan")) { dialog.dismiss(); showDownloads() },
            Triple(VectorIcons.Icon.SEARCH, LangManager.tr("Cari di halaman")) { dialog.dismiss(); onFindInPage() },
            Triple(VectorIcons.Icon.TRANSLATE, LangManager.tr("Terjemahkan halaman")) { dialog.dismiss(); onTranslate() },
            Triple(VectorIcons.Icon.SETTINGS, LangManager.tr("Pengaturan")) { dialog.dismiss(); showSettings() }
        ).forEach { (ic, txt, act) ->
            row2.addView(menuTile(ic, txt, p.text, p, act),
                LinearLayout.LayoutParams(0, dp(76), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(row2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        // Bookmark current page full-width action row
        val starRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = cardBg(p.card, p.border, 14)
            setOnClickListener { dialog.dismiss(); onBookmarkPage() }
            addView(iconView(VectorIcons.Icon.STAR, p.accent, 18), LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(10) })
            addView(label(LangManager.tr("Bookmark halaman"), 13.5f, p.text, true))
        }
        root.addView(starRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        // Symmetric Zoom control bar
        val zoomRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(10), dp(8))
            background = cardBg(p.card, p.border, 14)
        }
        val zoomVal = label("${getCurrentZoom()}%", 14f, p.text, true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(52)
        }
        zoomRow.addView(label(LangManager.tr("Zoom"), 13.5f, p.dim, false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        zoomRow.addView(roundIconBtn(VectorIcons.Icon.MINUS, p.text, p.surface, p.border, 34) {
            onZoomChange(-15); zoomVal.text = "${getCurrentZoom()}%"
        })
        zoomRow.addView(zoomVal, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(6); marginEnd = dp(6)
        })
        zoomRow.addView(roundIconBtn(VectorIcons.Icon.PLUS, p.text, p.surface, p.border, 34) {
            onZoomChange(+15); zoomVal.text = "${getCurrentZoom()}%"
        })
        root.addView(zoomRow)
        dialog.show()
    }

    private fun menuTile(icon: VectorIcons.Icon, title: String, iconColor: Int, p: Palette, onClick: () -> Unit): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(10), dp(4), dp(8))
            background = cardBg(p.card, p.border, 14)
            setOnClickListener { onClick() }
            addView(iconView(icon, iconColor, 20), LinearLayout.LayoutParams(dp(22), dp(22)).apply { bottomMargin = dp(7) })
            addView(label(title, 10.5f, p.text, false).apply {
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
        }

    // -------------------------------------------------------------------------
    // Fire Meter Sheet
    // -------------------------------------------------------------------------
    fun showFireMeter() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()
        val used = getUsedMb()
        val free = getFreeRamMb()
        val limit = store.settings.memLimitMb

        root.addView(sheetHeader(VectorIcons.Icon.FLAME, LangManager.tr("Pemakaian memori"), p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        root.addView(label(LangManager.holdUnits("$used MB / ${if (limit > 0) "$limit MB" else "∞"}  ·  RAM: $free MB"), 12.5f, p.dim).apply {
            setPadding(0, 0, 0, dp(12))
        })

        val gauge = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = if (limit > 0) ((used * 100L) / limit).toInt().coerceIn(5, 100) else 25
            progressDrawable = gradientCard(t.start, t.end, 6)
        }
        root.addView(gauge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)).apply { bottomMargin = dp(16) })

        root.addView(label(LangManager.tr("Batas memori"), 12.5f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
        val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0L to "∞", 500L to "500 MB", 800L to "800 MB", 1500L to "1500 MB").forEach { (mb, lbl) ->
            chipRow.addView(chip(lbl, store.settings.memLimitMb == mb, true) {
                store.settings.memLimitMb = mb; store.saveSettings(); dialog.dismiss(); showFireMeter()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(chipRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })

        root.addView(gradButton(LangManager.tr("Tidurkan semua tab lain sekarang, tanpa menutupnya")) {
            onSleepOthers(); dialog.dismiss()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // Tab Switcher Sheet (Fixed header title + uniform circular icon actions)
    // -------------------------------------------------------------------------
    fun showTabs() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()
        val list = getTabs()
        val activeIdx = getActiveTabIndex()

        val header = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tabsTitle = if (rtl()) "التبويبات (${list.size})" else "Tabs (${list.size})"
        header.addView(label(tabsTitle, 18f, p.text, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val emberBtn = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(12), dp(6))
            background = cardBg(p.card, p.border, 18)
            setOnClickListener { dialog.dismiss(); onNewEmber() }
            addView(iconView(VectorIcons.Icon.FLAME, p.accent, 15), LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(5) })
            addView(label(LangManager.tr("Tab Bara"), 11.5f, p.text, true))
        }
        header.addView(emberBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)).apply { marginEnd = dp(8) })
        header.addView(FrameLayout(activity).apply {
            background = gradientCard(t.start, t.end, 17)
            addView(iconView(VectorIcons.Icon.PLUS, Color.WHITE, 18), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            setOnClickListener { dialog.dismiss(); onNewTab() }
        }, LinearLayout.LayoutParams(dp(34), dp(34)))
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        list.forEachIndexed { idx, tab ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10))
                background = if (idx == activeIdx) cardBg(p.card, t.start, 14) else cardBg(p.card, p.border, 14)
                setOnClickListener { dialog.dismiss(); onSwitchTab(idx) }
            }
            val leadIcon = when {
                tab.isEmber -> VectorIcons.Icon.FLAME
                tab.pinned -> VectorIcons.Icon.PIN
                else -> VectorIcons.Icon.GLOBE
            }
            val leadColor = if (tab.isEmber || tab.pinned) p.accent else p.dim
            row.addView(FrameLayout(activity).apply {
                background = cardBg(p.surface, p.border, 10)
                addView(iconView(leadIcon, leadColor, 16), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })

            val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            val sub = if (tab.isEmber) {
                val leftMin = ((tab.emberExpiresAt - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
                "${tab.url}  ·  ${leftMin}m"
            } else tab.url
            info.addView(label(tab.title, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
            info.addView(label(sub, 11f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            row.addView(roundIconBtn(VectorIcons.Icon.PIN, if (tab.pinned) p.accent else p.dim, p.surface, p.border, 30) {
                onTogglePin(idx); dialog.dismiss(); showTabs()
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(6) })
            row.addView(roundIconBtn(VectorIcons.Icon.CLOSE, p.dim, p.surface, p.border, 30) {
                onCloseTab(idx); dialog.dismiss(); if (getTabs().isNotEmpty()) showTabs()
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(6) })

            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(340)))
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // Settings Sheet (Localized labels, even full-width chips, balanced RTL)
    // -------------------------------------------------------------------------
    fun showSettings(initialSection: Int = 0) {
        val (dialog, root) = newSheet()
        val p = pal()
        val sectionKeys = listOf("Tampilan", "Khas Madify", "Performa", "Privasi", "Umum", "Akun", "DNS", "Tentang")
        var current = initialSection.coerceIn(0, sectionKeys.lastIndex)

        root.addView(sheetHeader(VectorIcons.Icon.SETTINGS, LangManager.tr("Pengaturan"), p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val tabScroll = HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false }
        val tabRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val bodyContainer = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun renderTabs() {
            tabRow.removeAllViews()
            sectionKeys.forEachIndexed { idx, key ->
                tabRow.addView(chip(LangManager.tr(key), idx == current) {
                    current = idx; renderTabs(); renderBody(bodyContainer, current, dialog)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            }
        }
        renderTabs()
        tabScroll.addView(tabRow)
        root.addView(tabScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })

        val bodyScroll = ScrollView(activity)
        bodyScroll.addView(bodyContainer)
        renderBody(bodyContainer, current, dialog)
        root.addView(bodyScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(390)))
        dialog.show()
    }

    private fun renderBody(box: LinearLayout, section: Int, dialog: BottomSheetDialog) {
        box.removeAllViews()
        val p = pal()
        when (section) {
            0 -> { // Appearance: localized labels + symmetric 4x3 themes + full-width modes + 3x2 wallpapers
                box.addView(label("${LangManager.tr("Tema")} (12)", 12.5f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                for (rowIdx in 0..2) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (colIdx in 0..3) {
                        val idx = rowIdx * 4 + colIdx
                        val th = ThemeRegistry.THEMES[idx]
                        val swatch = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER
                            background = gradientCard(th.start, th.end, 12)
                            setOnClickListener {
                                store.settings.accent = idx; store.saveSettings(); onThemeChanged()
                                dialog.dismiss(); showSettings(0)
                            }
                            if (store.settings.accent == idx) {
                                addView(iconView(VectorIcons.Icon.CHECK, Color.WHITE, 13), LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(3) })
                            }
                            addView(label(th.name, 11f, Color.WHITE, true))
                        }
                        row.addView(swatch, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }

                box.addView(label(LangManager.tr("Mode warna"), 12.5f, p.dim, true).apply { setPadding(0, dp(10), 0, dp(8)) })
                val modeLabels = if (rtl()) listOf("النظام", "داكن", "فاتح", "AMOLED") else listOf("System", "Dark", "Light", "AMOLED")
                val modeRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                modeLabels.forEachIndexed { idx, lbl ->
                    modeRow.addView(chip(lbl, store.settings.mode == idx, true) {
                        store.settings.mode = idx; store.saveSettings(); onThemeChanged()
                        dialog.dismiss(); showSettings(0)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                box.addView(modeRow)

                box.addView(label("${LangManager.tr("Wallpaper")} (6)", 12.5f, p.dim, true).apply { setPadding(0, dp(14), 0, dp(8)) })
                val currentWall = store.settings.wallpaper.removePrefix("tema:").toIntOrNull() ?: 0
                for (r in 0..1) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        row.addView(chip(ThemeRegistry.WALLPAPER_NAMES[idx], currentWall == idx, true) {
                            store.settings.wallpaper = "tema:$idx"; store.saveSettings(); onThemeChanged()
                            dialog.dismiss(); showSettings(0)
                        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }
            }
            1 -> {
                box.addView(label(LangManager.tr("Tab Bara: waktu hangus"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                val burnRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(5L, 10L, 30L, 60L).forEach { m ->
                    burnRow.addView(chip("$m min", store.settings.burnMin == m, true) {
                        store.settings.burnMin = m; store.saveSettings(); renderBody(box, 1, dialog)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                box.addView(burnRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
                box.addView(toggleRow("Living Crater (RAM & Time)", store.settings.liveWall) {
                    store.settings.liveWall = it; store.saveSettings(); onThemeChanged()
                })
            }
            2 -> {
                box.addView(label(LangManager.tr("Batas memori"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(0L to "∞", 500L to "500 MB", 800L to "800 MB", 1500L to "1500 MB").forEach { (mb, lbl) ->
                    row.addView(chip(lbl, store.settings.memLimitMb == mb, true) {
                        store.settings.memLimitMb = mb; store.saveSettings(); renderBody(box, 2, dialog)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
                box.addView(toggleRow(if (rtl()) "استعادة التبويبات عند الفتح" else "Restore tabs on startup", store.settings.restore) {
                    store.settings.restore = it; store.saveSettings()
                })
            }
            3 -> {
                box.addView(toggleRow(LangManager.tr("Blokir iklan dan pelacak"), store.settings.adblock) {
                    store.settings.adblock = it; store.saveSettings()
                })
                box.addView(toggleRow(if (rtl()) "منع التشغيل التلقائي للوسائط" else "Block media autoplay", store.settings.noAutoplay) {
                    store.settings.noAutoplay = it; store.saveSettings()
                })
                box.addView(gradButton(LangManager.tr("Hapus riwayat")) {
                    store.history.clear(); store.saveHistory()
                    Toast.makeText(activity, LangManager.tr("Hapus semua"), Toast.LENGTH_SHORT).show()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            }
            4 -> {
                box.addView(label(LangManager.tr("Bahasa"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                for (r in 0..1) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        row.addView(chip(LangManager.LANGS[idx].first, store.settings.lang == idx, true) {
                            store.settings.lang = idx; LangManager.set(idx); store.saveSettings(); onThemeChanged()
                            dialog.dismiss(); showSettings(4)
                        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }
                box.addView(label(LangManager.tr("Mesin pencari"), 13f, p.dim, true).apply { setPadding(0, dp(12), 0, dp(8)) })
                val engRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                BrowserStore.ENGINES.take(3).forEachIndexed { idx, (name, _) ->
                    engRow.addView(chip(name, store.settings.engine == idx, true) {
                        store.settings.engine = idx; store.saveSettings(); onThemeChanged(); renderBody(box, 4, dialog)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                box.addView(engRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                val engRow2 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                BrowserStore.ENGINES.drop(3).forEachIndexed { i, (name, _) ->
                    val idx = i + 3
                    engRow2.addView(chip(name, store.settings.engine == idx, true) {
                        store.settings.engine = idx; store.saveSettings(); onThemeChanged(); renderBody(box, 4, dialog)
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                box.addView(engRow2)
            }
            5 -> {
                box.addView(label(LangManager.tr("Profil"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                store.profiles.forEach { prof ->
                    val item = TextView(activity).apply {
                        text = prof
                        textSize = 14f; setTextColor(p.text)
                        setPadding(dp(14), dp(11), dp(14), dp(11))
                        background = cardBg(p.card, if (prof == store.activeProfile) theme().start else p.border, 12)
                        setOnClickListener { store.switchProfile(prof); onThemeChanged(); dialog.dismiss(); showSettings(5) }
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
            6 -> {
                ThemeRegistry.DNS_PRESETS.forEachIndexed { idx, preset ->
                    val row = TextView(activity).apply {
                        text = "${preset.name}  ·  ${preset.desc}"
                        textSize = 13f; setTextColor(p.text)
                        setPadding(dp(14), dp(10), dp(14), dp(10))
                        background = cardBg(p.card, if (store.settings.dns == idx) theme().start else p.border, 12)
                        setOnClickListener { store.settings.dns = idx; store.saveSettings(); renderBody(box, 6, dialog) }
                    }
                    box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
                box.addView(gradButton(if (rtl()) "فتح إعدادات Private DNS في أندرويد" else "Open Android Private DNS") {
                    runCatching { activity.startActivity(Intent(AndroidSettings.ACTION_WIRELESS_SETTINGS)) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
            7 -> {
                box.addView(label("Madify Android v1.2.1", 17f, p.text, true))
                box.addView(label("Engine: Android Chromium WebView\nThemes: 12 exact gradients from Madify-Source\nWallpapers: 6 procedural fbm shaders\nLanguages: 6 (incl. Arabic RTL)\nAdblock: ${BrowserStore.BLOCKED.size} domains", 13f, p.dim).apply {
                    setPadding(0, dp(8), 0, dp(8))
                })
            }
        }
    }

    private fun toggleRow(text: String, checked: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
        val p = pal()
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = cardBg(p.card, p.border, 12)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            addView(label(text, 13f, p.text, false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Switch(activity).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
            })
        }
    }

    // -------------------------------------------------------------------------
    // Bookmarks, History & Downloads Sheets
    // -------------------------------------------------------------------------
    fun showBookmarks() {
        val (dialog, root) = newSheet()
        val p = pal()
        root.addView(sheetHeader(VectorIcons.Icon.STAR, "${LangManager.tr("Bookmark")} (${store.bookmarks.size})", p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        store.bookmarks.forEachIndexed { idx, bm ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10))
                background = cardBg(p.card, p.border, 12)
                setOnClickListener { dialog.dismiss(); onOpenUrl(bm.url) }
            }
            val th = ThemeRegistry.themeAt((idx * 3 + store.settings.accent) % ThemeRegistry.THEMES.size)
            row.addView(label(bm.title.take(1).uppercase(), 14f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; background = gradientCard(th.start, th.end, 10)
            }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })

            val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            info.addView(label(bm.title.ifBlank { bm.url }, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
            info.addView(label(bm.url, 11f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(roundIconBtn(VectorIcons.Icon.CLOSE, p.dim, p.surface, p.border, 30) {
                store.bookmarks.removeAt(idx); store.saveBookmarks(); dialog.dismiss(); showBookmarks()
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(6) })
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        dialog.show()
    }

    fun showHistory() {
        val (dialog, root) = newSheet()
        val p = pal()
        val hdr = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(sheetHeader(VectorIcons.Icon.HISTORY, "${LangManager.tr("Riwayat")} (${store.history.size})", p.accent),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hdr.addView(chip(LangManager.tr("Hapus semua"), false) { store.history.clear(); store.saveHistory(); dialog.dismiss() })
        root.addView(hdr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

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
            row.addView(label(v.title, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
            row.addView(label("${fmt.format(Date(v.time * 1000L))}  ·  ${v.url}", 11f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        dialog.show()
    }

    fun showDownloads() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()
        root.addView(sheetHeader(VectorIcons.Icon.DOWNLOAD, LangManager.tr("Unduhan"), p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun render() {
            col.removeAllViews()
            if (downloader.items.isEmpty() && getDetectedMedia().isEmpty()) {
                col.addView(label(if (rtl()) "لا توجد تنزيلات حالياً" else "No downloads yet.", 13f, p.dim).apply {
                    gravity = Gravity.CENTER; setPadding(dp(12), dp(28), dp(12), dp(28))
                })
            }
            downloader.items.forEach { item ->
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = cardBg(p.card, p.border, 12)
                }
                card.addView(label(item.fileName, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
                val meta = "${MadifyDownloader.fmtSize(item.doneBytes)} / ${MadifyDownloader.fmtSize(item.totalBytes)}" +
                    if (item.state == DlState.RUNNING) " · ${MadifyDownloader.fmtSize(item.speedBps)}/s · ETA ${item.etaText()}" else " · ${item.state.name}"
                card.addView(label(LangManager.holdUnits(meta), 11.5f, p.dim).apply { setPadding(0, dp(3), 0, dp(6)) })
                card.addView(ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100; progress = item.progress(); progressDrawable = gradientCard(t.start, t.end, 4)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)).apply { bottomMargin = dp(8) })
                val btns = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                if (item.state == DlState.RUNNING) {
                    btns.addView(chip(if (rtl()) "إيقاف" else "Pause", false) { downloader.pause(item) },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                } else if (item.state == DlState.PAUSED || item.state == DlState.FAILED) {
                    btns.addView(chip(if (rtl()) "استئناف" else "Resume", true) { downloader.resume(item) },
                        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                }
                btns.addView(chip(LangManager.tr("Hapus"), false) { downloader.remove(item) })
                card.addView(btns)
                col.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
            val media = getDetectedMedia()
            if (media.isNotEmpty()) {
                col.addView(label("Media / HLS (${media.size})", 13f, p.accent, true).apply { setPadding(0, dp(8), 0, dp(6)) })
                media.forEach { url ->
                    val btn = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(9), dp(12), dp(9))
                        background = cardBg(p.card, t.start, 10)
                        setOnClickListener { downloader.start(url, "media_${System.currentTimeMillis()}.mp4"); render() }
                        addView(iconView(VectorIcons.Icon.DOWNLOAD, p.accent, 16), LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) })
                        addView(label(url.takeLast(44), 12f, p.text).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.START })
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
