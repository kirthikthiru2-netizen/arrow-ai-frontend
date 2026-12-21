# ProGuard / R8 rules for ARROW AI
-keepattributes Signature
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.lifecycle.OnLifecycleEvent *;
}

# Gson & Retrofit DTOs
-keep class com.arrowai.app.data.remote.dto.** { *; }
-keepattributes InnerClasses,EnclosingMethod

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# Google LiteRT-LM Native & Kotlin Bindings
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# Markwon & Prism4j
-keep class io.noties.markwon.** { *; }
-keep class io.noties.prism4j.** { *; }
-dontwarn org.commonmark.**
