-keepattributes *Annotation*, InnerClasses
-dontwarn kotlinx.serialization.**
-keep class com.jyan.nebulatv.data.model.** { *; }

# --- Ofuscación (R8) ---
-keepattributes Signature

# kotlinx.serialization: conserva los serializadores generados.
-keep,includedescriptorclasses class com.jyan.nebulatv.**$$serializer { *; }
-keepclassmembers class com.jyan.nebulatv.** { *** Companion; }
-keepclasseswithmembers class com.jyan.nebulatv.** { kotlinx.serialization.KSerializer serializer(...); }

# Room: las entidades y la base de datos se crean por reflexión.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
