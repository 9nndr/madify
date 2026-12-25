package com.madify.browser

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Settings(
    var engine: Int = 0,
    var adblock: Boolean = true,
    var sleepSecs: Long = 30,
    var discardMin: Long = 0,
    var restore: Boolean = true,
    var bookmarkBar: Boolean = true,
    var barHome: Boolean = false,
    var wallpaper: String = "tema:0",
    var accent: Int = 0,
    var mode: Int = 1, // 0=system, 1=dark, 2=light, 3=amoled
    var liveWall: Boolean = true,
    var memLimitMb: Long = 800,
    var burnMin: Long = 10,
    var lang: Int = 4, // Arabic default for user; switchable to all 6
    var dns: Int = 0,
    var dnsOwn: String = "",
    var updates: Boolean = true,
    var welcomed: Boolean = false,
    var compact: Boolean = false,
    var toolsMask: Int = 0x7F,
    var homeMask: Int = 0b11101,
    var awake: MutableList<String> = mutableListOf(),
    var trLang: String = "",
    var trQuick: Boolean = false,
    var noAutoplay: Boolean = false
)

data class Bookmark(var url: String, var title: String, var folder: String = "")
data class Visit(val url: String, val title: String, val time: Long)
data class TabGroup(val color: Int, var name: String, var collapsed: Boolean = false)
data class BrowserTab(
    val id: String,
    var url: String = "madify://home",
    var title: String = "Madify",
    var pinned: Boolean = false,
    var group: Int = 0,
    var isPrivate: Boolean = false,
    var isEmber: Boolean = false,
    var emberExpiresAt: Long = 0L,
    var sleeping: Boolean = false,
    var lastActiveAt: Long = System.currentTimeMillis(),
    var zoom: Int = 100
)

/**
 * Port of Madify-Source/src/store.rs
 */
class BrowserStore(private val context: Context) {
    companion object {
        const val HISTORY_MAX = 5000

        val ENGINES: List<Pair<String, String>> = listOf(
            "Google" to "https://www.google.com/search?q=",
            "DuckDuckGo" to "https://duckduckgo.com/?q=",
            "Bing" to "https://www.bing.com/search?q=",
            "Brave" to "https://search.brave.com/search?q=",
            "Ecosia" to "https://www.ecosia.org/search?q="
        )

        /** Exact ad and tracker blocklist from Madify-Source/src/store.rs */
        val BLOCKED: Set<String> = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com",
            "adservice.google.com", "amazon-adsystem.com", "adnxs.com", "adsrvr.org", "criteo.com",
            "criteo.net", "taboola.com", "outbrain.com", "rubiconproject.com", "pubmatic.com", "openx.net",
            "casalemedia.com", "scorecardresearch.com", "quantserve.com", "moatads.com", "adform.net",
            "smartadserver.com", "bidswitch.net", "yieldmo.com", "sharethrough.com", "3lift.com",
            "teads.tv", "mgid.com", "revcontent.com", "propellerads.com", "popads.net", "popcash.net",
            "adsterra.com", "exoclick.com", "hotjar.com", "mouseflow.com", "fullstory.com",
            "crazyegg.com", "chartbeat.com", "adcolony.com", "serving-sys.com", "media.net",
            "zedo.com", "adroll.com", "demdex.net", "bluekai.com", "innity.com", "innity.net",
            "googletagservices.com", "googletagmanager.com", "app-measurement.com", "branch.io", "amplitude.com",
            "mixpanel.com", "segment.io", "segment.com", "heapanalytics.com", "kissmetrics.com", "ads-twitter.com",
            "static.ads-twitter.com", "analytics.tiktok.com", "ads.tiktok.com", "pixel.spotify.com",
            "adeventtracker.spotify.com", "analytics.spotify.com", "ads.yahoo.com", "advertising.com",
            "2mdn.net", "indexww.com", "contextweb.com", "lijit.com", "sonobi.com", "spotxchange.com",
            "spotx.tv", "adsafeprotected.com", "adsymptotic.com", "agkn.com", "rlcdn.com", "crwdcntrl.net",
            "everesttech.net", "gumgum.com", "districtm.io", "yieldlab.net", "improvedigital.com",
            "onetag.com", "richaudience.com", "adyoulike.com", "connatix.com", "vidazoo.com",
            "aniview.com", "primis.tech", "smaato.net", "inmobi.com", "applovin.com", "vungle.com",
            "chartboost.com", "mopub.com", "tapad.com", "liadm.com", "id5-sync.com", "pubnative.net",
            "adkernel.com", "smartclip.net", "adtelligent.com", "clarity.ms", "mc.yandex.ru",
            "matomo.cloud", "stats.wp.com", "quantcast.com", "cxense.com", "permutive.com", "tynt.com",
            "parsely.com", "nr-data.net", "bugsnag.com", "juicyads.com", "trafficjunky.com",
            "hilltopads.net", "clickadu.com", "a-mo.net", "admaven.com", "mgid.net", "revcontent.net"
        )

        fun hostOf(url: String): String = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")

        fun isBlocked(url: String): Boolean {
            val host = hostOf(url)
            if (host.isEmpty()) return false
            return BLOCKED.any { d -> host == d || host.endsWith(".$d") }
        }

        fun resolveInput(raw: String, engineIndex: Int): String {
            val q = raw.trim()
            if (q.isEmpty()) return "madify://home"
            if (q.startsWith("http://") || q.startsWith("https://") || q.startsWith("madify://")) return q
            if (!q.contains(' ') && q.contains('.') && q.length >= 4) return "https://$q"
            val base = ENGINES[engineIndex.coerceIn(0, ENGINES.lastIndex)].second
            return base + Uri.encode(q)
        }
    }

    var activeProfile: String = "default"
        private set

    var settings: Settings = Settings()
    val bookmarks: MutableList<Bookmark> = mutableListOf()
    val history: MutableList<Visit> = mutableListOf()
    val groups: MutableList<TabGroup> = mutableListOf()
    val profiles: MutableList<String> = mutableListOf("default")

    private fun profileDir(name: String = activeProfile): File =
        File(context.filesDir, "profiles/$name").apply { mkdirs() }

    fun loadAll() {
        loadProfiles()
        loadSettings()
        loadBookmarks()
        loadHistory()
        LangManager.set(settings.lang)
    }

    fun switchProfile(name: String) {
        if (!profiles.contains(name)) profiles.add(name)
        activeProfile = name
        saveProfiles()
        loadAll()
    }

    private fun loadProfiles() {
        val f = File(context.filesDir, "profiles.json")
        if (!f.exists()) return
        runCatching {
            val o = JSONObject(f.readText())
            activeProfile = o.optString("active", "default")
            profiles.clear()
            val arr = o.optJSONArray("list") ?: JSONArray().put("default")
            for (i in 0 until arr.length()) profiles.add(arr.getString(i))
            if (profiles.isEmpty()) profiles.add("default")
        }
    }

    fun saveProfiles() {
        val o = JSONObject()
            .put("active", activeProfile)
            .put("list", JSONArray(profiles))
        File(context.filesDir, "profiles.json").writeText(o.toString())
    }

    fun loadSettings() {
        val f = File(profileDir(), "settings.json")
        if (!f.exists()) {
            settings = Settings()
            return
        }
        runCatching {
            val o = JSONObject(f.readText())
            settings = Settings(
                engine = o.optInt("engine", 0),
                adblock = o.optBoolean("adblock", true),
                sleepSecs = o.optLong("sleep_secs", 30),
                discardMin = o.optLong("discard_min", 0),
                restore = o.optBoolean("restore", true),
                bookmarkBar = o.optBoolean("bookmark_bar", true),
                barHome = o.optBoolean("bar_home", false),
                wallpaper = o.optString("wallpaper", "tema:0"),
                accent = o.optInt("accent", 0),
                mode = o.optInt("mode", 1),
                liveWall = o.optBoolean("live_wall", true),
                memLimitMb = o.optLong("mem_limit", 800),
                burnMin = o.optLong("burn_min", 10),
                lang = o.optInt("lang", 4),
                dns = o.optInt("dns", 0),
                dnsOwn = o.optString("dns_own", ""),
                updates = o.optBoolean("updates", true),
                welcomed = o.optBoolean("welcomed", false),
                compact = o.optBoolean("compact", false),
                toolsMask = o.optInt("tools", 0x7F),
                homeMask = o.optInt("home", 0b11101),
                trLang = o.optString("tr_lang", ""),
                trQuick = o.optBoolean("tr_quick", false),
                noAutoplay = o.optBoolean("no_autoplay", false)
            )
            o.optJSONArray("awake")?.let { arr ->
                for (i in 0 until arr.length()) settings.awake.add(arr.getString(i))
            }
        }
    }

    fun saveSettings() {
        val o = JSONObject()
            .put("engine", settings.engine)
            .put("adblock", settings.adblock)
            .put("sleep_secs", settings.sleepSecs)
            .put("discard_min", settings.discardMin)
            .put("restore", settings.restore)
            .put("bookmark_bar", settings.bookmarkBar)
            .put("bar_home", settings.barHome)
            .put("wallpaper", settings.wallpaper)
            .put("accent", settings.accent)
            .put("mode", settings.mode)
            .put("live_wall", settings.liveWall)
            .put("mem_limit", settings.memLimitMb)
            .put("burn_min", settings.burnMin)
            .put("lang", settings.lang)
            .put("dns", settings.dns)
            .put("dns_own", settings.dnsOwn)
            .put("updates", settings.updates)
            .put("welcomed", settings.welcomed)
            .put("compact", settings.compact)
            .put("tools", settings.toolsMask)
            .put("home", settings.homeMask)
            .put("awake", JSONArray(settings.awake))
            .put("tr_lang", settings.trLang)
            .put("tr_quick", settings.trQuick)
            .put("no_autoplay", settings.noAutoplay)
        File(profileDir(), "settings.json").writeText(o.toString())
    }

    fun loadBookmarks() {
        bookmarks.clear()
        val f = File(profileDir(), "bookmarks.json")
        if (!f.exists()) {
            bookmarks.add(Bookmark("https://www.google.com", "Google"))
            bookmarks.add(Bookmark("https://www.youtube.com", "YouTube"))
            bookmarks.add(Bookmark("https://github.com", "GitHub"))
            bookmarks.add(Bookmark("https://wikipedia.org", "Wikipedia"))
            return
        }
        runCatching {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                bookmarks.add(Bookmark(o.getString("url"), o.optString("title"), o.optString("folder")))
            }
        }
    }

    fun saveBookmarks() {
        val arr = JSONArray()
        for (b in bookmarks) {
            arr.put(JSONObject().put("url", b.url).put("title", b.title).put("folder", b.folder))
        }
        File(profileDir(), "bookmarks.json").writeText(arr.toString())
    }

    fun loadHistory() {
        history.clear()
        val f = File(profileDir(), "history.json")
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                history.add(Visit(o.getString("url"), o.optString("title"), o.optLong("time")))
            }
        }
    }

    fun recordVisit(url: String, title: String) {
        if (url.startsWith("madify://")) return
        history.add(0, Visit(url, title.ifBlank { url }, System.currentTimeMillis() / 1000L))
        if (history.size > HISTORY_MAX) history.removeAt(history.lastIndex)
        saveHistory()
    }

    fun saveHistory() {
        val arr = JSONArray()
        for (v in history) {
            arr.put(JSONObject().put("url", v.url).put("title", v.title).put("time", v.time))
        }
        File(profileDir(), "history.json").writeText(arr.toString())
    }

    fun isAwakeSite(url: String): Boolean {
        val host = hostOf(url)
        return settings.awake.any { d -> host == d || host.endsWith(".$d") }
    }

    fun exportBookmarksHtml(): String = buildString {
        appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
        appendLine("<TITLE>Madify Bookmarks</TITLE><H1>Bookmarks</H1><DL><p>")
        for (b in bookmarks) {
            appendLine("<DT><A HREF=\"${b.url}\">${b.title}</A>")
        }
        appendLine("</DL><p>")
    }
}
