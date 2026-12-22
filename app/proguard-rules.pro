# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# ==============================================================================
# Hilt — Dagger 2.51.1
# ==============================================================================
# Preserve HiltViewModel constructors injected by Hilt — needed so that the
# generated _HiltModules are not removed by R8 when processing the component.
-keepclassmembers class * {
    @dagger.hilt.android.lifecycle.HiltViewModel <init>(...);
}

# ==============================================================================
# Retrofit 2.11.0 + OkHttp 4.x
# ==============================================================================
# R8 strict full mode (AGP 9.x) — liste explicite des attributs à conserver
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeInvisibleAnnotations,RuntimeInvisibleParameterAnnotations,Signature,Exceptions

# Keep the Retrofit core classes and generated adapters
-keep class retrofit2.** { *; }
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

# OkHttp / Okio — suppress warnings about internal APIs not present on Android
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# ==============================================================================
# Gson (converter-gson used via GsonConverterFactory in NetworkModule)
# ==============================================================================
# Keep Gson runtime
-keep class com.google.gson.** { *; }
# Note : *Annotation* remplacé par la liste explicite dans la section Retrofit ci-dessus (R8 strict)

# Keep fields annotated with @SerializedName so Gson can (de)serialize them
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep DTOs used by Retrofit + Gson
-keep class be.streaming.realstream.core.network.dto.** { *; }

# ==============================================================================
# Room 2.8.x — R8 strict full mode (AGP 9.x)
# ==============================================================================
# Constructeurs explicites requis par R8 strict full mode
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn androidx.room.**

# ==============================================================================
# Kotlin Coroutines 1.8.1
# ==============================================================================
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# Required for coroutine debugging/stacktrace recovery in release builds
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# ==============================================================================
# Media3 / ExoPlayer 1.4.1
# ==============================================================================
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ==============================================================================
# Domain models — never obfuscate field names used in mappers and data classes
# ==============================================================================
-keep class be.streaming.realstream.core.domain.model.** { *; }
-keep class be.streaming.realstream.core.network.** { *; }

# ==============================================================================
# Conscrypt (standalone CA store embedded for older Android TV firmwares)
# ==============================================================================
-dontwarn org.conscrypt.**
-keep class org.conscrypt.** { *; }

# ==============================================================================
# Logs de debug (noms de fichiers, états de connexion) : retirés de la release
# ==============================================================================
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
