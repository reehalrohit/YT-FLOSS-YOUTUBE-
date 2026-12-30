# Standard R8 shrinking & optimization (no homoglyph dictionaries or repackaging)

# Strip verbose/debug/info logging calls in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# --- NewPipeExtractor (keep YouTube extractor + Rhino JS engine; allow R8 to shrink unused services) ---
-keep class org.schabi.newpipe.extractor.services.youtube.** { *; }
-keep class org.schabi.newpipe.extractor.downloader.** { *; }
-keep class org.schabi.newpipe.extractor.localization.** { *; }
-keep class org.schabi.newpipe.extractor.stream.** { *; }
-keep class org.schabi.newpipe.extractor.exceptions.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.mozilla.javascript.**
-dontwarn javax.script.**
-dontwarn com.google.protobuf.**
-dontwarn org.jsoup.**
-dontwarn org.w3c.dom.**

# --- youtubedl-android & FFmpeg & Jackson (keep entry points & annotated fields only) ---
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class com.fasterxml.jackson.annotation.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class com.yausername.youtubedl_android.mapper.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn java.beans.**

# --- kotlinx.serialization ---
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keep @kotlinx.serialization.Serializable class ** { *; }

# --- OkHttp / Media3 / Coil (rely on official AAR consumer rules instead of keeping everything) ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keep class androidx.media3.common.util.UnstableApi { *; }

# --- Room entities (Room KSP generates direct references; keep schema classes) ---
-keep @androidx.room.Entity class io.github.ytfloss.data.db.** { <fields>; <init>(...); }
