package com.madify.browser

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.WebView
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

enum class MediaKind { VIDEO, AUDIO, IMAGE, DOC }

data class DetectedMediaItem(
    val url: String,
    val kind: MediaKind,
    val label: String = "",
    val sizeInfo: String = "",
    val isHls: Boolean = false
)

data class QualityVariant(
    val label: String,
    val url: String,
    val formatHint: String,
    val isAudioOnly: Boolean = false
)

enum class ImageSaveFormat { ORIGINAL, PNG_LOSSLESS, JPEG_100, WEBP_100 }

/**
 * Smart Media Recognition & Multi-Quality Resolver for Madify v3.0.
 * Captures Videos, Audio/Music, High-Res Images, HLS (.m3u8) streams, and Documents
 * from both network interception and live DOM inspection.
 */
object MediaSniffer {
    private val pool = Executors.newCachedThreadPool()
    private val seen = ConcurrentHashMap<String, DetectedMediaItem>()

    private val videoExts = listOf(".mp4", ".webm", ".mkv", ".mov", ".m4v", ".avi", ".m3u8", ".mpd")
    private val audioExts = listOf(".mp3", ".m4a", ".aac", ".ogg", ".opus", ".flac", ".wav")
    private val imageExts = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif", ".bmp")
    private val docExts = listOf(".pdf", ".zip", ".rar", ".7z", ".apk", ".docx", ".xlsx", ".pptx", ".epub", ".txt")

    fun clear() {
        seen.clear()
    }

    fun count(): Int = seen.size

    fun all(kind: MediaKind? = null): List<DetectedMediaItem> =
        seen.values.filter { kind == null || it.kind == kind }
            .sortedBy { it.kind.ordinal }

    fun inspectNetworkUrl(rawUrl: String) {
        if (rawUrl.isBlank() || rawUrl.startsWith("data:") || rawUrl.startsWith("blob:")) return
        val lower = rawUrl.substringBefore('?').substringBefore('#').lowercase()
        val item = when {
            videoExts.any { lower.endsWith(it) } || rawUrl.contains(".m3u8", true) ->
                DetectedMediaItem(
                    url = rawUrl,
                    kind = MediaKind.VIDEO,
                    label = fileNameFromUrl(rawUrl),
                    sizeInfo = if (rawUrl.contains(".m3u8", true)) "HLS Stream" else lower.substringAfterLast('.').uppercase(),
                    isHls = rawUrl.contains(".m3u8", true)
                )
            audioExts.any { lower.endsWith(it) } ->
                DetectedMediaItem(
                    url = rawUrl,
                    kind = MediaKind.AUDIO,
                    label = fileNameFromUrl(rawUrl),
                    sizeInfo = lower.substringAfterLast('.').uppercase()
                )
            imageExts.any { lower.endsWith(it) } && !lower.contains("favicon") && !lower.contains("pixel") && !lower.contains("1x1") ->
                DetectedMediaItem(
                    url = bestImageUrl(rawUrl),
                    kind = MediaKind.IMAGE,
                    label = fileNameFromUrl(rawUrl),
                    sizeInfo = lower.substringAfterLast('.').uppercase()
                )
            docExts.any { lower.endsWith(it) } ->
                DetectedMediaItem(
                    url = rawUrl,
                    kind = MediaKind.DOC,
                    label = fileNameFromUrl(rawUrl),
                    sizeInfo = lower.substringAfterLast('.').uppercase()
                )
            else -> null
        } ?: return
        seen.putIfAbsent(item.url, item)
    }

    /** Deep DOM scan for <video>, <audio>, <img srcset>, og:image, CSS background images, and media links. */
    fun scanDom(webView: WebView, onDone: (Int) -> Unit) {
        val js = """
            (function(){
              const out = [];
              const add = (url, kind, label, info) => {
                if (!url || typeof url !== 'string') return;
                if (url.startsWith('data:') || url.startsWith('blob:')) return;
                try { url = new URL(url, location.href).href; } catch(e) { return; }
                out.push({url, kind, label: label || '', info: info || ''});
              };
              const pickBestSrcset = (ss) => {
                if (!ss) return '';
                let bestUrl = '', bestW = 0;
                ss.split(',').forEach(part => {
                  const p = part.trim().split(/\s+/);
                  if (!p[0]) return;
                  const w = p[1] ? parseInt(p[1]) || 0 : 1;
                  if (w >= bestW) { bestW = w; bestUrl = p[0]; }
                });
                return bestUrl;
              };
              document.querySelectorAll('video').forEach(v => {
                if (v.currentSrc) add(v.currentSrc, 'VIDEO', document.title, (v.videoWidth && v.videoHeight) ? v.videoWidth+'x'+v.videoHeight : 'VIDEO');
                if (v.src) add(v.src, 'VIDEO', document.title, 'VIDEO');
                v.querySelectorAll('source').forEach(s => add(s.src, 'VIDEO', document.title, s.type || 'VIDEO'));
                if (v.poster) add(v.poster, 'IMAGE', 'Poster', 'Poster');
              });
              document.querySelectorAll('audio').forEach(a => {
                if (a.currentSrc) add(a.currentSrc, 'AUDIO', document.title, 'AUDIO');
                if (a.src) add(a.src, 'AUDIO', document.title, 'AUDIO');
                a.querySelectorAll('source').forEach(s => add(s.src, 'AUDIO', document.title, s.type || 'AUDIO'));
              });
              document.querySelectorAll('img').forEach(img => {
                const w = img.naturalWidth || img.width || 0;
                const h = img.naturalHeight || img.height || 0;
                if (w > 0 && w < 80 && h > 0 && h < 80) return;
                const best = pickBestSrcset(img.getAttribute('srcset')) || img.getAttribute('data-original') || img.getAttribute('data-src') || img.currentSrc || img.src;
                add(best, 'IMAGE', img.alt || '', (w && h) ? w+'x'+h : 'HD');
              });
              const og = document.querySelector('meta[property="og:image"]');
              if (og && og.content) add(og.content, 'IMAGE', 'Cover (og:image)', 'HIGH');
              document.querySelectorAll('a[href]').forEach(a => {
                const h = a.getAttribute('href') || '';
                if (/\.(mp4|webm|mkv|mov|m3u8)(\?|$)/i.test(h)) add(h, 'VIDEO', a.innerText.trim().slice(0,40), 'LINK');
                else if (/\.(mp3|m4a|aac|ogg|opus|flac|wav)(\?|$)/i.test(h)) add(h, 'AUDIO', a.innerText.trim().slice(0,40), 'AUDIO');
                else if (/\.(pdf|zip|rar|7z|apk|epub|docx)(\?|$)/i.test(h)) add(h, 'DOC', a.innerText.trim().slice(0,40), 'FILE');
              });
              return JSON.stringify(out.slice(0, 120));
            })();
        """
        webView.evaluateJavascript(js) { raw ->
            runCatching {
                val inner = org.json.JSONTokener(raw).nextValue().toString()
                val arr = JSONArray(inner)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val uRaw = o.getString("url")
                    val kind = runCatching { MediaKind.valueOf(o.getString("kind")) }.getOrDefault(MediaKind.IMAGE)
                    val u = if (kind == MediaKind.IMAGE) bestImageUrl(uRaw) else uRaw
                    val lbl = o.optString("label").ifBlank { fileNameFromUrl(u) }
                    val info = o.optString("info")
                    seen[u] = DetectedMediaItem(u, kind, lbl, info, u.contains(".m3u8", true))
                }
            }
            onDone(seen.size)
        }
    }

    /** Upgrades common CDN thumbnail URLs to highest original resolution where possible. */
    fun bestImageUrl(url: String): String {
        var u = url
        if (u.contains("pbs.twimg.com/media/")) {
            u = u.replace(Regex("name=[a-zA-Z0-9_]+"), "name=orig")
            if (!u.contains("name=")) u += (if (u.contains('?')) "&" else "?") + "name=orig"
        }
        u = u.replace(Regex("([?&])(w|width)=\\d{1,3}(&|$)")) { m ->
            if (m.groupValues[3] == "&") m.groupValues[1] else ""
        }
        u = u.replace(Regex("=s\\d{2,3}(-c)?$"), "=s0")
        return u.trimEnd('?', '&')
    }

    /** Resolves real multi-quality variants from HLS (.m3u8) master playlists or offers direct format options. */
    fun resolveVariants(item: DetectedMediaItem, onResult: (List<QualityVariant>) -> Unit) {
        if (!item.isHls) {
            val out = when (item.kind) {
                MediaKind.VIDEO -> listOf(
                    QualityVariant("MP4 — Original Quality", item.url, "mp4"),
                    QualityVariant("WebM / Direct Stream", item.url, "webm"),
                    QualityVariant("Audio Track (M4A)", item.url, "m4a", isAudioOnly = true),
                    QualityVariant("Audio Track (MP3)", item.url, "mp3", isAudioOnly = true)
                )
                MediaKind.AUDIO -> listOf(
                    QualityVariant("Original Quality (${item.sizeInfo.ifBlank { "MP3" }})", item.url, "mp3", true),
                    QualityVariant("High Quality M4A / AAC", item.url, "m4a", true),
                    QualityVariant("Lossless FLAC / WAV", item.url, "flac", true)
                )
                MediaKind.IMAGE -> listOf(
                    QualityVariant("Original Max Quality", item.url, "orig"),
                    QualityVariant("PNG (Lossless)", item.url, "png"),
                    QualityVariant("JPEG (100% Quality)", item.url, "jpg"),
                    QualityVariant("WebP (100% Quality)", item.url, "webp")
                )
                MediaKind.DOC -> listOf(QualityVariant("Download File", item.url, "bin"))
            }
            onResult(out)
            return
        }

        pool.execute {
            val variants = mutableListOf<QualityVariant>()
            runCatching {
                val conn = (URL(item.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000; readTimeout = 10000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val lines = text.lines()
                for (i in lines.indices) {
                    val line = lines[i].trim()
                    if (line.startsWith("#EXT-X-STREAM-INF:")) {
                        val res = Regex("RESOLUTION=([0-9x]+)").find(line)?.groupValues?.get(1) ?: "Auto"
                        val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                        val nextUrl = lines.getOrNull(i + 1)?.trim().orEmpty()
                        if (nextUrl.isNotEmpty() && !nextUrl.startsWith("#")) {
                            val absUrl = URL(URL(item.url), nextUrl).toString()
                            val kbps = if (bw > 0) " · ${bw / 1000} kbps" else ""
                            variants.add(QualityVariant("$res$kbps (HLS/TS)", absUrl, "ts"))
                        }
                    } else if (line.startsWith("#EXT-X-MEDIA:TYPE=AUDIO")) {
                        val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                        val name = Regex("NAME=\"([^\"]+)\"").find(line)?.groupValues?.get(1) ?: "Audio"
                        if (!uri.isNullOrBlank()) {
                            val absUrl = URL(URL(item.url), uri).toString()
                            variants.add(QualityVariant("🎵 $name (Audio Only)", absUrl, "m4a", isAudioOnly = true))
                        }
                    }
                }
            }
            if (variants.isEmpty()) {
                variants.add(QualityVariant("HLS Playlist (.m3u8)", item.url, "m3u8"))
            }
            onResult(variants)
        }
    }

    /** Downloads & saves an image directly to the Android Gallery at highest selected quality. */
    fun saveImageBestQuality(context: Context, url: String, format: ImageSaveFormat, onDone: (Boolean, String) -> Unit) {
        pool.execute {
            runCatching {
                val bestUrl = bestImageUrl(url)
                val conn = (URL(bestUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000; readTimeout = 20000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                val ext: String; val mime: String
                when (format) {
                    ImageSaveFormat.PNG_LOSSLESS -> { ext = "png"; mime = "image/png" }
                    ImageSaveFormat.JPEG_100 -> { ext = "jpg"; mime = "image/jpeg" }
                    ImageSaveFormat.WEBP_100 -> { ext = "webp"; mime = "image/webp" }
                    ImageSaveFormat.ORIGINAL -> {
                        val lower = bestUrl.substringBefore('?').lowercase()
                        when {
                            lower.endsWith(".png") -> { ext = "png"; mime = "image/png" }
                            lower.endsWith(".webp") -> { ext = "webp"; mime = "image/webp" }
                            lower.endsWith(".gif") -> { ext = "gif"; mime = "image/gif" }
                            else -> { ext = "jpg"; mime = "image/jpeg" }
                        }
                    }
                }
                val name = "Madify_${System.currentTimeMillis()}.$ext"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Madify")
                    }
                }
                val uri: Uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore insert failed")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    if (format == ImageSaveFormat.ORIGINAL) {
                        out.write(bytes)
                    } else {
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Decode failed")
                        val cf = when (format) {
                            ImageSaveFormat.PNG_LOSSLESS -> Bitmap.CompressFormat.PNG
                            ImageSaveFormat.WEBP_100 -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
                            else -> Bitmap.CompressFormat.JPEG
                        }
                        bmp.compress(cf, 100, out)
                    }
                }
                onDone(true, name)
            }.onFailure { e ->
                onDone(false, e.message ?: "Error")
            }
        }
    }

    fun fileNameFromUrl(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#')
        val last = clean.substringAfterLast('/')
        return if (last.length in 3..48) last else "media_${System.currentTimeMillis()}"
    }
}
