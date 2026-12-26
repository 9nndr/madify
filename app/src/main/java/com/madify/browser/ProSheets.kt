package com.madify.browser

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Environment
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.*
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.io.File

/**
 * Madify v3.0 Dedicated Sheets:
 * 1. Smart Media Hub (Videos, Audio/Music, High-Res Images, Docs + Multi-Quality picker + Batch Save)
 * 2. Pro Toolbox (20+ standout features beating standard mobile browsers)
 */
class ProSheets(
    private val activity: Activity,
    private val store: BrowserStore,
    private val pro: ProFeatures,
    private val downloader: MadifyDownloader,
    private val getWebView: () -> WebView,
    private val getUrl: () -> String,
    private val getTitle: () -> String,
    private val onOpenUrl: (String) -> Unit,
    private val onToggleAutoScroll: (Int) -> Unit,
    private val onSetAutoRefresh: (Int) -> Unit,
    private val onToggleGrayscale: () -> Unit,
    private val onToggleDyslexia: () -> Unit,
    private val onToggleSplitScreen: () -> Unit,
    private val onShowDownloads: () -> Unit,
    private val onToast: (String) -> Unit
) {
    private fun dp(v: Int): Int = (v * activity.resources.displayMetrics.density).toInt()
    private fun pal(): Palette = ThemeRegistry.palette(activity, store.settings.mode, store.settings.accent)
    private fun theme(): MadifyTheme = ThemeRegistry.themeAt(store.settings.accent)
    private fun rtl(): Boolean = LangManager.isRtl()

    private fun newSheet(): Pair<BottomSheetDialog, LinearLayout> {
        val p = pal()
        val d = BottomSheetDialog(activity)
        val r = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (rtl()) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            setPadding(dp(16), dp(10), dp(16), dp(22))
            background = GradientDrawable().apply {
                setColor(p.surface)
                cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), 0f, 0f, 0f, 0f)
            }
        }
        r.addView(View(activity).apply {
            background = GradientDrawable().apply { setColor(p.border); cornerRadius = dp(3).toFloat() }
        }, LinearLayout.LayoutParams(dp(40), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(12) })
        d.setContentView(r)
        return d to r
    }

    private fun cardBg(c: Int, border: Int? = null, rad: Int = 13) = GradientDrawable().apply {
        setColor(c); cornerRadius = dp(rad).toFloat()
        if (border != null) setStroke(dp(1), border)
    }

    private fun gradBg(rad: Int = 14) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(theme().start, theme().end)).apply {
        cornerRadius = dp(rad).toFloat()
    }

    private fun lbl(t: String, sz: Float = 13.5f, col: Int = pal().text, bold: Boolean = false) = TextView(activity).apply {
        text = t; textSize = sz; setTextColor(col)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    private fun chip(t: String, sel: Boolean, onClick: () -> Unit) = TextView(activity).apply {
        text = t; textSize = 11.5f; setSingleLine(true); gravity = Gravity.CENTER
        setTextColor(if (sel) Color.WHITE else pal().text)
        setPadding(dp(11), dp(7), dp(11), dp(7))
        background = if (sel) gradBg(14) else cardBg(pal().card, pal().border, 14)
        setOnClickListener { onClick() }
    }

    private fun copyText(txt: String, msg: String) {
        val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Madify", txt))
        onToast(msg)
    }

    // =========================================================================
    // 1. SMART MEDIA HUB (Videos / Audio / High-Res Images / Docs + Multi-Quality)
    // =========================================================================
    fun showMediaHub() {
        val (d, root) = newSheet()
        val p = pal()
        var currentFilter: MediaKind? = null

        val hdr = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(lbl(if (rtl()) "مركز الوسائط الذكي" else "Smart Media Hub", 18f, p.text, true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val scanBtn = chip(if (rtl()) "فحص الصفحة" else "Scan Page", true) {}
        hdr.addView(scanBtn)
        root.addView(hdr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })

        val filterRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val scroll = ScrollView(activity)
        val listCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun renderList() {
            listCol.removeAllViews()
            val items = MediaSniffer.all(currentFilter)
            if (items.isEmpty()) {
                listCol.addView(lbl(if (rtl()) "لا توجد وسائط مكتشفة بعد — اضغط «فحص الصفحة»" else "No media detected yet — tap Scan Page", 13f, p.dim).apply {
                    gravity = Gravity.CENTER; setPadding(dp(10), dp(24), dp(10), dp(24))
                })
                return
            }
            if (currentFilter == MediaKind.IMAGE || currentFilter == null) {
                val imgs = MediaSniffer.all(MediaKind.IMAGE)
                if (imgs.size >= 2) {
                    listCol.addView(chip(if (rtl()) "حفظ كل الصور بأعلى جودة (${imgs.size})" else "Save All Images Max Quality (${imgs.size})", true) {
                        var saved = 0
                        imgs.forEach { im ->
                            MediaSniffer.saveImageBestQuality(activity, im.url, ImageSaveFormat.ORIGINAL) { ok, _ ->
                                if (ok) saved++
                                if (saved == imgs.size || saved % 3 == 0) activity.runOnUiThread { onToast("✓ $saved/${imgs.size}") }
                            }
                        }
                        onToast(if (rtl()) "جاري حفظ ${imgs.size} صورة بأعلى جودة..." else "Saving ${imgs.size} HD images...")
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                }
            }
            items.forEach { item ->
                val kindBadge = when (item.kind) {
                    MediaKind.VIDEO -> "🎬"
                    MediaKind.AUDIO -> "🎵"
                    MediaKind.IMAGE -> "🖼"
                    MediaKind.DOC -> "📄"
                }
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(10), dp(10))
                    background = cardBg(p.card, p.border, 12)
                    setOnClickListener { showQualityPicker(item) }
                }
                row.addView(lbl(kindBadge, 18f), LinearLayout.LayoutParams(dp(30), ViewGroup.LayoutParams.WRAP_CONTENT))
                val info = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                info.addView(lbl(item.label.ifBlank { item.url }, 13f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END })
                info.addView(lbl("${item.kind.name} · ${item.sizeInfo} · ${BrowserStore.hostOf(item.url)}", 10.5f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(2), 0, 0) })
                row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(lbl(if (rtl()) "الجودة ▾" else "Quality ▾", 11.5f, p.accent, true).apply { setPadding(dp(6), 0, dp(4), 0) })
                listCol.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) })
            }
        }

        fun renderFilters() {
            filterRow.removeAllViews()
            listOf(
                null to (if (rtl()) "الكل (${MediaSniffer.count()})" else "All (${MediaSniffer.count()})"),
                MediaKind.VIDEO to (if (rtl()) "فيديو (${MediaSniffer.all(MediaKind.VIDEO).size})" else "Video"),
                MediaKind.AUDIO to (if (rtl()) "صوت (${MediaSniffer.all(MediaKind.AUDIO).size})" else "Audio"),
                MediaKind.IMAGE to (if (rtl()) "صور (${MediaSniffer.all(MediaKind.IMAGE).size})" else "Images")
            ).forEach { (k, title) ->
                filterRow.addView(chip(title, currentFilter == k) { currentFilter = k; renderFilters(); renderList() },
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
            }
        }

        scanBtn.setOnClickListener {
            MediaSniffer.scanDom(getWebView()) { cnt ->
                activity.runOnUiThread {
                    onToast(if (rtl()) "تم اكتشاف $cnt وسائط" else "Found $cnt media items")
                    renderFilters(); renderList()
                }
            }
        }

        renderFilters(); renderList()
        // Auto-scan on open so it immediately finds videos, audio, and HD images!
        MediaSniffer.scanDom(getWebView()) { activity.runOnUiThread { renderFilters(); renderList() } }

        root.addView(filterRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        scroll.addView(listCol)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        d.show()
    }

    private fun showQualityPicker(item: DetectedMediaItem) {
        val (d, root) = newSheet()
        val p = pal()
        root.addView(lbl(if (rtl()) "اختر الصيغة والجودة" else "Choose Format & Quality", 17f, p.text, true).apply { setPadding(0, 0, 0, dp(6)) })
        root.addView(lbl(item.label, 12f, p.dim).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setPadding(0, 0, 0, dp(12)) })

        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        box.addView(lbl(if (rtl()) "جاري فحص الجودات المتاحة…" else "Resolving available qualities…", 13f, p.dim))
        root.addView(box)

        MediaSniffer.resolveVariants(item) { variants ->
            activity.runOnUiThread {
                box.removeAllViews()
                variants.forEach { v ->
                    val btn = TextView(activity).apply {
                        text = v.label; textSize = 13.5f; setTextColor(p.text); typeface = Typeface.DEFAULT_BOLD
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        background = cardBg(p.card, theme().start, 12)
                        setOnClickListener {
                            d.dismiss()
                            if (item.kind == MediaKind.IMAGE) {
                                val fmt = when (v.formatHint) {
                                    "png" -> ImageSaveFormat.PNG_LOSSLESS
                                    "jpg" -> ImageSaveFormat.JPEG_100
                                    "webp" -> ImageSaveFormat.WEBP_100
                                    else -> ImageSaveFormat.ORIGINAL
                                }
                                MediaSniffer.saveImageBestQuality(activity, v.url, fmt) { ok, msg ->
                                    activity.runOnUiThread { onToast(if (ok) "✓ Saved HD: $msg" else "Error: $msg") }
                                }
                            } else {
                                val ext = v.formatHint
                                val fname = "${item.label.take(24).replace(Regex("[^a-zA-Z0-9_-]"), "_")}_${System.currentTimeMillis()}.$ext"
                                downloader.start(v.url, fname)
                                onToast("↓ $fname")
                                onShowDownloads()
                            }
                        }
                    }
                    box.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                }
                box.addView(chip(if (rtl()) "نسخ الرابط المباشر" else "Copy Direct URL", false) {
                    copyText(item.url, if (rtl()) "تم نسخ الرابط" else "Copied"); d.dismiss()
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
            }
        }
        d.show()
    }

    // =========================================================================
    // 2. PRO TOOLBOX (20+ Standout Features)
    // =========================================================================
    fun showProToolbox() {
        val (d, root) = newSheet()
        val p = pal()
        root.addView(lbl(if (rtl()) "صندوق الأدوات الاحترافي (22+ ميزة)" else "Madify Pro Toolbox (22+ Features)", 18f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })

        val tools: List<Pair<String, () -> Unit>> = listOf(
            (if (rtl()) "🎬 مركز الوسائط والجودات" else "🎬 Media Hub (Multi-Quality)") to { d.dismiss(); showMediaHub() },
            (if (rtl()) "🖼 حفظ كل الصور عالية الدقة" else "🖼 Batch Save HD Images") to { d.dismiss(); showMediaHub() },
            (if (rtl()) "📚 قائمة القراءة (حفظ للاحقاً)" else "📚 Reading List") to { d.dismiss(); showReadingList() },
            (if (rtl()) "📝 حفظ هذه الصفحة لقائمة القراءة" else "📝 Save to Reading List") to { pro.saveReadingItem(getUrl(), getTitle()); onToast("✓ Saved"); d.dismiss() },
            (if (rtl()) "🗒 ملاحظات سريعة" else "🗒 Quick Notes") to { d.dismiss(); showNotesSheet() },
            (if (rtl()) "📜 تمرير تلقائي: بطيء" else "📜 Auto-Scroll: Slow") to { onToggleAutoScroll(1); d.dismiss() },
            (if (rtl()) "📜 تمرير تلقائي: سريع" else "📜 Auto-Scroll: Fast") to { onToggleAutoScroll(3); d.dismiss() },
            (if (rtl()) "⏹ إيقاف التمرير التلقائي" else "⏹ Stop Auto-Scroll") to { onToggleAutoScroll(0); d.dismiss() },
            (if (rtl()) "⬆ القفز لأعلى الصفحة" else "⬆ Jump to Top") to { getWebView().evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'});", null); d.dismiss() },
            (if (rtl()) "⬇ القفز لأسفل الصفحة" else "⬇ Jump to Bottom") to { getWebView().evaluateJavascript("window.scrollTo({top:document.body.scrollHeight,behavior:'smooth'});", null); d.dismiss() },
            (if (rtl()) "🔗 تنظيف ونسخ الرابط (بلا تتبع)" else "🔗 Copy Clean URL (No Trackers)") to { copyText(ProFeatures.cleanUrl(getUrl()), if (rtl()) "تم نسخ الرابط النظيف" else "Clean URL copied"); d.dismiss() },
            (if (rtl()) "📊 إحصاءات الصفحة (كلمات/وقت)" else "📊 Page Stats (Words/Read Time)") to { d.dismiss(); showPageStats() },
            (if (rtl()) "🎨 استخراج ألوان الصفحة" else "🎨 Page Color Palette") to { d.dismiss(); showColorPalette() },
            (if (rtl()) "🔎 استخراج جميع روابط الصفحة" else "🔎 Extract All Links") to { d.dismiss(); showExtractedLinks() },
            (if (rtl()) "💻 عرض كود المصدر (HTML)" else "💻 View Page Source") to { d.dismiss(); showPageSource() },
            (if (rtl()) "🛠 سجل Console للمطورين" else "🛠 Mini DevTools Console") to { d.dismiss(); showConsoleLogs() },
            (if (rtl()) "🔁 تحديث تلقائي كل 30 ثانية" else "🔁 Auto-Refresh (30s)") to { onSetAutoRefresh(30); d.dismiss() },
            (if (rtl()) "⏹ إيقاف التحديث التلقائي" else "⏹ Stop Auto-Refresh") to { onSetAutoRefresh(0); d.dismiss() },
            (if (rtl()) "🪟 وضع الشاشة المنقسمة" else "🪟 Split-Screen View") to { onToggleSplitScreen(); d.dismiss() },
            (if (rtl()) "◐ وضع التركيز (أبيض وأسود)" else "◐ Focus Grayscale Mode") to { onToggleGrayscale(); d.dismiss() },
            (if (rtl()) "Aa خط مريح لضعف القراءة" else "Aa Dyslexia-Friendly Font") to { onToggleDyslexia(); d.dismiss() },
            (if (rtl()) "🛡 استثناء هذا الموقع من الحظر" else "🛡 Whitelist Site (Adblock)") to {
                val added = pro.toggleTrustedHost(getUrl())
                onToast(if (added) "Whitelisted" else "Removed from whitelist")
                d.dismiss()
            },
            (if (rtl()) "🔐 مولّد كلمات مرور قوية" else "🔐 Strong Password Generator") to { d.dismiss(); showPasswordGen() },
            (if (rtl()) "🧮 حاسبة سريعة" else "🧮 Quick Calculator") to { d.dismiss(); showQuickCalc() },
            (if (rtl()) "💾 تصدير الإشارات إلى HTML" else "💾 Export Bookmarks HTML") to {
                runCatching {
                    val dir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: activity.filesDir
                    val f = File(dir, "madify_bookmarks.html")
                    f.writeText(store.exportBookmarksHtml())
                    onToast("Exported: ${f.name}")
                }
                d.dismiss()
            }
        )

        val scroll = ScrollView(activity)
        val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        tools.chunked(2).forEach { pair ->
            val r = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (title, act) ->
                val b = TextView(activity).apply {
                    text = title; textSize = 11.5f; setTextColor(p.text); gravity = Gravity.CENTER
                    setPadding(dp(8), dp(12), dp(8), dp(12))
                    background = cardBg(p.card, p.border, 12)
                    setOnClickListener { act() }
                }
                r.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(3); marginEnd = dp(3); bottomMargin = dp(6) })
            }
            if (pair.size == 1) r.addView(View(activity), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
            col.addView(r)
        }
        scroll.addView(col)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(420)))
        d.show()
    }

    private fun showReadingList() {
        val (d, root) = newSheet(); val p = pal()
        root.addView(lbl(if (rtl()) "قائمة القراءة (${pro.readingList.size})" else "Reading List (${pro.readingList.size})", 17f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })
        val scroll = ScrollView(activity); val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        pro.readingList.forEach { item ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(10), dp(10)); background = cardBg(p.card, p.border, 12)
                setOnClickListener { d.dismiss(); onOpenUrl(item.url) }
            }
            row.addView(lbl(item.title, 13f, p.text, true).apply { setSingleLine(true); ellipsize = TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(chip("✕", false) { pro.removeReadingItem(item.url); d.dismiss(); showReadingList() })
            col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }
        scroll.addView(col); root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320))); d.show()
    }

    private fun showNotesSheet() {
        val (d, root) = newSheet(); val p = pal()
        root.addView(lbl(if (rtl()) "الملاحظات السريعة" else "Quick Notes", 17f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })
        val et = EditText(activity).apply {
            setText(pro.notesText); minLines = 6; gravity = Gravity.TOP
            setTextColor(p.text); setHintTextColor(p.dim); hint = if (rtl()) "اكتب ملاحظاتك هنا..." else "Write notes here..."
            setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.card, p.border, 12)
        }
        root.addView(et, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)).apply { bottomMargin = dp(10) })
        root.addView(chip(LangManager.tr("Simpan"), true) { pro.saveNotes(et.text.toString()); onToast("✓ Saved"); d.dismiss() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        d.show()
    }

    private fun showPageStats() {
        val js = "(function(){const t=(document.body.innerText||'').trim();const w=t?t.split(/\\s+/).length:0;return w+'|'+Math.max(1,Math.ceil(w/220))+'|'+document.querySelectorAll('a').length+'|'+document.querySelectorAll('img').length;})();"
        getWebView().evaluateJavascript(js) { raw ->
            val clean = raw.orEmpty().trim('"').split('|')
            val msg = if (clean.size == 4) "Words: ${clean[0]} · Read: ~${clean[1]} min · Links: ${clean[2]} · Images: ${clean[3]}" else "N/A"
            onToast(msg)
        }
    }

    private fun showColorPalette() {
        val js = "(function(){const s=new Set();document.querySelectorAll('*').forEach(e=>{if(s.size<10){const cs=getComputedStyle(e);if(cs.backgroundColor&&cs.backgroundColor!=='rgba(0, 0, 0, 0)')s.add(cs.backgroundColor);}});return Array.from(s).join('|');})();"
        getWebView().evaluateJavascript(js) { raw ->
            val colors = raw.orEmpty().trim('"').split('|').filter { it.isNotBlank() }
            val (d, root) = newSheet(); val p = pal()
            root.addView(lbl(if (rtl()) "ألوان الصفحة" else "Page Color Palette", 17f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })
            colors.forEach { c ->
                root.addView(chip(c, false) { copyText(c, "Copied $c") },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
            }
            d.show()
        }
    }

    private fun showExtractedLinks() {
        val js = "(function(){return Array.from(document.querySelectorAll('a[href]')).slice(0,50).map(a=>a.href).join('\\n');})();"
        getWebView().evaluateJavascript(js) { raw ->
            val text = org.json.JSONTokener(raw ?: "\"\"").nextValue().toString()
            showTextSheet(if (rtl()) "روابط الصفحة" else "Extracted Links", text)
        }
    }

    private fun showPageSource() {
        getWebView().evaluateJavascript("document.documentElement.outerHTML.slice(0,12000);") { raw ->
            val text = org.json.JSONTokener(raw ?: "\"\"").nextValue().toString()
            showTextSheet("HTML Source", text)
        }
    }

    private fun showConsoleLogs() {
        val text = if (pro.consoleLogs.isEmpty()) "No console logs yet." else pro.consoleLogs.joinToString("\n\n")
        showTextSheet("Mini DevTools Console", text)
    }

    private fun showPasswordGen() {
        val (d, root) = newSheet(); val p = pal()
        root.addView(lbl(if (rtl()) "مولّد كلمات المرور" else "Password Generator", 17f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })
        val out = lbl(ProFeatures.generatePassword(18), 16f, p.accent, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(12), dp(14), dp(12), dp(14)); background = cardBg(p.card, theme().start, 12)
        }
        root.addView(out, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        val r = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        r.addView(chip(if (rtl()) "جديدة" else "Regenerate", false) { out.text = ProFeatures.generatePassword(18) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) })
        r.addView(chip(if (rtl()) "نسخ" else "Copy", true) { copyText(out.text.toString(), "Password copied") },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(r); d.show()
    }

    private fun showQuickCalc() {
        val (d, root) = newSheet(); val p = pal()
        root.addView(lbl(if (rtl()) "حاسبة سريعة" else "Quick Calculator", 17f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })
        val et = EditText(activity).apply {
            hint = "e.g. (250 * 1.15) + 40"; setTextColor(p.text); setHintTextColor(p.dim)
            setPadding(dp(12), dp(10), dp(12), dp(10)); background = cardBg(p.card, p.border, 12)
        }
        val res = lbl("=", 20f, p.accent, true).apply { setPadding(dp(6), dp(10), dp(6), dp(10)) }
        root.addView(et, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(res)
        root.addView(chip(if (rtl()) "احسب" else "Calculate", true) {
            val ans = ProFeatures.evalMath(et.text.toString())
            res.text = if (ans != null) "= $ans" else "Invalid expression"
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        d.show()
    }

    private fun showTextSheet(title: String, body: String) {
        val (d, root) = newSheet(); val p = pal()
        val hdr = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(lbl(title, 16f, p.text, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        hdr.addView(chip(if (rtl()) "نسخ الكل" else "Copy All", true) { copyText(body, "Copied") })
        root.addView(hdr, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        val scroll = ScrollView(activity)
        scroll.addView(lbl(body, 11.5f, p.dim).apply { setTextIsSelectable(true) })
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360)))
        d.show()
    }
}
