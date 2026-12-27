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

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
