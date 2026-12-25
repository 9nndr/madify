# The app exposes no JS bridge today, but keep the annotation contract so a
# WebView JavascriptInterface added later is not stripped.
-keepattributes JavascriptInterface
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
