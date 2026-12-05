# Bansify Browser — R8 rules.
#
# Keep this file conservative: every entry here protects something that is reached through
# reflection or generated code. Adding rules costs size, so only add what actually breaks.

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,MethodParameters
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- App entry points -------------------------------------------------------
-keep class com.bansify.browser.MainActivity { *; }
-keep class com.bansify.browser.viewmodel.** { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}
-keep class com.bansify.browser.updater.** { *; }
-keep class com.bansify.browser.feedback.** { *; }
-keep class com.bansify.browser.data.** { *; }
-keep class com.bansify.browser.sync.** { *; }

# --- WebView JavaScript bridge ---------------------------------------------
# Anything annotated @JavascriptInterface is called by name from page JavaScript.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class * {
    @android.webkit.JavascriptInterface <methods>;
}

# --- Room -------------------------------------------------------------------
# Entities are instantiated by generated code; DAO queries are resolved by name.
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
    @androidx.room.* <fields>;
}
-dontwarn androidx.room.paging.**

# --- Compose ----------------------------------------------------------------
# Compose ships consumer rules; these only silence the reflection warnings.
-dontwarn androidx.compose.**
-keepclassmembers class androidx.compose.runtime.** { *; }

# --- DataStore / SQLite -----------------------------------------------------
-dontwarn androidx.datastore.**
-dontwarn androidx.sqlite.**

# --- Coil / OkHttp / Okio ---------------------------------------------------
-dontwarn coil.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class coil.** { *; }

# --- ML Kit (translate, language id, barcode) -------------------------------
# The AARs carry their own consumer rules; keep only the warnings quiet.
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }

# --- Coroutines / Kotlin ----------------------------------------------------
-dontwarn kotlinx.coroutines.**
-dontwarn org.jetbrains.annotations.**
-keep class kotlin.Metadata { *; }
