# CMF Studio R8 / ProGuard rules
-keep class com.sahiil95.cmfstudio.** { *; }
-keep class com.cmfwatch.companion.ble.** { *; }
-keep class com.cmfwatch.companion.domain.** { *; }
-keep class com.cmfwatch.companion.storage.** { *; }
-keep class com.cmfwatch.companion.backup.** { *; }
-keep class com.cmfwatch.companion.features.** { *; }
-keep class tools.fmc.companion.** { *; }

# Keep Kotlin metadata & coroutines safe under R8 with Kotlin 2.4
-keep class kotlin.Metadata { *; }
-keep class kotlinx.coroutines.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Keep Android Play Services & Health Connect reflection hooks
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**
-keep class androidx.health.connect.** { *; }
-dontwarn androidx.health.connect.**

# Keep OkHttp / Okio / org.json intact for HTTP/2 catalog, store & downloads
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-keep class okio.** { *; }
-dontwarn okio.**
-keep class org.json.** { *; }
-dontwarn com.aptabase.**
-dontwarn org.slf4j.**
