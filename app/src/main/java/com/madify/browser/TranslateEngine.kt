package com.madify.browser

import android.app.Activity
import android.webkit.WebView
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * True in-page DOM translator inspired by Madify-Source/src/translate.rs.
 * Avoids Google's "Can't translate this page" X-Frame-Options/redirect error
 * by translating visible text nodes in place and keeping originals for 1-tap revert.
 */
object TranslateEngine {
    val TARGET_LANGS: List<Pair<String, String>> = listOf(
        "ar" to "العربية",
        "en" to "English",
        "id" to "Indonesia",
        "es" to "Español",
        "fr" to "Français",
        "de" to "Deutsch",
        "tr" to "Türkçe",
        "ru" to "Русский",
        "zh-CN" to "中文",
        "vi" to "Tiếng Việt"
    )

    private val pool = Executors.newSingleThreadExecutor()

    private const val COLLECT_JS = """
        (function(){
          if (!window.__madifyOrig) window.__madifyOrig = [];
          const skip = new Set(['SCRIPT','STYLE','NOSCRIPT','CODE','PRE','SVG','TEXTAREA','INPUT']);
          const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
          const out = [];
          window.__madifyNodes = [];
          let n;
          while ((n = walker.nextNode())) {
            const p = n.parentElement;
            if (!p || skip.has(p.tagName)) continue;
            const t = (n.nodeValue || '').trim();
            if (t.length < 2) continue;
            if (!n.__madifyOrigText) n.__madifyOrigText = n.nodeValue;
            window.__madifyNodes.push(n);
            out.push(t.slice(0, 300));
            if (out.length >= 160) break;
          }
          return JSON.stringify(out);
        })();
    """

    fun translateActivePage(
        activity: Activity,
        webView: WebView,
        targetLang: String,
        onProgress: (String) -> Unit
    ) {
        onProgress("جاري جمع النصوص…")
        webView.evaluateJavascript(COLLECT_JS) { rawJson ->
            if (rawJson.isNullOrBlank() || rawJson == "null") {
                onProgress("تعذر قراءة نصوص الصفحة")
                return@evaluateJavascript
            }
            pool.execute {
                runCatching {
                    // evaluateJavascript returns a JSON-encoded string
                    val inner = org.json.JSONTokener(rawJson).nextValue().toString()
                    val arr = JSONArray(inner)
                    if (arr.length() == 0) {
                        activity.runOnUiThread { onProgress("لا توجد نصوص قابلة للترجمة") }
                        return@execute
                    }
                    val translated = JSONArray()
                    val chunkSize = 18
                    var i = 0
                    while (i < arr.length()) {
                        val end = minOf(i + chunkSize, arr.length())
                        val sb = StringBuilder()
                        for (j in i until end) {
                            if (j > i) sb.append("\n@@\n")
                            sb.append(arr.getString(j).replace("\n", " "))
                        }
                        val joined = fetchTranslation(sb.toString(), targetLang)
                        val parts = joined.split(Regex("\\s*@@\\s*"))
                        for (j in 0 until (end - i)) {
                            translated.put(parts.getOrNull(j)?.trim() ?: arr.getString(i + j))
                        }
                        i = end
                    }
                    val payload = translated.toString()
                    activity.runOnUiThread {
                        val applyJs = """
                            (function(tr){
                              const nodes = window.__madifyNodes || [];
                              for (let i = 0; i < nodes.length && i < tr.length; i++) {
                                nodes[i].nodeValue = tr[i];
                              }
                            })($payload);
                        """
                        webView.evaluateJavascript(applyJs, null)
                        onProgress("تمت الترجمة (${arr.length()} نص)")
                    }
                }.onFailure { e ->
                    activity.runOnUiThread { onProgress("خطأ في الترجمة: ${e.message}") }
                }
            }
        }
    }

    fun restoreOriginal(webView: WebView) {
        val js = """
            (function(){
              const nodes = window.__madifyNodes || [];
              for (let i = 0; i < nodes.length; i++) {
                if (nodes[i].__madifyOrigText) nodes[i].nodeValue = nodes[i].__madifyOrigText;
              }
            })();
        """
        webView.evaluateJavascript(js, null)
    }

    private fun fetchTranslation(text: String, targetLang: String): String {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val outer = JSONArray(body)
        val segs = outer.getJSONArray(0)
        val out = StringBuilder()
        for (i in 0 until segs.length()) {
            out.append(segs.getJSONArray(i).getString(0))
        }
        return out.toString()
    }
}
