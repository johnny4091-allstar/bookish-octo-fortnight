# Keep kotlinx.serialization metadata for DTOs.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.example.cookbook.** {
    *** Companion;
}
