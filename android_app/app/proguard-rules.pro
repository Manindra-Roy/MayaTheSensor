# Keep OkHttp / Okio / Coroutines / MAYA data models under R8 full mode
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.maya.sentinel.data.** { *; }
-keepclassmembers class com.maya.sentinel.data.** { *; }

# Preserve Kotlin coroutines & DebugProbes
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.flow.**
