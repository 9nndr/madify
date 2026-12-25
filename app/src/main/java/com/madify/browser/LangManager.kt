package com.madify.browser

import android.content.Context

/**
 * Port of Madify-Source/src/lang.rs reading the exact assets/lang.txt dictionary.
 */
object LangManager {
    val LANGS: List<Pair<String, String>> = listOf(
        "English" to "en-US",
        "Indonesia" to "id-ID",
        "Español" to "es-ES",
        "中文" to "zh-CN",
        "العربية" to "ar-AE",
        "Tiếng Việt" to "vi-VN"
    )

    private var current = 0
    private val table = HashMap<String, List<String>>()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            context.assets.open("lang.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    if (line.startsWith("#") || line.isBlank()) continue
                    val parts = line.split('|')
                    if (parts.size >= 6) {
                        val id = parts[0]
                        val en = parts[1]
                        val es = parts[2]
                        val zh = parts[3]
                        val ar = parts[4]
                        val vi = parts[5]
                        table[id] = listOf(en, id, es, zh, ar, vi)
                    }
                }
            }
        }
    }

    fun set(index: Int) {
        current = index.coerceIn(0, LANGS.lastIndex)
    }

    fun index(): Int = current

    fun code(): String = LANGS[current].second

    fun isRtl(): Boolean = code().startsWith("ar")

    fun tr(key: String): String = table[key]?.getOrNull(current) ?: key

    fun trf(key: String, vararg args: Any): String {
        val parts = tr(key).split("{}")
        val sb = StringBuilder()
        if (parts.isNotEmpty()) sb.append(parts[0])
        for (i in 1 until parts.size) {
            if (i - 1 < args.size) sb.append(args[i - 1])
            sb.append(parts[i])
        }
        return sb.toString()
    }

    /** Keeps "1.4 MB" from reversing inside Arabic RTL strings (ported from lang::hold_units). */
    fun holdUnits(s: String): String {
        val units = listOf(" KB", " MB", " GB")
        val out = StringBuilder()
        var rest = s
        while (true) {
            val at = units.mapNotNull { u -> rest.indexOf(u).takeIf { it >= 0 } }.minOrNull() ?: break
            var num = at
            while (num > 0 && (rest[num - 1].isDigit() || rest[num - 1] == '.')) num--
            val end = at + 3
            if (num < at) {
                out.append(rest, 0, num)
                out.append('\u202A').append(rest, num, end).append("\u202C\u200F")
            } else {
                out.append(rest, 0, end)
            }
            rest = rest.substring(end)
        }
        out.append(rest)
        return out.toString()
    }
}
