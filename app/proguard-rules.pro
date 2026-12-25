# Keep kotlinx.serialization models for Google Calendar API v3
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.invi.app.data.calendar.**$$serializer { *; }
-keepclassmembers class com.invi.app.data.calendar.** {
    *** Companion;
}
-keepclasseswithmembers class com.invi.app.data.calendar.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep ML Kit classes
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }

# Keep Room entities
-keep class com.invi.app.data.local.** { *; }
