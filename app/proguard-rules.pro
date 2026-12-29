# GeoStamp R8 Full-Mode Hardening
-repackageclasses ''
-allowaccessmodification
-obfuscationdictionary obfuscation-dict.txt
-classobfuscationdictionary obfuscation-dict.txt
-packageobfuscationdictionary obfuscation-dict.txt

# Strip all Android logging in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# Strip Kotlin debug assertions & source info
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNull(...);
    public static void checkNotNullParameter(...);
    public static void checkNotNullExpressionValue(...);
}

# Keep JNI Bridge classes & native entry points
-keep class com.suprastudios.geostamp.security.ShieldBridge {
    native <methods>;
}
-keep class com.suprastudios.geostamp.storage.VisionBridge {
    native <methods>;
}

# Keep LiteRT (TensorFlow Lite) runtime & JNI entry points under R8 Full Mode
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# CameraX & Camera2 Interop safety
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-dontwarn com.google.j2objc.annotations.*
-dontwarn javax.annotation.**
