package com.madify.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class UpdateRelease(
    val versionCode: Int,
    val versionName: String,
    val sizeBytes: Long,
    val apkUrl: String,
    val pageUrl: String
) {
    fun toJson(): String = JSONObject()
        .put("versionCode", versionCode)
        .put("versionName", versionName)
        .put("sizeBytes", sizeBytes)
        .put("apkUrl", apkUrl)
        .put("pageUrl", pageUrl)
        .toString()

    companion object {
        fun fromJson(raw: String?): UpdateRelease? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(raw)
                UpdateRelease(
                    o.getInt("versionCode"),
                    o.optString("versionName", ""),
                    o.optLong("sizeBytes", 0L),
                    o.getString("apkUrl"),
                    o.optString("pageUrl", "")
                )
            }.getOrNull()
        }
    }
}

/**
 * In-app updater for a GitHub-hosted release.
 *
 * Deliberately self-contained: this file plus the FileProvider entry in the manifest is the whole
 * feature, so it can be reused in another app by changing [repo] and the release tag format.
 *
 * What it guarantees:
 *  - no network work on the UI thread;
 *  - at most one check per launch, and no more than once every [CHECK_INTERVAL_MS];
 *  - offline, rate-limited and malformed answers are silent;
 *  - the release is compared by versionCode, never by a version string;
 *  - the download is validated (a real APK, same package, same versionCode) before the system
 *    installer is involved, and the previous download is deleted first;
 *  - Android still asks the user to confirm the install. The app says so instead of pretending.
 */
class Updater(private val context: Context, private val repo: String = "9nndr/madify") {

    companion object {
        private const val PREFS = "madify_updater"
        private const val KEY_LAST_CHECK = "last_check_ms"
        private const val KEY_CACHED = "cached_release"
        private const val KEY_LAST_FAIL = "last_fail_ms"
        private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
        /** After a failed check, retry soon instead of staying dark for six hours. */
        private const val FAIL_INTERVAL_MS = 30L * 60L * 1000L
        private const val CONNECT_TIMEOUT_MS = 8000
        private const val READ_TIMEOUT_MS = 12000
        private val io = Executors.newSingleThreadExecutor()
        private val downloads = Executors.newSingleThreadExecutor()
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Volatile
    private var checkedThisLaunch = false

    @Suppress("DEPRECATION")
    private fun codeOf(info: android.content.pm.PackageInfo): Int =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode

    fun installedVersionCode(): Int = runCatching {
        codeOf(context.packageManager.getPackageInfo(context.packageName, 0))
    }.getOrDefault(0)

    /** The last release this device learned about, from disk: no network, safe on the UI thread. */
    fun latestKnown(): UpdateRelease? = UpdateRelease.fromJson(prefs.getString(KEY_CACHED, null))

    fun installedVersionName(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }.getOrDefault("")

    /**
     * Ask GitHub for the latest release. [onResult] is called on the IO thread with the newer
     * release, or null when there is nothing newer or the answer could not be trusted.
     */
    fun check(force: Boolean = false, onResult: (UpdateRelease?) -> Unit) {
        val now = System.currentTimeMillis()
        val lastOk = prefs.getLong(KEY_LAST_CHECK, 0L)
        val lastFail = prefs.getLong(KEY_LAST_FAIL, 0L)
        val cached = UpdateRelease.fromJson(prefs.getString(KEY_CACHED, null))

        if (!force) {
            if (checkedThisLaunch) {
                onResult(newer(cached))
                return
            }
            checkedThisLaunch = true
            // A failure only buys half an hour of silence; a success buys the full interval.
            val wait = if (lastFail > lastOk) FAIL_INTERVAL_MS else CHECK_INTERVAL_MS
            val last = maxOf(lastOk, lastFail)
            if (now - last in 0 until wait) {
                onResult(newer(cached))
                return
            }
        }

        io.execute {
            val fresh = fetchFromRaw() ?: fetchLatest()
            if (fresh != null) {
                prefs.edit().putString(KEY_CACHED, fresh.toJson()).putLong(KEY_LAST_CHECK, now).apply()
            } else {
                prefs.edit().putLong(KEY_LAST_FAIL, now).apply()
            }
            onResult(newer(fresh ?: cached))
        }
    }

    /**
     * The preferred source: a small version.json in the repo, served by raw.githubusercontent.com.
     * The GitHub API allows 60 unauthenticated calls an hour per address, and a phone shares its
     * address with everyone else behind the same carrier NAT, so the API is only the fallback.
     */
    private fun fetchFromRaw(): UpdateRelease? = runCatching {
        val url = "https://raw.githubusercontent.com/$repo/main/version.json?t=${System.currentTimeMillis() / 60000}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "Madify-Android-Updater")
            setRequestProperty("Cache-Control", "no-cache")
            instanceFollowRedirects = true
        }
        try {
            val code = conn.responseCode
            android.util.Log.d("MadifyUpdater", "GET version.json -> HTTP $code")
            if (code != 200) return@runCatching null
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val vc = o.optInt("versionCode", 0)
            val apkUrl = o.optString("apkUrl", "")
            if (vc <= 0 || apkUrl.isBlank()) return@runCatching null
            android.util.Log.d("MadifyUpdater", "version.json says versionCode=$vc apk=$apkUrl")
            UpdateRelease(vc, o.optString("versionName", ""), o.optLong("sizeBytes", 0L), apkUrl, o.optString("pageUrl", ""))
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun newer(r: UpdateRelease?): UpdateRelease? {
        val installed = installedVersionCode()
        if (r == null) {
            android.util.Log.d("MadifyUpdater", "no release known, installed=$installed")
            return null
        }
        android.util.Log.d("MadifyUpdater", "release=${r.versionCode} installed=$installed")
        return if (r.versionCode > installed) r else null
    }

    /** Null on any failure: offline, rate limit, bad JSON, missing asset. Never throws. */
    private fun fetchLatest(): UpdateRelease? = runCatching {
        val conn = (URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Madify-Android-Updater")
            instanceFollowRedirects = true
        }
        try {
            val code = conn.responseCode
            android.util.Log.d("MadifyUpdater", "GET releases/latest -> HTTP $code")
            if (code != 200) return@runCatching null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(body)
            val tag = o.optString("tag_name", "")
            val versionCode = Regex("-([0-9]+)$").find(tag)?.groupValues?.get(1)?.toIntOrNull()
                ?: return@runCatching null
            val assets = o.optJSONArray("assets")
            if (assets == null || assets.length() == 0) return@runCatching null
            var apkUrl = ""
            var size = 0L
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.optString("browser_download_url", "")
                    size = a.optLong("size", 0L)
                    break
                }
            }
            if (apkUrl.isBlank()) return@runCatching null
            android.util.Log.d("MadifyUpdater", "latest tag=$tag versionCode=$versionCode apk=$apkUrl")
            UpdateRelease(
                versionCode = versionCode,
                versionName = tag.removePrefix("v").substringBeforeLast("-").ifBlank { tag },
                sizeBytes = size,
                apkUrl = apkUrl,
                pageUrl = o.optString("html_url", "")
            )
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    fun updateDir(): File = File(context.cacheDir, "updates").apply { mkdirs() }

    /** Removes every previously downloaded update, so stale files never pile up. */
    fun clearDownloads() {
        runCatching { updateDir().listFiles()?.forEach { it.delete() } }
    }

    /**
     * Download [release] into the app cache, validate it, and report the finished file.
     * [onError] receives "cancelled" for a cancel, or a short Arabic reason.
     */
    fun download(
        release: UpdateRelease,
        cancel: AtomicBoolean,
        onProgress: (Int) -> Unit,
        onDone: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        downloads.execute {
            clearDownloads()
            val target = File(updateDir(), "madify-${release.versionCode}.apk")
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Madify-Android-Updater")
                }
                val code = conn.responseCode
                android.util.Log.d("MadifyUpdater", "download: HTTP $code from ${release.apkUrl}")
                if (code != 200) { onError("تعذّر تنزيل التحديث"); return@execute }
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                var read = 0L
                var lastPct = -1
                conn.inputStream.use { input ->
                    FileOutputStream(target).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            if (cancel.get()) {
                                target.delete()
                                onError("cancelled")
                                return@execute
                            }
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) {
                                val pct = ((read * 100) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                            }
                        }
                        out.flush()
                    }
                }
                if (cancel.get()) { target.delete(); onError("cancelled"); return@execute }

                val problem = validate(target, release)
                if (problem != null) {
                    target.delete()
                    onError(problem)
                    return@execute
                }
                onProgress(100)
                onDone(target)
            } catch (t: Throwable) {
                runCatching { target.delete() }
                onError("تعذّر تنزيل التحديث")
            } finally {
                runCatching { conn?.disconnect() }
            }
        }
    }

    /** Null when the file is a real APK of this app at the expected version; otherwise a reason. */
    private fun validate(apk: File, release: UpdateRelease): String? {
        if (!apk.exists() || apk.length() < 10_000L) return "الملف المنزّل غير صالح"
        val info = runCatching {
            context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        }.getOrNull() ?: return "الملف المنزّل ليس تطبيق أندرويد"
        if (info.packageName != context.packageName) return "الملف المنزّل لتطبيق آخر"
        if (codeOf(info) != release.versionCode) return "إصدار الملف لا يطابق الإصدار المعلن"
        return null
    }

    fun canInstall(): Boolean = if (Build.VERSION.SDK_INT >= 26) {
        context.packageManager.canRequestPackageInstalls()
    } else true

    fun openUnknownSourcesSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    /** Hands the validated file to the system installer. Android shows its own confirmation. */
    fun install(apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        android.util.Log.d("MadifyUpdater", "install: uri=$uri bytes=${apk.length()}")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        android.util.Log.d("MadifyUpdater", "install: the system installer was asked to open")
        true
    }.onFailure { android.util.Log.d("MadifyUpdater", "install failed: ${it.javaClass.simpleName} ${it.message}") }.getOrDefault(false)
}
