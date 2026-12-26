package com.madify.browser

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.provider.Settings as AndroidSettings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.SimpleDateFormat
import java.util.*

/**
 * Madify BottomSheets v2: Crisp VectorIcons, 3x4 action grid, Extensions/Tools Store,
 * In-Page Translator picker, Searchable Bookmarks/History, Site Shield info, Zoom + Reset.
 */
class UiSheets(
    private val activity: Activity,
    private val store: BrowserStore,
    private val downloader: MadifyDownloader,
    private val extManager: ExtensionsManager,
    private val onThemeChanged: () -> Unit,
    private val onOpenUrl: (String) -> Unit,
    private val onNewTab: () -> Unit,
    private val onNewPrivateTab: () -> Unit,
    private val onNewEmber: () -> Unit,
    private val onDuplicateTab: (Int) -> Unit,
    private val onCloseOtherTabs: () -> Unit,
    private val onSwitchTab: (Int) -> Unit,
    private val onCloseTab: (Int) -> Unit,
    private val onTogglePin: (Int) -> Unit,
    private val onSleepOthers: () -> Unit,
    private val onBookmarkPage: () -> Unit,
    private val onFindInPage: () -> Unit,
    private val onTranslateLang: (String) -> Unit,
    private val onRestoreTranslate: () -> Unit,
    private val onZoomChange: (Int) -> Unit,
    private val onZoomReset: () -> Unit,
    private val onToggleDesktop: () -> Unit,
    private val onToggleForceDark: () -> Unit,
    private val onToggleNightFilter: () -> Unit,
    private val onToggleReaderMode: () -> Unit,
    private val onCopyUrl: () -> Unit,
    private val onSharePage: () -> Unit,
    private val onSaveOffline: () -> Unit,
    private val onScreenshot: () -> Unit,
    private val onPrintPage: () -> Unit,
    private val onSetVideoSpeed: (Float) -> Unit,
    private val onClearSiteData: () -> Unit,
    private val onReinjectExtensions: () -> Unit,
    private val isDesktop: () -> Boolean,
    private val isForceDark: () -> Boolean,
    private val isNightFilter: () -> Boolean,
    private val getBlockedCount: () -> Int,
    private val getTabs: () -> List<BrowserTab>,
    private val getActiveTabIndex: () -> Int,
    private val getCurrentZoom: () -> Int,
    private val getDetectedMedia: () -> List<String>,
    private val getUsedMb: () -> Long,
    private val getFreeRamMb: () -> Long,
    private val onCheckUpdate: () -> Unit = {},
    private val installedVersion: () -> Pair<String, Int> = { "" to 0 },
    private val knownRelease: () -> UpdateRelease? = { null },
    private val checkUpdateNow: ((UpdateRelease?) -> Unit) -> Unit = { it(null) },
    private val startUpdate: (UpdateRelease) -> Unit = {}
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
        // Dragging no longer closes a sheet, so there is an explicit close control.
        val headRow = FrameLayout(activity)
        headRow.addView(View(activity).apply {
            background = GradientDrawable().apply { setColor(p.border); cornerRadius = dp(3).toFloat() }
        }, FrameLayout.LayoutParams(dp(40), dp(4), Gravity.CENTER))
        headRow.addView(ImageView(activity).apply {
            setImageDrawable(VectorIcons.drawable(activity, VectorIcons.Icon.CLOSE, p.dim, 16))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(7), dp(7), dp(7))
            setOnClickListener { dialog.dismiss() }
        }, FrameLayout.LayoutParams(dp(34), dp(30), Gravity.END or Gravity.CENTER_VERTICAL))
        root.addView(headRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30)).apply { bottomMargin = dp(8) })
        dialog.setContentView(root)
        dialog.behavior.isDraggable = false
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        return dialog to root
    }

    private fun gradientCard(start: Int, end: Int, radiusDp: Int = 14): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply { cornerRadius = dp(radiusDp).toFloat() }

    private fun cardBg(color: Int, borderColor: Int? = null, radiusDp: Int = 14): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(radiusDp).toFloat()
            if (borderColor != null) setStroke(dp(1), borderColor)
        }

    private fun label(text: String, sizeSp: Float = 14f, color: Int = pal().text, bold: Boolean = false): TextView =
        TextView(activity).apply {
            this.text = text; textSize = sizeSp; setTextColor(color)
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
            this.text = text; textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = gradientCard(t.start, t.end, 14)
            setOnClickListener { onClick() }
        }
    }

    private fun chip(text: String, selected: Boolean, centered: Boolean = false, onClick: () -> Unit): TextView {
        val p = pal(); val t = theme()
        return TextView(activity).apply {
            this.text = text; textSize = 12f; setSingleLine(true); ellipsize = TextUtils.TruncateAt.END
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
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(iconView(icon, accentColor, 20), LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
            addView(label(title, 18f, p.text, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun menuTile(icon: VectorIcons.Icon, title: String, iconColor: Int, active: Boolean, p: Palette, onClick: () -> Unit): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(4), dp(9), dp(4), dp(7))
            background = if (active) cardBg(p.card, theme().start, 14) else cardBg(p.card, p.border, 14)
            setOnClickListener { onClick() }
            addView(iconView(icon, if (active) p.accent else iconColor, 19), LinearLayout.LayoutParams(dp(21), dp(21)).apply { bottomMargin = dp(6) })
            addView(label(title, 10f, p.text, false).apply {
                gravity = Gravity.CENTER; maxLines = 2; ellipsize = TextUtils.TruncateAt.END
            })
        }

    // -------------------------------------------------------------------------
    // Main Menu Sheet (3x4 Grid = 12 Quick Actions + Bookmark + Zoom + Reset)
    // -------------------------------------------------------------------------
    fun showMainMenu() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()

        val banner = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = gradientCard(t.start, t.end, 16)
        }
        val brandBox = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(label("Madify", 17f, Color.WHITE, true))
            addView(label("v2.0", 11.5f, 0xEEFFFFFF.toInt()).apply { setPadding(dp(8), dp(2), dp(8), dp(2)) })
        }
        val profilePill = label(store.activeProfile, 11.5f, Color.WHITE, true).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = cardBg(0x33000000, 0x44FFFFFF, 12)
        }
        banner.addView(brandBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        banner.addView(profilePill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(10) })
        root.addView(banner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val rows = listOf(
            listOf(
                Triple(VectorIcons.Icon.PLUS, LangManager.tr("Tab baru"), false) to { dialog.dismiss(); onNewTab() },
                Triple(VectorIcons.Icon.FLAME, LangManager.tr("Tab Bara"), true) to { dialog.dismiss(); onNewEmber() },
                Triple(VectorIcons.Icon.STAR, LangManager.tr("Bookmark"), false) to { dialog.dismiss(); showBookmarks() },
                Triple(VectorIcons.Icon.HISTORY, LangManager.tr("Riwayat"), false) to { dialog.dismiss(); showHistory() }
            ),
            listOf(
                Triple(VectorIcons.Icon.DOWNLOAD, LangManager.tr("Unduhan"), false) to { dialog.dismiss(); showDownloads() },
                Triple(VectorIcons.Icon.PUZZLE, if (rtl()) "الأدوات" else "Extensions", false) to { dialog.dismiss(); showExtensions() },
                Triple(VectorIcons.Icon.TRANSLATE, LangManager.tr("Terjemahkan halaman"), false) to { dialog.dismiss(); showTranslatePicker() },
                Triple(VectorIcons.Icon.SEARCH, LangManager.tr("Cari di halaman"), false) to { dialog.dismiss(); onFindInPage() }
            ),
            listOf(
                Triple(VectorIcons.Icon.DESKTOP, if (rtl()) "سطح المكتب" else "Desktop", isDesktop()) to { dialog.dismiss(); onToggleDesktop() },
                Triple(VectorIcons.Icon.MOON, if (rtl()) "داكن إجباري" else "Force Dark", isForceDark()) to { dialog.dismiss(); onToggleForceDark() },
                Triple(VectorIcons.Icon.BOOK, if (rtl()) "القراءة" else "Reader", false) to { dialog.dismiss(); onToggleReaderMode() },
                Triple(VectorIcons.Icon.SETTINGS, LangManager.tr("Pengaturan"), false) to { dialog.dismiss(); showSettings() }
            )
        )
        rows.forEach { items ->
            val r = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            items.forEach { (meta, act) ->
                r.addView(menuTile(meta.first, meta.second, p.text, meta.third, p, act),
                    LinearLayout.LayoutParams(0, dp(68), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
            }
            root.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) })
        }

        // Quick action icons strip: Copy, Share, Save Offline, Screenshot, Print, Night Filter, Shield
        val strip = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = cardBg(p.card, p.border, 14)
        }
        listOf(
            VectorIcons.Icon.COPY to { dialog.dismiss(); onCopyUrl() },
            VectorIcons.Icon.SHARE to { dialog.dismiss(); onSharePage() },
            VectorIcons.Icon.CAMERA to { dialog.dismiss(); onScreenshot() },
            VectorIcons.Icon.PRINT to { dialog.dismiss(); onPrintPage() },
            VectorIcons.Icon.SHIELD to { dialog.dismiss(); showSiteShield() },
            VectorIcons.Icon.STAR to { dialog.dismiss(); onBookmarkPage() }
        ).forEach { (ic, act) ->
            strip.addView(roundIconBtn(ic, p.text, p.surface, p.border, 38, act),
                LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(strip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(9) })

        // Fixed Zoom row with 1-tap 100% Reset
        val zoomRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(10), dp(8))
            background = cardBg(p.card, p.border, 14)
        }
        val zoomVal = label("${getCurrentZoom()}%", 14f, p.text, true).apply {
            gravity = Gravity.CENTER; minWidth = dp(56)
            setOnClickListener { onZoomReset(); text = "${getCurrentZoom()}%" }
        }
        zoomRow.addView(label(LangManager.tr("Zoom"), 13.5f, p.dim), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        zoomRow.addView(roundIconBtn(VectorIcons.Icon.MINUS, p.text, p.surface, p.border, 34) {
            onZoomChange(-10); zoomVal.text = "${getCurrentZoom()}%"
        })
        zoomRow.addView(zoomVal, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6); marginEnd = dp(6) })
        zoomRow.addView(roundIconBtn(VectorIcons.Icon.PLUS, p.text, p.surface, p.border, 34) {
            onZoomChange(+10); zoomVal.text = "${getCurrentZoom()}%"
        })
        root.addView(zoomRow)
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // In-Page Translator Sheet (Fixes Google "Can't translate this page"!)
    // -------------------------------------------------------------------------
    fun showTranslatePicker() {
        val (dialog, root) = newSheet()
        val p = pal()
        root.addView(sheetHeader(VectorIcons.Icon.TRANSLATE, LangManager.tr("Terjemahkan halaman"), p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        TranslateEngine.TARGET_LANGS.chunked(2).forEach { pair ->
            val r = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (code, name) ->
                r.addView(chip(name, store.settings.trLang == code, true) {
                    store.settings.trLang = code; store.saveSettings()
                    dialog.dismiss(); onTranslateLang(code)
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
            }
            col.addView(r)
        }
        col.addView(gradButton(if (rtl()) "استعادة النص الأصلي" else "Restore original text") {
            dialog.dismiss(); onRestoreTranslate()
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(290)))
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // Extensions / Tools Manager ("الأدوات / Extensions")
    // -------------------------------------------------------------------------
    fun showExtensions() {
        val (dialog, root) = newSheet()
        val p = pal()
        val hdr = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(sheetHeader(VectorIcons.Icon.PUZZLE, if (rtl()) "الأدوات والإضافات (${extManager.extensions.count { it.enabled }})" else "Extensions (${extManager.extensions.count { it.enabled }})", p.accent),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hdr.addView(chip(if (rtl()) "+ أداة" else "+ Add", true) { dialog.dismiss(); showAddExtension() })
        root.addView(hdr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })

        root.addView(label(
            if (rtl()) "إضافات JS/CSS فورية داخل الصفحات (متصفح WebView على أندرويد لا يدعم ملفات .crx المكتبية من Chrome Web Store)."
            else "Live JS/CSS add-ons (Android WebView cannot run desktop .crx binaries from Chrome Web Store).",
            11f, p.dim
        ).apply { setPadding(0, 0, 0, dp(10)) })

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        extManager.extensions.forEach { ext ->
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10))
                background = cardBg(p.card, if (ext.enabled) theme().start else p.border, 13)
            }
            val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            info.addView(label(ext.name, 13.5f, p.text, true))
            info.addView(label(ext.description, 11f, p.dim).apply { setPadding(0, dp(2), 0, 0) })
            card.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (!ext.builtIn) {
                card.addView(roundIconBtn(VectorIcons.Icon.CLOSE, p.dim, p.surface, p.border, 28) {
                    extManager.remove(ext); dialog.dismiss(); showExtensions()
                }, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(6) })
            }
            card.addView(Switch(activity).apply {
                isChecked = ext.enabled
                setOnCheckedChangeListener { _, isChecked ->
                    ext.enabled = isChecked; extManager.save(); onReinjectExtensions()
                }
            })
            col.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        dialog.show()
    }

    private fun showAddExtension() {
        val (dialog, root) = newSheet()
        val p = pal()
        root.addView(sheetHeader(VectorIcons.Icon.PLUS, if (rtl()) "إضافة أداة جديدة (JS / Userscript)" else "Add Custom Tool (JS)", p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        fun field(hint: String, lines: Int = 1) = EditText(activity).apply {
            this.hint = hint; setTextColor(p.text); setHintTextColor(p.dim)
            minLines = lines; maxLines = if (lines == 1) 1 else 6
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = cardBg(p.card, p.border, 12)
        }
        val nameEt = field(if (rtl()) "اسم الأداة" else "Tool name")
        val descEt = field(if (rtl()) "وصف مختصر" else "Description")
        val matchEt = field(if (rtl()) "الموقع (* للكل)" else "Match domain (* for all)")
        val jsEt = field(if (rtl()) "كود JavaScript..." else "JavaScript code...", 4)

        root.addView(nameEt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        root.addView(descEt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        root.addView(matchEt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        root.addView(jsEt, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        root.addView(gradButton(LangManager.tr("Simpan")) {
            val n = nameEt.text.toString().trim()
            val js = jsEt.text.toString().trim()
            if (n.isNotEmpty() && js.isNotEmpty()) {
                extManager.addCustom(n, descEt.text.toString().trim().ifBlank { "Custom script" }, js, matchEt.text.toString().trim())
                onReinjectExtensions(); dialog.dismiss(); showExtensions()
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // Site Shield / Info Sheet (Adblock Counter, Video Speed, Offline, Clear Data)
    // -------------------------------------------------------------------------
    fun showSiteShield() {
        val (dialog, root) = newSheet()
        val p = pal()
        root.addView(sheetHeader(VectorIcons.Icon.SHIELD, if (rtl()) "درع الحماية وأدوات الصفحة" else "Site Shield & Tools", p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        root.addView(label(if (rtl()) "تم حظر ${getBlockedCount()} إعلان ومتتبع في هذه الجلسة" else "${getBlockedCount()} ads & trackers blocked", 13f, p.text, true).apply {
            setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.card, theme().start, 12)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        root.addView(label(if (rtl()) "سرعة الفيديو" else "Video Speed", 12.5f, p.dim, true).apply { setPadding(0, 0, 0, dp(6)) })
        val spRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(1f to "1x", 1.25f to "1.25x", 1.5f to "1.5x", 2f to "2x", 3f to "3x").forEach { (sp, lbl) ->
            spRow.addView(chip(lbl, false, true) { onSetVideoSpeed(sp); dialog.dismiss() },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
        }
        root.addView(spRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        root.addView(toggleRow(if (rtl()) "فلتر الإضاءة الدافئة للعين" else "Night Warmth Filter", isNightFilter()) { onToggleNightFilter() })
        root.addView(toggleRow(LangManager.tr("Blokir iklan dan pelacak"), store.settings.adblock) { store.settings.adblock = it; store.saveSettings() })

        val actRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        actRow.addView(chip(if (rtl()) "حفظ أوفلاين" else "Save Offline", false, true) { dialog.dismiss(); onSaveOffline() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        actRow.addView(chip(if (rtl()) "مسح الكوكيز والكاش" else "Clear Data", true, true) { dialog.dismiss(); onClearSiteData() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) })
        root.addView(actRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // Fire Meter, Tabs (with Private / Duplicate / Close Others), Settings, Bookmarks, History, Downloads
    // -------------------------------------------------------------------------
    fun showFireMeter() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()
        val used = getUsedMb(); val free = getFreeRamMb(); val limit = store.settings.memLimitMb

        root.addView(sheetHeader(VectorIcons.Icon.FLAME, LangManager.tr("Pemakaian memori"), p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        root.addView(label(LangManager.holdUnits("$used MB / ${if (limit > 0) "$limit MB" else "∞"}  ·  RAM: $free MB"), 12.5f, p.dim).apply { setPadding(0, 0, 0, dp(12)) })
        root.addView(ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; progress = if (limit > 0) ((used * 100L) / limit).toInt().coerceIn(5, 100) else 25
            progressDrawable = gradientCard(t.start, t.end, 6)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)).apply { bottomMargin = dp(16) })

        root.addView(label(LangManager.tr("Batas memori"), 12.5f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
        val chipRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0L to "∞", 500L to "500 MB", 800L to "800 MB", 1500L to "1500 MB").forEach { (mb, lbl) ->
            chipRow.addView(chip(lbl, store.settings.memLimitMb == mb, true) {
                store.settings.memLimitMb = mb; store.saveSettings(); dialog.dismiss(); showFireMeter()
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        root.addView(chipRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(16) })
        root.addView(gradButton(LangManager.tr("Tidurkan semua tab lain sekarang, tanpa menutupnya")) { onSleepOthers(); dialog.dismiss() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.show()
    }

    fun showTabs() {
        val (dialog, root) = newSheet()
        val p = pal(); val t = theme()
        val list = getTabs(); val activeIdx = getActiveTabIndex()

        val header = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(label(if (rtl()) "التبويبات (${list.size})" else "Tabs (${list.size})", 18f, p.text, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(chip(if (rtl()) "خاص" else "Private", false) { dialog.dismiss(); onNewPrivateTab() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) })
        header.addView(chip("${LangManager.tr("Tab Bara")}", false) { dialog.dismiss(); onNewEmber() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
        header.addView(FrameLayout(activity).apply {
            background = gradientCard(t.start, t.end, 17)
            addView(iconView(VectorIcons.Icon.PLUS, Color.WHITE, 18), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            setOnClickListener { dialog.dismiss(); onNewTab() }
        }, LinearLayout.LayoutParams(dp(34), dp(34)))
        root.addView(header, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        list.forEachIndexed { idx, tab ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10))
                background = if (idx == activeIdx) cardBg(p.card, t.start, 14) else cardBg(p.card, p.border, 14)
                setOnClickListener { dialog.dismiss(); onSwitchTab(idx) }
            }
            val leadIcon = when { tab.isEmber -> VectorIcons.Icon.FLAME; tab.pinned -> VectorIcons.Icon.PIN; tab.isPrivate -> VectorIcons.Icon.SHIELD; else -> VectorIcons.Icon.GLOBE }
            row.addView(FrameLayout(activity).apply {
                background = cardBg(p.surface, p.border, 10)
                addView(iconView(leadIcon, if (tab.isEmber || tab.pinned) p.accent else p.dim, 16), FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })
            val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            val sub = if (tab.isEmber) "${tab.url} · ${((tab.emberExpiresAt - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)}m" else tab.url
            info.addView(label(tab.title, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
            info.addView(label(sub, 11f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(roundIconBtn(VectorIcons.Icon.COPY, p.dim, p.surface, p.border, 28) { onDuplicateTab(idx); dialog.dismiss(); showTabs() },
                LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginStart = dp(4) })
            row.addView(roundIconBtn(VectorIcons.Icon.PIN, if (tab.pinned) p.accent else p.dim, p.surface, p.border, 28) { onTogglePin(idx); dialog.dismiss(); showTabs() },
                LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginStart = dp(4) })
            row.addView(roundIconBtn(VectorIcons.Icon.CLOSE, p.dim, p.surface, p.border, 28) { onCloseTab(idx); dialog.dismiss(); if (getTabs().isNotEmpty()) showTabs() },
                LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginStart = dp(4) })
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(310)))
        if (list.size > 1) {
            root.addView(chip(LangManager.tr("Tutup tab lainnya"), false, true) { onCloseOtherTabs(); dialog.dismiss() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        dialog.show()
    }

    fun showSettings(initialSection: Int = 0) {
        onCheckUpdate()
        val (dialog, root) = newSheet()
        val p = pal()
        val sectionKeys = listOf("Tampilan", "Khas Madify", "Performa", "Privasi", "Umum", "Akun", "DNS", "Tentang")
        val sectionLabels = if (rtl()) listOf("المظهر", "خاص ماديفاي", "الأداء", "الخصوصية", "عام", "الحساب", "DNS", "حول") else sectionKeys
        var current = initialSection.coerceIn(0, sectionKeys.lastIndex)

        root.addView(sheetHeader(VectorIcons.Icon.SETTINGS, LangManager.tr("Pengaturan"), p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        val tabScroll = HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false }
        val tabRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val bodyContainer = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun renderTabs() {
            tabRow.removeAllViews()
            sectionKeys.forEachIndexed { idx, key ->
                tabRow.addView(chip(sectionLabels[idx], idx == current) {
                    current = idx; renderTabs(); renderBody(bodyContainer, current, dialog)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
            }
        }
        renderTabs(); tabScroll.addView(tabRow)
        root.addView(tabScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
        val bodyScroll = ScrollView(activity); bodyScroll.addView(bodyContainer); renderBody(bodyContainer, current, dialog)
        root.addView(bodyScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(390)))
        dialog.show()
    }

    private fun renderBody(box: LinearLayout, section: Int, dialog: BottomSheetDialog) {
        box.removeAllViews()
        val p = pal()
        when (section) {
            0 -> {
                box.addView(label("${LangManager.tr("Tema")} (12)", 12.5f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                for (rowIdx in 0..2) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (colIdx in 0..3) {
                        val idx = rowIdx * 4 + colIdx; val th = ThemeRegistry.THEMES[idx]
                        val swatch = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                            background = gradientCard(th.start, th.end, 12)
                            setOnClickListener { store.settings.accent = idx; store.saveSettings(); onThemeChanged(); dialog.dismiss(); showSettings(0) }
                            if (store.settings.accent == idx) addView(iconView(VectorIcons.Icon.CHECK, Color.WHITE, 13), LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(3) })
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
                        store.settings.mode = idx; store.saveSettings(); onThemeChanged(); dialog.dismiss(); showSettings(0)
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
                            store.settings.wallpaper = "tema:$idx"; store.saveSettings(); onThemeChanged(); dialog.dismiss(); showSettings(0)
                        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }
            }
            1 -> {
                box.addView(label(LangManager.tr("Tab Bara: waktu hangus"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                val burnRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(5L, 10L, 30L, 60L).forEach { m ->
                    burnRow.addView(chip("$m min", store.settings.burnMin == m, true) { store.settings.burnMin = m; store.saveSettings(); renderBody(box, 1, dialog) },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                box.addView(burnRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
                box.addView(toggleRow("Living Crater (RAM & Time)", store.settings.liveWall) { store.settings.liveWall = it; store.saveSettings(); onThemeChanged() })
            }
            2 -> {
                box.addView(label(LangManager.tr("Batas memori"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(0L to "∞", 500L to "500 MB", 800L to "800 MB", 1500L to "1500 MB").forEach { (mb, lbl) ->
                    row.addView(chip(lbl, store.settings.memLimitMb == mb, true) { store.settings.memLimitMb = mb; store.saveSettings(); renderBody(box, 2, dialog) },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
                }
                box.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) })
                box.addView(toggleRow(if (rtl()) "استعادة التبويبات عند الفتح" else "Restore tabs on startup", store.settings.restore) { store.settings.restore = it; store.saveSettings() })
            }
            3 -> {
                box.addView(toggleRow(LangManager.tr("Blokir iklan dan pelacak"), store.settings.adblock) { store.settings.adblock = it; store.saveSettings() })
                box.addView(toggleRow(if (rtl()) "منع التشغيل التلقائي للوسائط" else "Block media autoplay", store.settings.noAutoplay) { store.settings.noAutoplay = it; store.saveSettings() })
                box.addView(gradButton(LangManager.tr("Hapus riwayat")) { store.history.clear(); store.saveHistory(); Toast.makeText(activity, LangManager.tr("Hapus semua"), Toast.LENGTH_SHORT).show() },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            }
            4 -> {
                box.addView(label(LangManager.tr("Bahasa"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                for (r in 0..1) {
                    val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        row.addView(chip(LangManager.LANGS[idx].first, store.settings.lang == idx, true) {
                            store.settings.lang = idx; LangManager.set(idx); store.saveSettings(); onThemeChanged(); dialog.dismiss(); showSettings(4)
                        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
                    }
                    box.addView(row)
                }
                box.addView(label(LangManager.tr("Mesin pencari"), 13f, p.dim, true).apply { setPadding(0, dp(12), 0, dp(8)) })
                BrowserStore.ENGINES.chunked(3).forEachIndexed { r, grp ->
                    val er = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                    grp.forEachIndexed { i, (name, _) ->
                        val idx = r * 3 + i
                        er.addView(chip(name, store.settings.engine == idx, true) { store.settings.engine = idx; store.saveSettings(); onThemeChanged(); renderBody(box, 4, dialog) },
                            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
                    }
                    box.addView(er)
                }
            }
            5 -> {
                box.addView(label(LangManager.tr("Profil"), 13f, p.dim, true).apply { setPadding(0, 0, 0, dp(8)) })
                store.profiles.forEach { prof ->
                    box.addView(TextView(activity).apply {
                        text = prof; textSize = 14f; setTextColor(p.text); setPadding(dp(14), dp(11), dp(14), dp(11))
                        background = cardBg(p.card, if (prof == store.activeProfile) theme().start else p.border, 12)
                        setOnClickListener { store.switchProfile(prof); onThemeChanged(); dialog.dismiss(); showSettings(5) }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
                val newName = EditText(activity).apply { hint = LangManager.tr("Profil baru"); setTextColor(p.text); setHintTextColor(p.dim); setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.card, p.border, 12) }
                box.addView(newName, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(8) })
                box.addView(gradButton(LangManager.tr("Simpan")) { val n = newName.text.toString().trim(); if (n.isNotEmpty()) { store.switchProfile(n); onThemeChanged(); renderBody(box, 5, dialog) } },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            6 -> {
                ThemeRegistry.DNS_PRESETS.forEachIndexed { idx, preset ->
                    box.addView(TextView(activity).apply {
                        text = "${preset.name}  ·  ${preset.desc}"; textSize = 13f; setTextColor(p.text); setPadding(dp(14), dp(10), dp(14), dp(10))
                        background = cardBg(p.card, if (store.settings.dns == idx) theme().start else p.border, 12)
                        setOnClickListener { store.settings.dns = idx; store.saveSettings(); renderBody(box, 6, dialog) }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
                box.addView(gradButton(if (rtl()) "فتح إعدادات Private DNS" else "Open Android Private DNS") { runCatching { activity.startActivity(Intent(AndroidSettings.ACTION_WIRELESS_SETTINGS)) } },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            }
            7 -> {
                val t = theme()
                val idCard = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(18), dp(24), dp(18), dp(18)); background = cardBg(p.card, p.border, 18)
                }
                idCard.addView(label("\uD80C\uDDA9\uD835\uDC68 \uD835\uDC75 \uD835\uDC70 \uD835\uDC79\uD80C\uDDAA", 24f, p.text, true).apply { gravity = Gravity.CENTER })
                idCard.addView(label("Madify", 10.5f, p.dim).apply { gravity = Gravity.CENTER; setPadding(0, dp(7), 0, 0) })
                val contact = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.surface, p.border, 14)
                    setOnClickListener {
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/k9_9i"))) }
                    }
                }
                val badge = FrameLayout(activity).apply {
                    background = cardBg(t.start, null, 15)
                    addView(iconView(VectorIcons.Icon.SEND, Color.WHITE, 15), FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER))
                }
                contact.addView(badge, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(10) })
                contact.addView(label("Telegram", 13f, p.text, true).apply { textAlignment = View.TEXT_ALIGNMENT_VIEW_START }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                idCard.addView(contact, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) })
                box.addView(idCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })

                val (curName, curCode) = installedVersion()
                val known = knownRelease()
                fun versionCard(value: TextView, key: String): LinearLayout {
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(14), dp(13), dp(14), dp(13))
                    }
                    row.addView(label(key, 12.5f, p.dim), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    return row
                }
                val curVal = label("\u200E$curName · $curCode\u200E", 12.5f, p.text, true)
                val latVal = label(known?.let { "\u200E${it.versionName} · ${it.versionCode}\u200E" } ?: "—", 12.5f, p.text, true)
                val vers = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; background = cardBg(p.card, p.border, 16) }
                vers.addView(versionCard(curVal, if (rtl()) "الإصدار الحالي" else "Installed"))
                vers.addView(View(activity).apply { setBackgroundColor(p.border) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))
                vers.addView(versionCard(latVal, if (rtl()) "آخر إصدار" else "Latest"))
                box.addView(vers, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

                val status = label("", 11.5f, p.dim).apply { gravity = Gravity.CENTER; setPadding(0, dp(9), 0, 0) }
                val nowBtn = TextView(activity).apply {
                    text = if (rtl()) "تحديث الآن" else "Update now"
                    textSize = 13.5f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    setPadding(dp(16), dp(12), dp(16), dp(12)); background = gradientCard(t.start, t.end, 14)
                    visibility = View.GONE
                }
                box.addView(nowBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) })

                val checkBtn = gradButton(if (rtl()) "التحقق من التحديث" else "Check for updates") {
                    status.setTextColor(p.dim)
                    status.text = if (rtl()) "جارٍ التحقق…" else "Checking…"
                    checkUpdateNow { r ->
                        activity.runOnUiThread {
                            if (r != null) {
                                latVal.text = "\u200E${r.versionName} · ${r.versionCode}\u200E"
                                status.setTextColor(t.start)
                                status.text = if (rtl()) "يوجد إصدار أحدث" else "A newer build is out"
                                nowBtn.visibility = View.VISIBLE
                                nowBtn.setOnClickListener { dialog.dismiss(); startUpdate(r) }
                            } else {
                                val k = knownRelease()
                                latVal.text = k?.let { "\u200E${it.versionName} · ${it.versionCode}\u200E" } ?: "\u200E$curName · $curCode\u200E"
                                status.setTextColor(p.dim)
                                status.text = if (rtl()) "أنت على آخر إصدار" else "You are up to date"
                                nowBtn.visibility = View.GONE
                            }
                        }
                    }
                }
                box.addView(checkBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
                box.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
    }

    private fun toggleRow(text: String, checked: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
        val p = pal()
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10)); background = cardBg(p.card, p.border, 12)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            addView(label(text, 13f, p.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Switch(activity).apply { isChecked = checked; setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) } })
        }
    }

    fun showBookmarks() {
        val (dialog, root) = newSheet(); val p = pal()
        root.addView(sheetHeader(VectorIcons.Icon.STAR, "${LangManager.tr("Bookmark")} (${store.bookmarks.size})", p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        val search = EditText(activity).apply {
            hint = if (rtl()) "بحث في الإشارات..." else "Search bookmarks..."
            setTextColor(p.text); setHintTextColor(p.dim); setPadding(dp(12), dp(8), dp(12), dp(8)); background = cardBg(p.card, p.border, 12)
        }
        root.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        val scroll = ScrollView(activity); val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun render(q: String) {
            col.removeAllViews()
            store.bookmarks.forEachIndexed { idx, bm ->
                if (q.isNotEmpty() && !bm.title.contains(q, true) && !bm.url.contains(q, true)) return@forEachIndexed
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(10), dp(10)); background = cardBg(p.card, p.border, 12)
                    setOnClickListener { dialog.dismiss(); onOpenUrl(bm.url) }
                }
                val th = ThemeRegistry.themeAt((idx * 3 + store.settings.accent) % ThemeRegistry.THEMES.size)
                row.addView(label(bm.title.take(1).uppercase(), 14f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = gradientCard(th.start, th.end, 10) },
                    LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })
                val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                info.addView(label(bm.title.ifBlank { bm.url }, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
                info.addView(label(bm.url, 11f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
                row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(roundIconBtn(VectorIcons.Icon.CLOSE, p.dim, p.surface, p.border, 28) { store.bookmarks.removeAt(idx); store.saveBookmarks(); render(search.text.toString()) },
                    LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginStart = dp(6) })
                col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) })
            }
        }
        render("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(e: Editable?) {}
        })
        scroll.addView(col); root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(330))); dialog.show()
    }

    fun showHistory() {
        val (dialog, root) = newSheet(); val p = pal()
        val hdr = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(sheetHeader(VectorIcons.Icon.HISTORY, "${LangManager.tr("Riwayat")} (${store.history.size})", p.accent),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hdr.addView(chip(LangManager.tr("Hapus semua"), false) { store.history.clear(); store.saveHistory(); dialog.dismiss() })
        root.addView(hdr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        val search = EditText(activity).apply {
            hint = if (rtl()) "بحث في السجل..." else "Search history..."
            setTextColor(p.text); setHintTextColor(p.dim); setPadding(dp(12), dp(8), dp(12), dp(8)); background = cardBg(p.card, p.border, 12)
        }
        root.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        val fmt = SimpleDateFormat("HH:mm · d MMM", Locale.getDefault())
        val scroll = ScrollView(activity); val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun render(q: String) {
            col.removeAllViews()
            store.history.filter { q.isEmpty() || it.title.contains(q, true) || it.url.contains(q, true) }.take(80).forEach { v ->
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.card, p.border, 12)
                    setOnClickListener { dialog.dismiss(); onOpenUrl(v.url) }
                }
                row.addView(label(v.title, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
                row.addView(label("${fmt.format(Date(v.time * 1000L))} · ${v.url}", 11f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
                col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
            }
        }
        render("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { render(s?.toString().orEmpty()) }
            override fun afterTextChanged(e: Editable?) {}
        })
        scroll.addView(col); root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(330))); dialog.show()
    }

    fun showDownloads() {
        val (dialog, root) = newSheet(); val p = pal(); val t = theme()
        root.addView(sheetHeader(VectorIcons.Icon.DOWNLOAD, LangManager.tr("Unduhan"), p.accent),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12) })
        val scroll = ScrollView(activity); val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun render() {
            col.removeAllViews()
            if (downloader.items.isEmpty() && getDetectedMedia().isEmpty()) {
                col.addView(label(if (rtl()) "لا توجد تنزيلات حالياً" else "No downloads yet.", 13f, p.dim).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(28), dp(12), dp(28)) })
            }
            downloader.items.forEach { item ->
                val card = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.card, p.border, 12) }
                card.addView(label(item.fileName, 13.5f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
                val meta = "${MadifyDownloader.fmtSize(item.doneBytes)} / ${MadifyDownloader.fmtSize(item.totalBytes)}" +
                    if (item.state == DlState.RUNNING) " · ${MadifyDownloader.fmtSize(item.speedBps)}/s · ETA ${item.etaText()}" else " · ${item.state.name}"
                card.addView(label(LangManager.holdUnits(meta), 11.5f, p.dim).apply { setPadding(0, dp(3), 0, dp(6)) })
                card.addView(ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = item.progress(); progressDrawable = gradientCard(t.start, t.end, 4) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)).apply { bottomMargin = dp(8) })
                val btns = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
                if (item.state == DlState.RUNNING) btns.addView(chip(if (rtl()) "إيقاف" else "Pause", false) { downloader.pause(item) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                else if (item.state == DlState.PAUSED || item.state == DlState.FAILED) btns.addView(chip(if (rtl()) "استئناف" else "Resume", true) { downloader.resume(item) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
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
                        setPadding(dp(12), dp(9), dp(12), dp(9)); background = cardBg(p.card, t.start, 10)
                        setOnClickListener { downloader.start(url, "media_${System.currentTimeMillis()}.mp4"); render() }
                        addView(iconView(VectorIcons.Icon.DOWNLOAD, p.accent, 16), LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) })
                        addView(label(url.takeLast(44), 12f, p.text).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.START })
                    }
                    col.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
            }
        }
        render(); downloader.onUpdate = { activity.runOnUiThread { if (dialog.isShowing) render() } }
        dialog.setOnDismissListener { downloader.onUpdate = null }
        scroll.addView(col); root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360))); dialog.show()
    }
}
