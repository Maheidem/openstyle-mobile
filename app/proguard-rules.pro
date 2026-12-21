# Openstyle Mobile R8 / ProGuard Rules

# Preserve readable stack traces for Play Console crash & ANR deobfuscation
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Native JNI bridge (`openstyle_asr_jni.cpp` calls FindClass / GetMethodID on these classes)
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.openstyle.mobile.asr.TranscribeNative { *; }
-keep class com.openstyle.mobile.asr.NativeWord { *; }
-keep class com.openstyle.mobile.asr.NativeTranscribeResult { *; }
-keep class com.openstyle.mobile.asr.SpeakerTurn { *; }

# Room database, DAOs, and entities
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep class com.openstyle.mobile.data.db.** { *; }

# OkHttp / Okio optional JVM/TLS platform references
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
