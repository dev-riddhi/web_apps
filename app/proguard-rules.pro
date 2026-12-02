# Preserve Keep annotation
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve WebView @JavascriptInterface callbacks and classes
-keepattributes *Annotation*,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.webapp.riddhiramansarkar.com.media.WebMediaBridge$JsBridge { *; }
-keep class com.webapp.riddhiramansarkar.com.adblock.WebPageThemeBridge$JsBridge { *; }

# Preserve JNI native methods called by librust_adblock_jni.so
-keep class com.webapp.riddhiramansarkar.com.AdBlockEngine {
    native <methods>;
    <fields>;
    <methods>;
}

# Preserve Room Database and Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep class com.webapp.riddhiramansarkar.com.model.** { *; }
-dontwarn androidx.room.paging.**

# Preserve WebKit features
-keep class androidx.webkit.WebViewCompat { *; }
-keep class androidx.webkit.WebSettingsCompat { *; }
-keep class androidx.webkit.WebViewFeature { *; }

# Preserve FileProvider
-keep class androidx.core.content.FileProvider { *; }


