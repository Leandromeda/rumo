# Keep kotlinx.serialization models for sync protocol
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.leandromeda.rumo.sync.**$$serializer { *; }
-keepclassmembers class com.leandromeda.rumo.sync.** {
    *** Companion;
}
-keepclasseswithmembers class com.leandromeda.rumo.sync.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.leandromeda.rumo.domain.model.**$$serializer { *; }
-keepclassmembers class com.leandromeda.rumo.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.leandromeda.rumo.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# MapLibre Native Android
-dontwarn org.maplibre.**
-keep class org.maplibre.android.** { *; }
-keep class org.maplibre.geojson.** { *; }
