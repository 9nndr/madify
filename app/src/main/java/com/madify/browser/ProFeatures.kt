package com.madify.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

data class ReadingItem(val url: String, val title: String, val savedAt: Long)

/**
 * Madify v3.0 Pro Features Store & Helpers:
 * Reading List, Floating Notes, Trusted Site Whitelist, Console Log Buffer,
 * Clean URL stripper, Strong Password Generator, and Quick Math Evaluator.
 */
class ProFeatures(private val context: Context) {
    val readingList: MutableList<ReadingItem> = mutableListOf()
    val trustedHosts: MutableSet<String> = mutableSetOf()
    val consoleLogs: MutableList<String> = mutableListOf()
    var notesText: String = ""

    private fun readListFile() = File(context.filesDir, "reading_list.json")
    private fun notesFile() = File(context.filesDir, "quick_notes.txt")
    private fun trustFile() = File(context.filesDir, "trusted_hosts.json")

    fun load() {
        runCatching {
            val f = readListFile()
            if (f.exists()) {
                val arr = JSONArray(f.readText())
                readingList.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    readingList.add(ReadingItem(o.getString("url"), o.optString("title"), o.optLong("time")))
                }
            }
        }
        runCatching {
            val f = notesFile()
            if (f.exists()) notesText = f.readText()
        }
        runCatching {
            val f = trustFile()
            if (f.exists()) {
                val arr = JSONArray(f.readText())
                trustedHosts.clear()
                for (i in 0 until arr.length()) trustedHosts.add(arr.getString(i))
            }
        }
    }

    fun saveReadingItem(url: String, title: String) {
        if (url.startsWith("madify://")) return
        readingList.removeAll { it.url == url }
        readingList.add(0, ReadingItem(url, title.ifBlank { url }, System.currentTimeMillis()))
        val arr = JSONArray()
        readingList.take(100).forEach {
            arr.put(JSONObject().put("url", it.url).put("title", it.title).put("time", it.savedAt))
        }
        readListFile().writeText(arr.toString())
    }

    fun removeReadingItem(url: String) {
        readingList.removeAll { it.url == url }
        val arr = JSONArray()
        readingList.forEach {
            arr.put(JSONObject().put("url", it.url).put("title", it.title).put("time", it.savedAt))
        }
        readListFile().writeText(arr.toString())
    }

    fun saveNotes(text: String) {
        notesText = text
        runCatching { notesFile().writeText(text) }
    }

    fun toggleTrustedHost(url: String): Boolean {
        val host = BrowserStore.hostOf(url)
        if (host.isEmpty()) return false
        val added = if (trustedHosts.contains(host)) { trustedHosts.remove(host); false } else { trustedHosts.add(host); true }
        trustFile().writeText(JSONArray(trustedHosts.toList()).toString())
        return added
    }

    fun isTrusted(url: String): Boolean = trustedHosts.contains(BrowserStore.hostOf(url))

    fun logConsole(msg: String) {
        if (consoleLogs.size > 120) consoleLogs.removeAt(0)
        consoleLogs.add(msg.take(240))
    }

    companion object {
        private val TRACKING_PARAMS = listOf(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "fbclid", "gclid", "igshid", "mc_cid", "mc_eid", "ref_src", "spm"
        )

        fun cleanUrl(raw: String): String {
            if (!raw.contains('?')) return raw
            val base = raw.substringBefore('?')
            val query = raw.substringAfter('?').substringBefore('#')
            val hash = if (raw.contains('#')) "#${raw.substringAfter('#')}" else ""
            val kept = query.split('&').filter { pair ->
                val k = pair.substringBefore('=').lowercase()
                k.isNotEmpty() && !TRACKING_PARAMS.contains(k)
            }
            return if (kept.isEmpty()) "$base$hash" else "$base?${kept.joinToString("&")}$hash"
        }

        fun generatePassword(length: Int = 18): String {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*-_"
            val rng = SecureRandom()
            return buildString { repeat(length) { append(chars[rng.nextInt(chars.length)]) } }
        }

        /** Tiny safe arithmetic evaluator supporting + - * / ( ) */
        fun evalMath(expr: String): String? {
            val s = expr.replace(" ", "").replace("×", "*").replace("÷", "/")
            if (s.isEmpty() || !s.matches(Regex("[0-9.+\\-*/()]+"))) return null
            return runCatching {
                var pos = 0
                fun peek() = if (pos < s.length) s[pos] else '\u0000'
                fun parseExpr(): Double {
                    var x = parseTerm()
                    while (true) when (peek()) {
                        '+' -> { pos++; x += parseTerm() }
                        '-' -> { pos++; x -= parseTerm() }
                        else -> return x
                    }
                }
                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) when (peek()) {
                        '*' -> { pos++; x *= parseFactor() }
                        '/' -> { pos++; x /= parseFactor() }
                        else -> return x
                    }
                }
                fun parseFactor(): Double {
                    if (peek() == '+') { pos++; return parseFactor() }
                    if (peek() == '-') { pos++; return -parseFactor() }
                    if (peek() == '(') { pos++; val x = parseExpr(); if (peek() == ')') pos++; return x }
                    val start = pos
                    while (peek().isDigit() || peek() == '.') pos++
                    return s.substring(start, pos).toDouble()
                }
                val res = parseExpr()
                if (res % 1.0 == 0.0) res.toLong().toString() else String.format("%.4f", res).trimEnd('0').trimEnd('.')
            }.getOrNull()
        }
    }
}
