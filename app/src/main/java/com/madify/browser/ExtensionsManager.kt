package com.madify.browser

import android.content.Context
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class BrowserExtension(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var description: String,
    var matchPattern: String = "*",
    var jsCode: String,
    var enabled: Boolean = false,
    var builtIn: Boolean = false
)

/**
 * Userscript / JS Add-on Manager ("الأدوات / Extensions") for Madify Android.
 * Note: Standard Android WebView cannot run binary Chrome .crx extensions;
 * this provides real JS/CSS add-ons compatible with Tampermonkey/Userscript workflows.
 */
class ExtensionsManager(private val context: Context) {
    val extensions: MutableList<BrowserExtension> = mutableListOf()
    private fun storeFile() = File(context.filesDir, "extensions.json")

    fun load() {
        extensions.clear()
        val f = storeFile()
        if (!f.exists()) {
            extensions.addAll(builtInDefaults())
            save()
            return
        }
        runCatching {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                extensions.add(
                    BrowserExtension(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        name = o.getString("name"),
                        description = o.optString("description"),
                        matchPattern = o.optString("match", "*"),
                        jsCode = o.getString("js"),
                        enabled = o.optBoolean("enabled", false),
                        builtIn = o.optBoolean("builtIn", false)
                    )
                )
            }
        }
        if (extensions.isEmpty()) {
            extensions.addAll(builtInDefaults())
            save()
        }
    }

    fun save() {
        runCatching {
            val arr = JSONArray()
            for (e in extensions) {
                arr.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("name", e.name)
                        .put("description", e.description)
                        .put("match", e.matchPattern)
                        .put("js", e.jsCode)
                        .put("enabled", e.enabled)
                        .put("builtIn", e.builtIn)
                )
            }
            storeFile().writeText(arr.toString())
        }
    }

    fun addCustom(name: String, desc: String, js: String, match: String = "*") {
        extensions.add(0, BrowserExtension(name = name, description = desc, matchPattern = match.ifBlank { "*" }, jsCode = js, enabled = true, builtIn = false))
        save()
    }

    fun remove(ext: BrowserExtension) {
        if (!ext.builtIn) {
            extensions.remove(ext)
            save()
        }
    }

    fun injectEnabled(webView: WebView, url: String) {
        for (ext in extensions) {
            if (!ext.enabled) continue
            val pat = ext.matchPattern.trim()
            if (pat == "*" || pat.isEmpty() || url.contains(pat, ignoreCase = true)) {
                webView.evaluateJavascript("(function(){try{${ext.jsCode}}catch(e){}})();", null)
            }
        }
    }

    private fun builtInDefaults(): List<BrowserExtension> = listOf(
        BrowserExtension(
            name = "Force Dark Mode",
            description = "وضع داكن تلقائي للمواقع الفاتحة",
            jsCode = "if(!document.getElementById('__md_dark')){const s=document.createElement('style');s.id='__md_dark';s.textContent='html{filter:invert(0.92) hue-rotate(180deg)!important;background:#111!important;}img,video,picture,canvas{filter:invert(1) hue-rotate(180deg)!important;}';document.head.appendChild(s);}",
            builtIn = true
        ),
        BrowserExtension(
            name = "Popup & Cookie Cleaner",
            description = "إخفاء نوافذ ملفات تعريف الارتباط والإعلانات المنبثقة",
            jsCode = "const s=document.createElement('style');s.textContent='[class*=\"cookie\"][class*=\"banner\"],[id*=\"cookie-banner\"],[class*=\"gdpr\"],.ad-container,.adsbygoogle{display:none!important;}';document.head.appendChild(s);",
            builtIn = true
        ),
        BrowserExtension(
            name = "Unlock Copy & Selection",
            description = "فك حظر النسخ والتحديد والزر الأيمن",
            jsCode = "document.querySelectorAll('*').forEach(el=>{el.style.userSelect='text';});document.oncontextmenu=null;document.oncopy=null;document.onselectstart=null;",
            builtIn = true
        ),
        BrowserExtension(
            name = "Video Speed 1.5x",
            description = "تسريع جميع مقاطع الفيديو تلقائياً إلى 1.5x",
            jsCode = "document.querySelectorAll('video').forEach(v=>{v.playbackRate=1.5;});",
            builtIn = true
        ),
        BrowserExtension(
            name = "Reading Focus Font",
            description = "تحسين تباعد الأسطر ووضوح القراءة",
            jsCode = "const s=document.createElement('style');s.textContent='p,article,li{line-height:1.85!important;letter-spacing:0.2px!important;}';document.head.appendChild(s);",
            builtIn = true
        ),
        BrowserExtension(
            name = "Auto Scroll Helper",
            description = "زر تمرير سريع لأعلى وأسفل الصفحة",
            jsCode = "if(!document.getElementById('__md_top')){const b=document.createElement('button');b.id='__md_top';b.textContent='↑';b.style.cssText='position:fixed;bottom:76px;right:14px;z-index:99999;width:38px;height:38px;border-radius:19px;border:none;background:#e02a55;color:#fff;font-size:18px;box-shadow:0 4px 12px #0006;';b.onclick=()=>window.scrollTo({top:0,behavior:'smooth'});document.body.appendChild(b);}",
            builtIn = true
        ),
        BrowserExtension(
            name = "Image Zoom Preview",
            description = "تحسين عرض الصور بعرض الشاشة",
            jsCode = "document.querySelectorAll('img').forEach(i=>{if(i.naturalWidth>200){i.style.maxWidth='100%';i.style.height='auto';}});",
            builtIn = true
        ),
        BrowserExtension(
            name = "Remove Sticky Bars",
            description = "إخفاء الأشرطة العائمة المزعجة أثناء القراءة",
            jsCode = "document.querySelectorAll('div,section,header').forEach(el=>{const cs=getComputedStyle(el);if((cs.position==='fixed'||cs.position==='sticky')&&el.offsetHeight<120&&el.offsetHeight>30&&parseInt(cs.bottom||'99')===0){el.style.display='none';}});",
            builtIn = true
        ),
        BrowserExtension(
            name = "Highlight Links",
            description = "إبراز الروابط بوضوح داخل المقالات",
            jsCode = "const s=document.createElement('style');s.textContent='a{text-decoration:underline!important;text-underline-offset:3px!important;}';document.head.appendChild(s);",
            builtIn = true
        ),
        BrowserExtension(
            name = "No Tracking Params",
            description = "تنظيف روابط التتبع (utm_*) من شريط العنوان",
            jsCode = "try{const u=new URL(location.href);['utm_source','utm_medium','utm_campaign','fbclid','gclid'].forEach(k=>u.searchParams.delete(k));history.replaceState(null,'',u.toString());}catch(e){}",
            builtIn = true
        )
    )
}
