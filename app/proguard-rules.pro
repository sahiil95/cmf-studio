# CMF Studio R8 / ProGuard rules
-keep class com.sahiil95.cmfstudio.** { *; }
-keep class com.cmfwatch.companion.ble.** { *; }
-keep class com.cmfwatch.companion.domain.** { *; }
-keep class com.cmfwatch.companion.storage.** { *; }
-keep class tools.fmc.companion.wire.** { *; }

# Keep Android Play Services & Health Connect reflection hooks
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**
-keep class androidx.health.connect.** { *; }
-dontwarn androidx.health.connect.**

# Keep OkHttp / Aptabase / Kotlin serialization helpers clean
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.aptabase.**
-dontwarn org.slf4j.**
-keep class org.json.** { *; }
