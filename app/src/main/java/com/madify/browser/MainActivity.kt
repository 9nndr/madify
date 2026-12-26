package com.madify.browser

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var store: BrowserStore
    private lateinit var downloader: MadifyDownloader
    private lateinit var extManager: ExtensionsManager
    private lateinit var pro: ProFeatures
    private lateinit var sheets: UiSheets
    private lateinit var proSheets: ProSheets
    private lateinit var updater: Updater
    private lateinit var updateBanner: UpdateBanner
    private lateinit var webSplitContainer: LinearLayout
    private var secondWebView: WebView? = null
    private var autoScrollSpeed = 0
    private var autoRefreshSecs = 0
    private var autoRefreshCounter = 0
    private var grayscaleOn = false
    private var dyslexiaOn = false
    private var splitOn = false

    private lateinit var rootLayout: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var bottomBar: LinearLayout
    private lateinit var homeBtn: ImageView
    private lateinit var menuBtn: ImageView
    private lateinit var urlInput: EditText
    private lateinit var firePill: LinearLayout
    private lateinit var fireIcon: ImageView
    private lateinit var fireText: TextView
    private lateinit var tabCountBtn: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var contentFrame: FrameLayout
    private lateinit var nightOverlay: View
    private lateinit var homeView: FrameLayout
    private lateinit var craterView: LivingCraterView
    private lateinit var homeClock: TextView
    private lateinit var homeGreeting: TextView
    private lateinit var homeSearchBox: LinearLayout
    private lateinit var homeSearchIcon: ImageView
    private lateinit var homeSearch: EditText
    private lateinit var homeTiles: LinearLayout
    private lateinit var homeChipsGrid: LinearLayout
    private lateinit var webView: WebView

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private val detectedMedia = mutableSetOf<String>()
    private var desktopMode = false
    private var forceDarkMode = false
    private var nightFilterOn = false
    private var blockedCount = 0
    private val mobileUa by lazy { webView.settings.userAgentString }
    private val handler = Handler(Looper.getMainLooper())

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateClockAndMemory()
            checkEmberTabs()
            if (autoScrollSpeed > 0 && webView.visibility == View.VISIBLE) {
                webView.evaluateJavascript("window.scrollBy(0,${autoScrollSpeed * 6});", null)
            }
            if (autoRefreshSecs > 0 && activeTab().url != "madify://home") {
                autoRefreshCounter++
                if (autoRefreshCounter >= autoRefreshSecs) {
                    autoRefreshCounter = 0
                    webView.reload()
                }
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.load(this)
        store = BrowserStore(this).apply { loadAll() }
        downloader = MadifyDownloader(this).apply { load() }
        extManager = ExtensionsManager(this).apply { load() }
        pro = ProFeatures(this).apply { load() }
        proSheets = ProSheets(
            activity = this,
            store = store,
            pro = pro,
            downloader = downloader,
            getWebView = { webView },
            getUrl = { activeTab().url },
            getTitle = { activeTab().title },
            onOpenUrl = { openUrl(it) },
            onToggleAutoScroll = { spd -> autoScrollSpeed = spd; toast(if (spd == 0) "Auto-Scroll: OFF" else "Auto-Scroll: ON") },
            onSetAutoRefresh = { s -> autoRefreshSecs = s; autoRefreshCounter = 0; toast(if (s == 0) "Auto-Refresh: OFF" else "Auto-Refresh: ${s}s") },
            onToggleGrayscale = {
                grayscaleOn = !grayscaleOn
                webView.evaluateJavascript(
                    if (grayscaleOn) "document.documentElement.style.filter='grayscale(100%)';" else "document.documentElement.style.filter='';",
                    null
                )
            },
            onToggleDyslexia = {
                dyslexiaOn = !dyslexiaOn
                val js = if (dyslexiaOn)
                    "if(!document.getElementById('__md_dys')){const s=document.createElement('style');s.id='__md_dys';s.textContent='*{letter-spacing:0.06em!important;word-spacing:0.14em!important;line-height:1.8!important;}';document.head.appendChild(s);}"
                else "document.getElementById('__md_dys')?.remove();"
                webView.evaluateJavascript(js, null)
            },
            onToggleSplitScreen = { toggleSplitScreen() },
            onShowDownloads = { sheets.showDownloads() },
            onToast = { toast(it) }
        )

        tabs.add(BrowserTab(id = UUID.randomUUID().toString()))
        sheets = UiSheets(
            activity = this,
            store = store,
            downloader = downloader,
            extManager = extManager,
            onThemeChanged = { applyThemeAndDirection(); refreshHomeChips(); refreshBookmarkTiles(); rebuildBottomBar() },
            onOpenUrl = { openUrl(it) },
            onNewTab = { createNormalTab() },
            onNewPrivateTab = { createPrivateTab() },
            onNewEmber = { createEmberTab() },
            onDuplicateTab = { idx -> tabs.getOrNull(idx)?.let { tabs.add(it.copy(id = UUID.randomUUID().toString())); activeTabIndex = tabs.lastIndex; tabCountBtn.text = tabs.size.toString() } },
            onCloseOtherTabs = { val cur = activeTab(); tabs.clear(); tabs.add(cur); activeTabIndex = 0; tabCountBtn.text = "1" },
            onSwitchTab = { idx -> switchTab(idx) },
            onCloseTab = { idx -> closeTab(idx) },
            onTogglePin = { idx -> tabs.getOrNull(idx)?.let { it.pinned = !it.pinned } },
            onSleepOthers = { sleepOtherTabs() },
            onBookmarkPage = { bookmarkCurrentPage() },
            onFindInPage = { showFindDialog() },
            onTranslateLang = { lang -> TranslateEngine.translateActivePage(this, webView, lang) { msg -> toast(msg) } },
            onRestoreTranslate = { TranslateEngine.restoreOriginal(webView); toast("تمت استعادة النص الأصلي") },
            onZoomChange = { delta -> applyZoom((activeTab().zoom + delta).coerceIn(50, 220)) },
            onZoomReset = { applyZoom(100) },
            onToggleDesktop = { toggleDesktopMode() },
            onToggleForceDark = { forceDarkMode = !forceDarkMode; injectForceDark(); toast(if (forceDarkMode) "Force Dark: ON" else "Force Dark: OFF") },
            onToggleNightFilter = { nightFilterOn = !nightFilterOn; nightOverlay.visibility = if (nightFilterOn) View.VISIBLE else View.GONE },
            onToggleReaderMode = { injectReaderMode() },
            onCopyUrl = { copyCurrentUrl() },
            onSharePage = { shareCurrentPage() },
            onSaveOffline = { savePageOffline() },
            onScreenshot = { captureScreenshot() },
            onPrintPage = { printCurrentPage() },
            onSetVideoSpeed = { sp -> webView.evaluateJavascript("document.querySelectorAll('video').forEach(v=>{v.playbackRate=$sp;});", null); toast("Video ${sp}x") },
            onClearSiteData = { clearSiteData() },
            onReinjectExtensions = { extManager.injectEnabled(webView, activeTab().url) },
            isDesktop = { desktopMode },
            isForceDark = { forceDarkMode },
            isNightFilter = { nightFilterOn },
            getBlockedCount = { blockedCount },
            getTabs = { tabs },
            getActiveTabIndex = { activeTabIndex },
            getCurrentZoom = { activeTab().zoom },
            getDetectedMedia = { detectedMedia.toList() },
            getUsedMb = { currentUsedMb() },
            getFreeRamMb = { freeRamMb() },
            onCheckUpdate = { checkForUpdate() },
            installedVersion = {
                runCatching {
                    val pi = packageManager.getPackageInfo(packageName, 0)
                    val code = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
                    (pi.versionName ?: "") to code
                }.getOrDefault("" to 0)
            },
            knownRelease = { if (::updater.isInitialized) updater.latestKnown() else null },
            checkUpdateNow = { cb -> if (::updater.isInitialized) updater.check(force = true) { r -> cb(r) } else cb(null) },
            startUpdate = { r ->
                if (::updateBanner.isInitialized) { updateBanner.showRelease(r); updateBanner.beginDownload() }
            }
        )

        buildUi()
        applyThemeAndDirection()

        // In-app updater: a non-blocking strip, checked once per launch and when settings opens.
        updater = Updater(this)
        updateBanner = UpdateBanner(this, updater) {
            ThemeRegistry.palette(this, store.settings.mode, store.settings.accent)
        }
        rootLayout.addView(updateBanner, 2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        checkForUpdate()
        intent?.dataString?.let { openUrl(it) } ?: showHome()
        handler.post(tickRunnable)
    }

    /** Throttled inside Updater: one check per launch, then at most once every few hours. */
    private fun checkForUpdate() {
        if (!::updater.isInitialized) return
        updater.check { r ->
            if (r != null) runOnUiThread { if (!isFinishing && !isDestroyed) updateBanner.showRelease(r) }
        }
    }

    override fun onResume() {
        super.onResume()
        checkForUpdate()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildUi() {
        rootLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }
        homeBtn = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_INSIDE; setPadding(dp(7), dp(7), dp(7), dp(7)); setOnClickListener { showHome() } }
        urlInput = EditText(this).apply {
            setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 13f; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(12), 0)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) { openUrl(BrowserStore.resolveInput(text.toString(), store.settings.engine)); true } else false
            }
        }
        firePill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(4), dp(8), dp(4)); setOnClickListener { sheets.showFireMeter() }
        }
        fireIcon = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_INSIDE }
        fireText = TextView(this).apply { text = "0 MB"; textSize = 10.5f; typeface = Typeface.DEFAULT_BOLD; setSingleLine(true); includeFontPadding = false }
        firePill.addView(fireIcon, LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginEnd = dp(3) })
        firePill.addView(fireText)

        tabCountBtn = TextView(this).apply {
            text = "1"; textSize = 12.5f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; includeFontPadding = false; setTextColor(Color.WHITE)
            setOnClickListener { sheets.showTabs() }
        }
        menuBtn = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_INSIDE; setPadding(dp(6), dp(6), dp(6), dp(6)); setOnClickListener { sheets.showMainMenu() } }

        topBar.addView(homeBtn, LinearLayout.LayoutParams(dp(34), dp(34)))
        topBar.addView(urlInput, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
        topBar.addView(firePill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(30)))
        topBar.addView(tabCountBtn, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(5) })
        topBar.addView(menuBtn, LinearLayout.LayoutParams(dp(30), dp(34)).apply { marginStart = dp(2) })

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; visibility = View.GONE }
        contentFrame = FrameLayout(this)

        homeView = FrameLayout(this)
        craterView = LivingCraterView(this)
        homeView.addView(craterView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        val homeOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(22), dp(68), dp(22), dp(24))
        }
        homeClock = TextView(this).apply { textSize = 62f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE); setShadowLayer(16f, 0f, 4f, 0x99000000.toInt()) }
        homeGreeting = TextView(this).apply { textSize = 15f; gravity = Gravity.CENTER; setTextColor(0xEEFFFFFF.toInt()); setShadowLayer(10f, 0f, 2f, 0x99000000.toInt()) }
        homeSearchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(2), dp(16), dp(2))
            background = GradientDrawable().apply { setColor(0xCC1B1726.toInt()); cornerRadius = dp(26).toFloat(); setStroke(dp(1), 0x55FFFFFF) }
        }
        homeSearchIcon = ImageView(this).apply { setImageDrawable(VectorIcons.drawable(this@MainActivity, VectorIcons.Icon.SEARCH, 0xCCFFFFFF.toInt(), 18)) }
        homeSearch = EditText(this).apply {
            setSingleLine(true); imeOptions = EditorInfo.IME_ACTION_SEARCH; textSize = 14f; background = null
            setTextColor(Color.WHITE); setHintTextColor(0xBBFFFFFF.toInt()); setPadding(dp(10), dp(12), dp(10), dp(12))
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) { openUrl(BrowserStore.resolveInput(text.toString(), store.settings.engine)); true } else false
            }
        }
        homeSearchBox.addView(homeSearchIcon, LinearLayout.LayoutParams(dp(20), dp(20)))
        homeSearchBox.addView(homeSearch, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        homeTiles = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        homeChipsGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }

        homeOverlay.addView(homeClock, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        homeOverlay.addView(homeGreeting, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(26) })
        homeOverlay.addView(homeSearchBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)).apply { bottomMargin = dp(24) })
        homeOverlay.addView(homeTiles, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(22) })
        homeOverlay.addView(homeChipsGrid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        homeView.addView(homeOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.textZoom = 100
            settings.mediaPlaybackRequiresUserGesture = store.settings.noAutoplay
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val url = request?.url?.toString().orEmpty()
                    MediaSniffer.inspectNetworkUrl(url)
                    if (url.endsWith(".mp4") || url.endsWith(".webm") || url.endsWith(".mp3") || url.contains(".m3u8")) detectedMedia.add(url)
                    if (store.settings.adblock && !pro.isTrusted(activeTab().url) && BrowserStore.isBlocked(url)) {
                        blockedCount++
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
                    if (forceDarkMode) injectForceDark()
                    extManager.injectEnabled(this@apply, u)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                    progressBar.progress = newProgress
                }
                override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                    cm?.let { pro.logConsole("[${it.messageLevel()}] ${it.message()}") }
                    return super.onConsoleMessage(cm)
                }
            }
            setDownloadListener { url, _, cd, mime, _ ->
                val name = URLUtil.guessFileName(url, cd, mime)
                downloader.start(url, name)
                toast("${LangManager.tr("Unduhan")}: $name")
                sheets.showDownloads()
            }
        }

        // Night Warmth blue-light overlay (non-interactive)
        nightOverlay = View(this).apply {
            setBackgroundColor(0x28FF8A22)
            visibility = View.GONE
            isClickable = false
            isFocusable = false
        }

        webSplitContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        webSplitContainer.addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        contentFrame.addView(webSplitContainer, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        contentFrame.addView(homeView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        contentFrame.addView(nightOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)

        // Sleek Bottom Navigation Bar
        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }

        rootLayout.addView(topBar, LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        rootLayout.addView(progressBar, LinearLayout.LayoutParams.MATCH_PARENT, dp(2))
        rootLayout.addView(contentFrame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        rootLayout.addView(bottomBar, LinearLayout.LayoutParams.MATCH_PARENT, dp(46))
        setContentView(rootLayout)

        refreshHomeChips()
        refreshBookmarkTiles()
        rebuildBottomBar()
    }

    private fun rebuildBottomBar() {
        val pal = ThemeRegistry.palette(this, store.settings.mode, store.settings.accent)
        bottomBar.setBackgroundColor(pal.surface)
        bottomBar.removeAllViews()
        listOf(
            VectorIcons.Icon.BACK to { if (webView.canGoBack()) webView.goBack() else showHome() },
            VectorIcons.Icon.REFRESH to { if (activeTab().url != "madify://home") webView.reload() },
            VectorIcons.Icon.DOWNLOAD to { proSheets.showMediaHub() },
            VectorIcons.Icon.PUZZLE to { proSheets.showProToolbox() },
            VectorIcons.Icon.SHIELD to { sheets.showSiteShield() },
            VectorIcons.Icon.MENU to { sheets.showMainMenu() }
        ).forEach { (ic, act) ->
            val btn = ImageView(this).apply {
                setImageDrawable(VectorIcons.drawable(this@MainActivity, ic, pal.text, 20))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setOnClickListener { act() }
            }
            bottomBar.addView(btn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun applyThemeAndDirection() {
        val pal = ThemeRegistry.palette(this, store.settings.mode, store.settings.accent)
        val theme = ThemeRegistry.themeAt(store.settings.accent)
        rootLayout.layoutDirection = if (LangManager.isRtl()) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        rootLayout.setBackgroundColor(pal.bg)
        topBar.setBackgroundColor(pal.surface)
        window.statusBarColor = pal.surface
        window.navigationBarColor = pal.surface

        homeBtn.setImageDrawable(VectorIcons.drawable(this, VectorIcons.Icon.HOME, pal.text, 19))
        menuBtn.setImageDrawable(VectorIcons.drawable(this, VectorIcons.Icon.MENU, pal.text, 19))
        fireIcon.setImageDrawable(VectorIcons.drawable(this, VectorIcons.Icon.FLAME, pal.accent, 13))
        fireText.setTextColor(pal.accent)
        firePill.background = GradientDrawable().apply { setColor(pal.card); cornerRadius = dp(15).toFloat(); setStroke(dp(1), pal.border) }

        urlInput.hint = LangManager.tr("Cari di web atau ketik alamat")
        urlInput.setTextColor(pal.text); urlInput.setHintTextColor(pal.dim)
        urlInput.background = GradientDrawable().apply { setColor(pal.card); cornerRadius = dp(18).toFloat(); setStroke(dp(1), pal.border) }
        tabCountBtn.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(theme.start, theme.end)).apply { cornerRadius = dp(9).toFloat() }
        tabCountBtn.text = tabs.size.toString()

        craterView.wallpaperIndex = store.settings.wallpaper.removePrefix("tema:").toIntOrNull() ?: 0
        craterView.liveTime = store.settings.liveWall
        homeSearch.hint = LangManager.tr("Cari di web atau ketik alamat")
    }

    /** Fixed smooth Zoom scaling (fixes shrinking/clipping bug!). */
    private fun applyZoom(zoomPct: Int) {
        activeTab().zoom = zoomPct
        webView.settings.textZoom = zoomPct
        // Apply proportional CSS zoom on the document root so layout & images scale cleanly too
        val scale = zoomPct / 100f
        webView.evaluateJavascript("if(document.body){document.body.style.zoom='$scale';}", null)
        toast("Zoom $zoomPct%")
    }

    private fun toggleDesktopMode() {
        desktopMode = !desktopMode
        webView.settings.userAgentString = if (desktopMode)
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        else mobileUa
        if (activeTab().url != "madify://home") webView.reload()
        toast(if (desktopMode) "Desktop Mode: ON" else "Mobile Mode")
    }

    private fun injectForceDark() {
        val js = if (forceDarkMode)
            "if(!document.getElementById('__md_fd')){const s=document.createElement('style');s.id='__md_fd';s.textContent='html{filter:invert(0.92) hue-rotate(180deg)!important;background:#111!important;}img,video,picture,canvas{filter:invert(1) hue-rotate(180deg)!important;}';document.head.appendChild(s);}"
        else "document.getElementById('__md_fd')?.remove();"
        webView.evaluateJavascript(js, null)
    }

    private fun injectReaderMode() {
        val js = """
            (function(){
              const el = document.querySelector('article, main') || document.body;
              const html = el.innerHTML;
              document.body.innerHTML = '<div style="max-width:680px;margin:24px auto;padding:18px;font-family:sans-serif;font-size:18px;line-height:1.85;background:#14121c;color:#f0edf7;border-radius:14px;">' + html + '</div>';
              document.body.style.background = '#0d0b14';
            })();
        """
        webView.evaluateJavascript(js, null)
        toast(if (LangManager.isRtl()) "وضع القراءة" else "Reader Mode")
    }

    private fun copyCurrentUrl() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("URL", activeTab().url))
        toast(if (LangManager.isRtl()) "تم نسخ الرابط" else "URL copied")
    }

    private fun shareCurrentPage() {
        val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, activeTab().url) }
        startActivity(Intent.createChooser(i, activeTab().title))
    }

    private fun savePageOffline() {
        runCatching {
            val dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
            val file = File(dir, "madify_${System.currentTimeMillis()}.mht")
            webView.saveWebArchive(file.absolutePath)
            toast("Saved: ${file.name}")
        }.onFailure { toast("Save failed") }
    }

    private fun captureScreenshot() {
        runCatching {
            val bmp = Bitmap.createBitmap(webView.width.coerceAtLeast(1), webView.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp); contentFrame.draw(c)
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Madify").apply { mkdirs() }
            val f = File(dir, "madify_${System.currentTimeMillis()}.png")
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            toast("Screenshot: ${f.name}")
        }.onFailure { toast("Screenshot failed") }
    }

    private fun printCurrentPage() {
        val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = webView.createPrintDocumentAdapter(activeTab().title.ifBlank { "Madify" })
        pm.print("Madify Page", adapter, PrintAttributes.Builder().build())
    }

    private fun clearSiteData() {
        CookieManager.getInstance().removeAllCookies(null)
        webView.clearCache(true)
        webView.clearFormData()
        WebStorage.getInstance().deleteAllData()
        toast(if (LangManager.isRtl()) "تم مسح الكوكيز والكاش" else "Cookies & cache cleared")
    }

    private fun refreshHomeChips() {
        homeChipsGrid.removeAllViews()
        val pal = ThemeRegistry.palette(this, store.settings.mode, store.settings.accent)
        val items = listOf(
            Triple(VectorIcons.Icon.FLAME, LangManager.tr("Tab Bara"), pal.accent) to { createEmberTab() },
            Triple(VectorIcons.Icon.PUZZLE, if (LangManager.isRtl()) "الأدوات" else "Extensions", Color.WHITE) to { sheets.showExtensions() },
            Triple(VectorIcons.Icon.DOWNLOAD, LangManager.tr("Unduhan"), Color.WHITE) to { sheets.showDownloads() },
            Triple(VectorIcons.Icon.SETTINGS, LangManager.tr("Pengaturan"), Color.WHITE) to { sheets.showSettings() }
        )
        for (r in 0..1) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0..1) {
                val (meta, act) = items[r * 2 + c]
                val chip = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                    setPadding(dp(10), dp(11), dp(10), dp(11))
                    background = GradientDrawable().apply { setColor(0xC21B1726.toInt()); cornerRadius = dp(16).toFloat(); setStroke(dp(1), 0x44FFFFFF) }
                    setOnClickListener { act() }
                    addView(ImageView(this@MainActivity).apply { setImageDrawable(VectorIcons.drawable(this@MainActivity, meta.first, meta.third, 16)) },
                        LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(7) })
                    addView(TextView(this@MainActivity).apply { text = meta.second; textSize = 12.5f; setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setTextColor(Color.WHITE); includeFontPadding = false })
                }
                row.addView(chip, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4); marginEnd = dp(4); bottomMargin = dp(8) })
            }
            homeChipsGrid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun refreshBookmarkTiles() {
        homeTiles.removeAllViews()
        store.bookmarks.take(4).forEachIndexed { idx, bm ->
            val theme = ThemeRegistry.themeAt((idx * 3 + store.settings.accent) % ThemeRegistry.THEMES.size)
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setOnClickListener { openUrl(bm.url) } }
            val tile = TextView(this).apply {
                text = bm.title.take(1).uppercase(); textSize = 21f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(theme.start, theme.end)).apply { cornerRadius = dp(16).toFloat() }
            }
            val caption = TextView(this).apply {
                text = bm.title.ifBlank { BrowserStore.hostOf(bm.url) }; textSize = 11f; setTextColor(0xEEFFFFFF.toInt())
                gravity = Gravity.CENTER; setSingleLine(true); ellipsize = TextUtils.TruncateAt.END; setShadowLayer(6f, 0f, 2f, 0xAA000000.toInt())
            }
            col.addView(tile, LinearLayout.LayoutParams(dp(54), dp(54)).apply { bottomMargin = dp(5) })
            col.addView(caption, LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT))
            homeTiles.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun activeTab(): BrowserTab = tabs[activeTabIndex.coerceIn(0, tabs.lastIndex)]
    private fun showHome() { activeTab().url = "madify://home"; activeTab().title = "Madify"; homeView.visibility = View.VISIBLE; webView.visibility = View.GONE; urlInput.setText(""); refreshBookmarkTiles() }
    @SuppressLint("SetJavaScriptEnabled")
    private fun toggleSplitScreen() {
        splitOn = !splitOn
        if (splitOn) {
            val w2 = secondWebView ?: WebView(this).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                loadUrl("https://www.google.com")
            }.also { secondWebView = it }
            if (w2.parent == null) {
                webSplitContainer.addView(w2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            }
            toast("Split-Screen: ON")
        } else {
            secondWebView?.let { webSplitContainer.removeView(it) }
            toast("Split-Screen: OFF")
        }
    }

    private fun openUrl(url: String) {
        if (url == "madify://home") { showHome(); return }
        detectedMedia.clear()
        MediaSniffer.clear(); activeTab().apply { this.url = url; sleeping = false; lastActiveAt = System.currentTimeMillis() }
        homeView.visibility = View.GONE; webView.visibility = View.VISIBLE
        webView.settings.textZoom = activeTab().zoom; webView.settings.mediaPlaybackRequiresUserGesture = store.settings.noAutoplay
        webView.loadUrl(url); urlInput.setText(url)
    }
    private fun createNormalTab() { tabs.add(BrowserTab(UUID.randomUUID().toString())); activeTabIndex = tabs.lastIndex; tabCountBtn.text = tabs.size.toString(); showHome() }
    private fun createPrivateTab() { tabs.add(BrowserTab(UUID.randomUUID().toString(), title = if (LangManager.isRtl()) "تبويب خاص" else "Private", isPrivate = true)); activeTabIndex = tabs.lastIndex; tabCountBtn.text = tabs.size.toString(); showHome() }
    private fun createEmberTab() {
        val expires = System.currentTimeMillis() + store.settings.burnMin * 60_000L
        tabs.add(BrowserTab(UUID.randomUUID().toString(), title = LangManager.tr("Tab Bara"), isPrivate = true, isEmber = true, emberExpiresAt = expires))
        activeTabIndex = tabs.lastIndex; tabCountBtn.text = tabs.size.toString()
        toast(LangManager.trf("Tab Bara  ·  hangus dalam {} menit  ·  tanpa riwayat", store.settings.burnMin)); showHome()
    }
    private fun switchTab(idx: Int) { activeTabIndex = idx.coerceIn(0, tabs.lastIndex); val t = activeTab(); if (t.url == "madify://home") showHome() else openUrl(t.url) }
    private fun closeTab(idx: Int) { if (idx !in tabs.indices) return; tabs.removeAt(idx); if (tabs.isEmpty()) tabs.add(BrowserTab(UUID.randomUUID().toString())); activeTabIndex = activeTabIndex.coerceIn(0, tabs.lastIndex); tabCountBtn.text = tabs.size.toString(); switchTab(activeTabIndex) }
    private fun checkEmberTabs() {
        val now = System.currentTimeMillis(); val expired = tabs.filter { it.isEmber && it.emberExpiresAt in 1..now }
        if (expired.isEmpty()) return; tabs.removeAll(expired.toSet()); CookieManager.getInstance().removeAllCookies(null); webView.clearCache(true)
        if (tabs.isEmpty()) tabs.add(BrowserTab(UUID.randomUUID().toString())); activeTabIndex = activeTabIndex.coerceIn(0, tabs.lastIndex); tabCountBtn.text = tabs.size.toString(); showHome()
    }
    private fun sleepOtherTabs() { var c = 0; tabs.forEachIndexed { idx, t -> if (idx != activeTabIndex && !t.sleeping && !store.isAwakeSite(t.url)) { t.sleeping = true; c++ } }; webView.freeMemory(); System.gc(); toast("$c") }
    private fun bookmarkCurrentPage() { val t = activeTab(); if (!t.url.startsWith("madify://")) { store.bookmarks.add(Bookmark(t.url, t.title)); store.saveBookmarks(); refreshBookmarkTiles(); toast(LangManager.tr("Simpan")) } }
    private fun showFindDialog() {
        val input = EditText(this).apply { hint = LangManager.tr("Cari di halaman"); inputType = InputType.TYPE_CLASS_TEXT }
        AlertDialog.Builder(this).setTitle(LangManager.tr("Cari di halaman")).setView(input)
            .setPositiveButton("OK") { _, _ -> webView.findAllAsync(input.text.toString()) }
            .setNegativeButton(LangManager.tr("Batal")) { _, _ -> webView.clearMatches() }.show()
    }
    private fun currentUsedMb(): Long { val rt = Runtime.getRuntime(); return ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L) }
    private fun freeRamMb(): Long { val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager; val mi = ActivityManager.MemoryInfo(); am.getMemoryInfo(mi); return mi.availMem / (1024L * 1024L) }
    private fun updateClockAndMemory() {
        val pattern = if ((store.settings.homeMask and 2) != 0) "hh:mm a" else "HH:mm"
        homeClock.text = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
        homeGreeting.text = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())
        val used = currentUsedMb(); fireText.text = LangManager.holdUnits("$used MB")
        craterView.heat = (used.toFloat() / store.settings.memLimitMb.coerceAtLeast(256L).toFloat()).coerceIn(0.08f, 1f)
    }
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
