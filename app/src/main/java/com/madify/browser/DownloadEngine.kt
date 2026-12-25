package com.madify.browser

import android.content.Context
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

enum class DlState { RUNNING, PAUSED, DONE, FAILED }

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val fileName: String,
    val savePath: String,
    var totalBytes: Long = -1L,
    var doneBytes: Long = 0L,
    var speedBps: Long = 0L,
    var state: DlState = DlState.RUNNING,
    var error: String = ""
) {
    fun progress(): Int = if (totalBytes > 0) ((doneBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
    fun etaText(): String {
        if (totalBytes <= 0 || speedBps <= 0) return "--"
        val rem = ((totalBytes - doneBytes) / speedBps).coerceAtLeast(0L)
        return if (rem >= 60) "${rem / 60}m ${rem % 60}s" else "${rem}s"
    }
}

/**
 * Internal resumable HTTP download manager inspired by Madify-Source/src/dl.rs
 */
class MadifyDownloader(private val context: Context) {
    private val pool = Executors.newFixedThreadPool(3)
    private val flags = ConcurrentHashMap<String, Boolean>()
    val items: MutableList<DownloadItem> = mutableListOf()
    var onUpdate: (() -> Unit)? = null

    private fun storeFile() = File(context.filesDir, "downloads.json")

    fun load() {
        items.clear()
        val f = storeFile()
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                items.add(
                    DownloadItem(
                        id = o.getString("id"),
                        url = o.getString("url"),
                        fileName = o.getString("fileName"),
                        savePath = o.getString("savePath"),
                        totalBytes = o.optLong("totalBytes", -1L),
                        doneBytes = o.optLong("doneBytes", 0L),
                        state = runCatching { DlState.valueOf(o.optString("state", "DONE")) }.getOrDefault(DlState.DONE)
                    )
                )
            }
        }
    }

    fun save() {
        runCatching {
            val arr = JSONArray()
            for (it in items) {
                arr.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("url", it.url)
                        .put("fileName", it.fileName)
                        .put("savePath", it.savePath)
                        .put("totalBytes", it.totalBytes)
                        .put("doneBytes", it.doneBytes)
                        .put("state", it.state.name)
                )
            }
            storeFile().writeText(arr.toString())
        }
    }

    fun start(url: String, fileName: String): DownloadItem {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        dir.mkdirs()
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file_${System.currentTimeMillis()}" }
        val item = DownloadItem(url = url, fileName = safeName, savePath = File(dir, safeName).absolutePath)
        items.add(0, item)
        save()
        resume(item)
        return item
    }

    fun pause(item: DownloadItem) {
        flags[item.id] = true
        item.state = DlState.PAUSED
        item.speedBps = 0L
        save()
        onUpdate?.invoke()
    }

    fun remove(item: DownloadItem) {
        flags[item.id] = true
        items.remove(item)
        runCatching { File(item.savePath).delete() }
        save()
        onUpdate?.invoke()
    }

    fun resume(item: DownloadItem) {
        flags[item.id] = false
        item.state = DlState.RUNNING
        item.error = ""
        onUpdate?.invoke()
        pool.execute {
            runCatching {
                val target = File(item.savePath)
                val existing = if (target.exists()) target.length() else 0L
                val conn = (URL(item.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    instanceFollowRedirects = true
                    if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
                }
                val code = conn.responseCode
                val append = code == 206 && existing > 0L
                val len = conn.contentLengthLong
                item.totalBytes = when {
                    append && len > 0 -> existing + len
                    len > 0 -> len
                    else -> item.totalBytes
                }
                item.doneBytes = if (append) existing else 0L

                RandomAccessFile(target, "rw").use { raf ->
                    if (append) raf.seek(existing) else raf.setLength(0)
                    conn.inputStream.use { ins ->
                        val buf = ByteArray(16 * 1024)
                        var winBytes = 0L
                        var winStart = System.currentTimeMillis()
                        while (true) {
                            if (flags[item.id] == true) {
                                item.state = DlState.PAUSED
                                item.speedBps = 0L
                                save()
                                onUpdate?.invoke()
                                return@execute
                            }
                            val n = ins.read(buf)
                            if (n <= 0) break
                            raf.write(buf, 0, n)
                            item.doneBytes += n
                            winBytes += n
                            val now = System.currentTimeMillis()
                            val elapsed = now - winStart
                            if (elapsed >= 350L) {
                                item.speedBps = (winBytes * 1000L) / elapsed
                                winBytes = 0L
                                winStart = now
                                onUpdate?.invoke()
                            }
                        }
                    }
                }
                item.state = DlState.DONE
                item.speedBps = 0L
                item.totalBytes = item.doneBytes
                save()
                onUpdate?.invoke()
            }.onFailure { e ->
                item.state = DlState.FAILED
                item.error = e.message.orEmpty()
                item.speedBps = 0L
                save()
                onUpdate?.invoke()
            }
        }
    }

    companion object {
        fun fmtSize(bytes: Long): String {
            if (bytes < 0) return "?"
            return when {
                bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}
