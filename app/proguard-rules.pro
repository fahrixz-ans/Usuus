# Aturan R8/ProGuard Transaction Flow.
# Saat ini minify dimatikan secara default; aktifkan setelah verifikasi.

# --- kotlinx-serialization ---
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.fantrative.transactionflow.**$$serializer { *; }
-keepclassmembers class com.fantrative.transactionflow.** { *** Companion; }
-keepclasseswithmembers class com.fantrative.transactionflow.** { kotlinx.serialization.KSerializer serializer(...); }

# --- MPAndroidChart ---
-keep class com.github.mikephil.charting.** { *; }
-dontwarn com.github.mikephil.charting.**

# --- Firebase (umumnya sudah membawa aturan konsumen) ---
-dontwarn com.google.firebase.**

# --- Coil ---
-dontwarn coil.**
