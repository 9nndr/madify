package com.madify.browser

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color

data class MadifyTheme(val name: String, val start: Int, val end: Int, val tint: Int)
data class DnsPreset(val name: String, val desc: String, val url: String)
data class Palette(
    val bg: Int,
    val surface: Int,
    val card: Int,
    val border: Int,
    val text: Int,
    val dim: Int,
    val accent: Int,
    val isDark: Boolean
)

/**
 * Exact 12 themes and 8 DoH presets ported from Madify-Source/src/ui.rs
 */
object ThemeRegistry {
    val THEMES: List<MadifyTheme> = listOf(
        MadifyTheme("Api",    0xFFe02a55.toInt(), 0xFFffa63a.toInt(), 0xFF7a55b0.toInt()),
        MadifyTheme("Ungu",   0xFF7b3cff.toInt(), 0xFFff6ac8.toInt(), 0xFF7b3cff.toInt()),
        MadifyTheme("Laut",   0xFF2468ff.toInt(), 0xFF2ee6d0.toInt(), 0xFF2468d0.toInt()),
        MadifyTheme("Hutan",  0xFF12996a.toInt(), 0xFFb6e34a.toInt(), 0xFF1a9a62.toInt()),
        MadifyTheme("Emas",   0xFFb4631a.toInt(), 0xFFffdc80.toInt(), 0xFFb88020.toInt()),
        MadifyTheme("Mawar",  0xFFff2f74.toInt(), 0xFFffa9a0.toInt(), 0xFFe03a78.toInt()),
        MadifyTheme("Es",     0xFF1c8fd6.toInt(), 0xFF9be8ff.toInt(), 0xFF4aa8d8.toInt()),
        MadifyTheme("Neon",   0xFFff2bd6.toInt(), 0xFF22e0ff.toInt(), 0xFF9a2be8.toInt()),
        MadifyTheme("Senja",  0xFFf0562a.toInt(), 0xFF9a4dff.toInt(), 0xFFc84a60.toInt()),
        MadifyTheme("Matcha", 0xFF5a8f3c.toInt(), 0xFFd9e8a0.toInt(), 0xFF7a9a4a.toInt()),
        MadifyTheme("Kopi",   0xFF7a4a2c.toInt(), 0xFFe0b083.toInt(), 0xFF9a5f38.toInt()),
        MadifyTheme("Grafit", 0xFF5a6472.toInt(), 0xFFb9c2cf.toInt(), 0xFF78828f.toInt())
    )

    val DNS_PRESETS: List<DnsPreset> = listOf(
        DnsPreset("Sistem", "Ikut pengaturan Android", ""),
        DnsPreset("Google", "8.8.8.8", "https://dns.google/dns-query"),
        DnsPreset("Cloudflare", "1.1.1.1", "https://cloudflare-dns.com/dns-query"),
        DnsPreset("Quad9", "Blokir situs berbahaya", "https://dns.quad9.net/dns-query"),
        DnsPreset("AdGuard", "Blokir iklan", "https://dns.adguard-dns.com/dns-query"),
        DnsPreset("OpenDNS", "208.67.222.222", "https://doh.opendns.com/dns-query"),
        DnsPreset("CleanBrowsing", "Aman untuk keluarga", "https://doh.cleanbrowsing.org/doh/family-filter/"),
        DnsPreset("Alamat sendiri", "", "")
    )

    val WALLPAPER_NAMES = listOf("Kawah", "Bara", "Aurora", "Batik Api", "Samudra", "Nebula")

    fun themeAt(index: Int): MadifyTheme = THEMES[index.coerceIn(0, THEMES.lastIndex)]

    fun lerpColor(a: Int, b: Int, tRaw: Float): Int {
        val t = tRaw.coerceIn(0f, 1f)
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
        return Color.rgb(r, g, bl)
    }

    /** mode: 0 = system, 1 = dark, 2 = light, 3 = amoled */
    fun palette(context: Context, mode: Int, accentIndex: Int): Palette {
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val theme = themeAt(accentIndex)
        return when (mode) {
            2 -> Palette(
                bg = 0xFFf5f3f8.toInt(),
                surface = 0xFFffffff.toInt(),
                card = 0xFFece8f2.toInt(),
                border = 0xFFd6cfe2.toInt(),
                text = 0xFF1b1626.toInt(),
                dim = 0xFF5d5570.toInt(),
                accent = lerpColor(theme.start, theme.end, 0.15f),
                isDark = false
            )
            3 -> Palette(
                bg = 0xFF000000.toInt(),
                surface = 0xFF0b0a0f.toInt(),
                card = 0xFF14121c.toInt(),
                border = 0xFF272336.toInt(),
                text = 0xFFffffff.toInt(),
                dim = 0xFF9e97b0.toInt(),
                accent = lerpColor(theme.start, theme.end, 0.7f),
                isDark = true
            )
            1, 0 -> {
                if (mode == 0 && !systemDark) {
                    palette(context, 2, accentIndex)
                } else {
                    Palette(
                        bg = 0xFF12101a.toInt(),
                        surface = 0xFF1c1828.toInt(),
                        card = 0xFF242032.toInt(),
                        border = 0xFF36304a.toInt(),
                        text = 0xFFf4f2f8.toInt(),
                        dim = 0xFFa8a0bd.toInt(),
                        accent = lerpColor(theme.start, theme.end, 0.7f),
                        isDark = true
                    )
                }
            }
            else -> palette(context, 1, accentIndex)
        }
    }
}
