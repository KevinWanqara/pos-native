# kotlinx.serialization: keep generated serializers of @Serializable classes.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.wanqara.posnative.**$$serializer { *; }
-keepclassmembers class com.wanqara.posnative.** {
    *** Companion;
}
-keepclasseswithmembers class com.wanqara.posnative.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Impresoras section (ported from Printers-Wanqara20-Android): Gson models, Retrofit
# interfaces and the ESC/POS libraries are used through reflection.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keepclassmembers,allowshrinking,allowobfuscation interface * { @retrofit2.http.* <methods>; }
-keep,allowshrinking,allowobfuscation class kotlin.coroutines.Continuation
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keep class com.wanqara.posnative.printers.** { *; }
-keep class com.dantsu.escposprinter.** { *; }
-keep class com.github.anastaciocintra.escpos.** { *; }
-dontwarn com.dantsu.escposprinter.**
-dontwarn com.github.anastaciocintra.**
-dontwarn javax.**
-dontwarn java.awt.**
