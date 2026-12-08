-keep class com.holoar.spatial.browser.WebViewJsBridge { *; }
-keepclassmembers class com.holoar.spatial.browser.WebViewJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.holoar.spatial.model.** { *; }
