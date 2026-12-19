# Regras R8/ProGuard do app One (Sprint 6 - release hardening)

# Preserva contratos JSON do kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.one.app.**$$serializer { *; }
-keepclassmembers class com.one.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.one.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserva modelos de persistencia Room
-keep class com.one.app.data.local.** { *; }

# osmdroid usa reflexao em alguns componentes internos de tiles/overlays
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# Dependencias opcionais de plataformas JVM referenciadas por OkHttp / Kotlinx
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
