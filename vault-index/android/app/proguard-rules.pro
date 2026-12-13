# VaultIndex TV R8 / ProGuard Rules

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.vaultindex.tv.data.**$$serializer { *; }
-keepclassmembers class com.vaultindex.tv.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.vaultindex.tv.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# LibVLC JNI / Native bindings (must not be obfuscated or stripped)
-keep class org.videolan.libvlc.** { *; }
-keep interface org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**

# VaultIndex Rust Native Core JNI bindings
-keep class com.vaultindex.tv.data.RustVaultCore { *; }
-keep class com.vaultindex.tv.data.WireFolderSearchMatch** { *; }
-keep class com.vaultindex.tv.data.WireSearchParseResponse** { *; }

# Media3 / ExoPlayer & Jellyfin FFmpeg Extension
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class org.jellyfin.media3.** { *; }
-dontwarn org.jellyfin.media3.**

# OkHttp / Coil
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
