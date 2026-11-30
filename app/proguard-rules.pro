# Jar Tools - aturan R8 (obfuscation). Dipakai bila -Pjt.minify=true (bawaan jt.sh).
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# youtubedl-android memakai refleksi dan Jackson untuk membaca hasil yt-dlp
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.io.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }
-dontwarn com.fasterxml.jackson.databind.**
-dontwarn java.beans.**
-dontwarn javax.lang.model.**
-dontwarn org.w3c.dom.bootstrap.DOMImplementationRegistry
-dontwarn org.apache.commons.compress.**

# Buang log v/d/i dari build (log w/e tetap ada untuk diagnosis)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
