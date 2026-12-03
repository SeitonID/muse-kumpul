# Keep JavaScriptInterface methods for SingleWebViewHost
-keepclassmembers class id.seiton.musehub.engine.SingleWebViewHost$JsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
