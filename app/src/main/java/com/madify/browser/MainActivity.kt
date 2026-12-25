package com.madify.browser

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var store: BrowserStore
    private lateinit var downloader: MadifyDownloader
    private lateinit var sheets: UiSheets

    private lateinit var rootLayout: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var urlInput: EditText
    private lateinit var fireBadge: TextView
    private lateinit var tabCountBtn: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var contentFrame: FrameLayout
    private lateinit var homeView: FrameLayout
    private lateinit var craterView: LivingCraterView
    private lateinit var homeClock: TextView
    private lateinit var homeGreeting: TextView
    private lateinit var homeSearch: EditText
    private lateinit var homeTiles: LinearLayout
    private lateinit var homeChips: LinearLayout
    private lateinit var webView: WebView

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private val detectedMedia = mutableSetOf<String>()
    private val handler = Handler(Looper.getMainLooper())

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateClockAndMemory()
            checkEmberTabs()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.load(this)
        store = BrowserStore(this).apply { loadAll() }
        downloader = MadifyDownloader(this).apply { load() }

        tabs.add(BrowserTab(id = UUID.randomUUID().toString()))
        sheets = UiSheets(
            activity = this,
            store = store,
            downloader = downloader,
            onThemeChanged = { applyThemeAndDirection(); refreshHomeChips(); refreshBookmarkTiles() },
            onOpenUrl = { openUrl(it) },
            onNewTab = { createNormalTab() },
            onNewEmber = { createEmberTab() },
            onSwitchTab = { idx -> switchTab(idx) },
            onCloseTab = { idx -> closeTab(idx) },
            onTogglePin = { idx -> tabs.getOrNull(idx)?.let { it.pinned = !it.pinned } },
            onSleepOthers = { sleepOtherTabs() },
            onBookmarkPage = { bookmarkCurrentPage() },
            onFindInPage = { showFindDialog() },
            onTranslate = { translatePage() },
            onZoomChange = { delta ->
                activeTab().zoom = (activeTab().zoom + delta).coerceIn(60, 200)
                webView.settings.textZoom = activeTab().zoom
            },
            getTabs = { tabs },
            getActiveTabIndex = { activeTabIndex },
            getCurrentZoom = { activeTab().zoom },
            getDetectedMedia = { detectedMedia.toList() },
            getUsedMb = { currentUsedMb() },
            getFreeRamMb = { freeRamMb() }
        )

        buildUi()
        applyThemeAndDirection()
        intent?.dataString?.let { openUrl(it) } ?: showHome()
        handler.post(tickRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildUi() {
        rootLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val homeBtn = iconButton("⌂") { showHome() }
        urlInput = EditText(this).apply {
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 14f
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    openUrl(BrowserStore.resolveInput(text.toString(), store.settings.engine))
                    true
                } else false
            }
        }
        fireBadge = iconButton("🔥 0 MB") { sheets.showFireMeter() }.apply { textSize = 11.5f; setPadding(dp(4), 0, dp(4), 0) }
        tabCountBtn = iconButton("1") { sheets.showTabs() }.apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD }
        val menuBtn = iconButton("⋮") { sheets.showMainMenu() }

        topBar.addView(homeBtn, LinearLayout.LayoutParams(dp(34), dp(36)))
        topBar.addView(urlInput, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginStart = dp(6); marginEnd = dp(6) })
        topBar.addView(fireBadge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)))
        topBar.addView(tabCountBtn, LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginStart = dp(4) })
        topBar.addView(menuBtn, LinearLayout.LayoutParams(dp(32), dp(36)))

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; visibility = View.GONE
        }
        contentFrame = FrameLayout(this)

        homeView = FrameLayout(this)
        craterView = LivingCraterView(this)
        homeView.addView(craterView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        val homeOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(72), dp(22), dp(24))
        }
        homeClock = TextView(this).apply {
            textSize = 58f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
            setShadowLayer(12f, 0f, 4f, 0x88000000.toInt())
        }
        homeGreeting = TextView(this).apply {
            textSize = 15f; setTextColor(0xEEFFFFFF.toInt())
            setShadowLayer(8f, 0f, 2f, 0x88000000.toInt())
        }
        homeSearch = EditText(this).apply {
            setSingleLine(true); imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextColor(Color.WHITE); setHintTextColor(0xCCFFFFFF.toInt())
            background = GradientDrawable().apply {
                setColor(0xB81C1828.toInt()); cornerRadius = dp(26).toFloat()
                setStroke(dp(1), 0x66FFFFFF)
            }
            setPadding(dp(20), dp(13), dp(20), dp(13))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    openUrl(BrowserStore.resolveInput(text.toString(), store.settings.engine))
                    true
                } else false
            }
        }
        homeTiles = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        homeChips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }

        homeOverlay.addView(homeClock)
        homeOverlay.addView(homeGreeting, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(28) })
        homeOverlay.addView(homeSearch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(24) })
        homeOverlay.addView(homeTiles, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(22) })
        homeOverlay.addView(homeChips)
        homeView.addView(homeOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mediaPlaybackRequiresUserGesture = store.settings.noAutoplay
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val url = request?.url?.toString().orEmpty()
                    if (url.endsWith(".mp4") || url.endsWith(".webm") || url.endsWith(".mp3") || url.contains(".m3u8")) {
                        detectedMedia.add(url)
                    }
                    if (store.settings.adblock && BrowserStore.isBlocked(url)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }
                override fun onPageFinished(view: WebView?, url: String?) {
                    val u = url.orEmpty(); val t = view?.title.orEmpty()
                    activeTab().let { tab ->
                        tab.url = u; tab.title = t.ifBlank { u }
                        if (!tab.isPrivate && !tab.isEmber) store.recordVisit(u, tab.title)
                    }
                    urlInput.setText(u); progressBar.visibility = View.GONE
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                    progressBar.progress = newProgress
                }
            }
            setDownloadListener { url, _, cd, mime, _ ->
                val name = URLUtil.guessFileName(url, cd, mime)
                downloader.start(url, name)
                Toast.makeText(this@MainActivity, "${LangManager.tr("Unduhan")}: $name", Toast.LENGTH_SHORT).show()
                sheets.showDownloads()
            }
        }

        contentFrame.addView(webView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        contentFrame.addView(homeView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        rootLayout.addView(topBar, LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        rootLayout.addView(progressBar, LinearLayout.LayoutParams.MATCH_PARENT, dp(2))
        rootLayout.addView(contentFrame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(rootLayout)

        refreshHomeChips()
        refreshBookmarkTiles()
    }

    private fun applyThemeAndDirection() {
        val pal = ThemeRegistry.palette(this, store.settings.mode, store.settings.accent)
        val theme = ThemeRegistry.themeAt(store.settings.accent)
        rootLayout.layoutDirection = if (LangManager.isRtl()) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        rootLayout.setBackgroundColor(pal.bg)
        topBar.setBackgroundColor(pal.surface)
        window.statusBarColor = pal.surface
        window.navigationBarColor = pal.bg

        urlInput.hint = LangManager.tr("Cari di web atau ketik alamat")
        urlInput.setTextColor(pal.text)
        urlInput.setHintTextColor(pal.dim)
        urlInput.background = GradientDrawable().apply {
            setColor(pal.card); cornerRadius = dp(18).toFloat(); setStroke(dp(1), pal.border)
        }
        fireBadge.setTextColor(pal.accent)
        tabCountBtn.setTextColor(Color.WHITE)
        tabCountBtn.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(theme.start, theme.end)).apply {
            cornerRadius = dp(9).toFloat()
        }
        tabCountBtn.text = tabs.size.toString()

        craterView.wallpaperIndex = store.settings.wallpaper.removePrefix("tema:").toIntOrNull() ?: 0
        craterView.liveTime = store.settings.liveWall
        homeSearch.hint = LangManager.tr("Cari di web atau ketik alamat")
    }

    private fun refreshHomeChips() {
        homeChips.removeAllViews()
        listOf(
            "🔥 ${LangManager.tr("Tab Bara")}" to { createEmberTab() },
            "★ ${LangManager.tr("Bookmark")}" to { sheets.showBookmarks() },
            "↓ ${LangManager.tr("Unduhan")}" to { sheets.showDownloads() },
            "⚙ ${LangManager.tr("Pengaturan")}" to { sheets.showSettings() }
        ).forEach { (lbl, act) -> homeChips.addView(chipButton(lbl, act)) }
    }

    private fun refreshBookmarkTiles() {
        homeTiles.removeAllViews()
        store.bookmarks.take(4).forEachIndexed { idx, bm ->
            val theme = ThemeRegistry.themeAt((idx * 3 + store.settings.accent) % ThemeRegistry.THEMES.size)
            val tile = TextView(this).apply {
                text = bm.title.take(1).uppercase()
                textSize = 20f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(theme.start, theme.end)).apply {
                    cornerRadius = dp(15).toFloat()
                }
                setOnClickListener { openUrl(bm.url) }
            }
            homeTiles.addView(tile, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginStart = dp(8); marginEnd = dp(8) })
        }
    }

    private fun activeTab(): BrowserTab = tabs[activeTabIndex.coerceIn(0, tabs.lastIndex)]

    private fun showHome() {
        activeTab().url = "madify://home"; activeTab().title = "Madify"
        homeView.visibility = View.VISIBLE; webView.visibility = View.GONE
        urlInput.setText(""); refreshBookmarkTiles()
    }

    private fun openUrl(url: String) {
        if (url == "madify://home") { showHome(); return }
        detectedMedia.clear()
        activeTab().apply { this.url = url; sleeping = false; lastActiveAt = System.currentTimeMillis() }
        homeView.visibility = View.GONE; webView.visibility = View.VISIBLE
        webView.settings.textZoom = activeTab().zoom
        webView.settings.mediaPlaybackRequiresUserGesture = store.settings.noAutoplay
        webView.loadUrl(url); urlInput.setText(url)
    }

    private fun createNormalTab() {
        tabs.add(BrowserTab(UUID.randomUUID().toString()))
        activeTabIndex = tabs.lastIndex; tabCountBtn.text = tabs.size.toString(); showHome()
    }

    private fun createEmberTab() {
        val expires = System.currentTimeMillis() + store.settings.burnMin * 60_000L
        tabs.add(BrowserTab(UUID.randomUUID().toString(), title = "🔥 ${LangManager.tr("Tab Bara")}", isPrivate = true, isEmber = true, emberExpiresAt = expires))
        activeTabIndex = tabs.lastIndex; tabCountBtn.text = tabs.size.toString()
        Toast.makeText(this, LangManager.trf("Tab Bara  ·  hangus dalam {} menit  ·  tanpa riwayat", store.settings.burnMin), Toast.LENGTH_SHORT).show()
        showHome()
    }

    private fun switchTab(idx: Int) {
        activeTabIndex = idx.coerceIn(0, tabs.lastIndex)
        val t = activeTab()
        if (t.url == "madify://home") showHome() else openUrl(t.url)
    }

    private fun closeTab(idx: Int) {
        if (idx !in tabs.indices) return
        tabs.removeAt(idx)
        if (tabs.isEmpty()) tabs.add(BrowserTab(UUID.randomUUID().toString()))
        activeTabIndex = activeTabIndex.coerceIn(0, tabs.lastIndex)
        tabCountBtn.text = tabs.size.toString()
        switchTab(activeTabIndex)
    }

    private fun checkEmberTabs() {
        val now = System.currentTimeMillis()
        val expired = tabs.filter { it.isEmber && it.emberExpiresAt in 1..now }
        if (expired.isEmpty()) return
        tabs.removeAll(expired.toSet())
        CookieManager.getInstance().removeAllCookies(null)
        webView.clearCache(true)
        if (tabs.isEmpty()) tabs.add(BrowserTab(UUID.randomUUID().toString()))
        activeTabIndex = activeTabIndex.coerceIn(0, tabs.lastIndex)
        tabCountBtn.text = tabs.size.toString()
        Toast.makeText(this, "🔥 ${LangManager.tr("Tab Bara")} — wiped", Toast.LENGTH_SHORT).show()
        showHome()
    }

    private fun sleepOtherTabs() {
        var count = 0
        tabs.forEachIndexed { idx, t ->
            if (idx != activeTabIndex && !t.sleeping && !store.isAwakeSite(t.url)) { t.sleeping = true; count++ }
        }
        webView.freeMemory(); System.gc()
        Toast.makeText(this, "💤 $count", Toast.LENGTH_SHORT).show()
    }

    private fun bookmarkCurrentPage() {
        val t = activeTab()
        if (!t.url.startsWith("madify://")) {
            store.bookmarks.add(Bookmark(t.url, t.title)); store.saveBookmarks(); refreshBookmarkTiles()
            Toast.makeText(this, LangManager.tr("Simpan"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showFindDialog() {
        val input = EditText(this).apply { hint = LangManager.tr("Cari di halaman"); inputType = InputType.TYPE_CLASS_TEXT }
        AlertDialog.Builder(this).setTitle(LangManager.tr("Cari di halaman")).setView(input)
            .setPositiveButton("OK") { _, _ -> webView.findAllAsync(input.text.toString()) }
            .setNegativeButton(LangManager.tr("Batal")) { _, _ -> webView.clearMatches() }.show()
    }

    private fun translatePage() {
        val target = store.settings.trLang.ifBlank { LangManager.code().substringBefore('-') }
        openUrl("https://translate.google.com/translate?sl=auto&tl=$target&u=${Uri.encode(activeTab().url)}")
    }

    private fun currentUsedMb(): Long {
        val rt = Runtime.getRuntime()
        return ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)
    }

    private fun freeRamMb(): Long {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi)
        return mi.availMem / (1024L * 1024L)
    }

    private fun updateClockAndMemory() {
        val pattern = if ((store.settings.homeMask and 2) != 0) "hh:mm a" else "HH:mm"
        homeClock.text = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
        homeGreeting.text = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
        val used = currentUsedMb()
        fireBadge.text = LangManager.holdUnits("🔥 $used MB")
        val limit = store.settings.memLimitMb.coerceAtLeast(256L).toFloat()
        craterView.heat = (used.toFloat() / limit).coerceIn(0.08f, 1f)
    }

    private fun iconButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label; textSize = 18f; gravity = Gravity.CENTER; setOnClickListener { onClick() }
    }

    private fun chipButton(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label; textSize = 11.5f; setTextColor(Color.WHITE)
        setPadding(dp(11), dp(8), dp(11), dp(8))
        background = GradientDrawable().apply {
            setColor(0xAA1C1828.toInt()); cornerRadius = dp(16).toFloat(); setStroke(dp(1), 0x55FFFFFF)
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(4); marginEnd = dp(4)
        }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
