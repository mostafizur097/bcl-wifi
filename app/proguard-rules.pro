# NRSuite PRO ProGuard / R8 Keep Rules

-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*

# Kotlinx Serialization
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod

# JSch + BouncyCastle SSH cryptography
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
