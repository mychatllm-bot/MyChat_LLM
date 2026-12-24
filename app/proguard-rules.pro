# Hardened ProGuard / R8 rules for Pocket LLM Chat

# Hide original source file names in release stack traces
-renamesourcefileattribute SourceFile
-keepattributes LineNumberTable,Signature,*Annotation*

# Strip verbose and debug log calls from release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Preserve Room database & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# OkHttp / Conscrypt optional warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
