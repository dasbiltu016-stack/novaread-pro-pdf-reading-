# NovaRead Pro — R8 / ProGuard Release Rules
# Preserve line numbers and source filenames for clear crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Room Database: Entities, DAOs, TypeConverters, and generated Impl classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers class * {
    @androidx.room.TypeConverter <methods>;
}
-keep class com.example.data.local.** { *; }
-keep class com.example.data.model.** { *; }

# AndroidX BiometricPrompt & FragmentActivity callbacks
-keep class androidx.biometric.** { *; }
-dontwarn androidx.biometric.**
-keep class com.example.security.** { *; }

# Offline Document Parsers (EPUB, PDF, FB2, CBZ, TXT/MD/HTML), Backup & TTS
-keep class com.example.data.parser.** { *; }
-keep class com.example.data.backup.** { *; }
-keep class com.example.data.repository.** { *; }
-keep class com.example.tts.** { *; }

# XmlPullParser / KXml2 reflection safety
-keepclassmembers class * implements org.xmlpull.v1.XmlPullParser {
    public *;
}

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**

# Coil image loader
-keep class coil.** { *; }
-dontwarn coil.**
