# The collector calls this from the page on older WebViews.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# The rules engine is small and read by name in places; keep it whole.
-keep class com.trolleytrends.rules.** { *; }
