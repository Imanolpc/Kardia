# Reglas de ofuscación R8 / Proguard para Kardia AI Flashcards

# --- Google AI Edge LiteRT-LM ---
# LiteRT-LM utiliza JNI (Java Native Interface) para interactuar con el motor C++ de inferencia local.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# --- PDFBox Android ---
# La biblioteca de extracción de PDFBox utiliza reflexión interna para leer recursos
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**

# --- AnkiDroid API ---
# La API que conecta Kardia con la base de datos de AnkiDroid mediante ContentProvider.
-keep class com.ichi2.anki.api.** { *; }
-dontwarn com.ichi2.anki.api.**

# --- Room Database & AndroidX WorkManager ---
# Evita que R8 elimine constructores instanciados por reflexión durante el arranque
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class androidx.work.impl.WorkDatabase_Impl {
    <init>();
}
-keep class androidx.work.** { *; }
-keep class androidx.startup.** { *; }

# --- OkHttp y Okio ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**

# Reglas generales para conservar nombres de métodos nativos
-keepclasseswithmembernames class * {
    native <methods>;
}

# Conservar atributos útiles para debugging en caso de crasheo
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*

# --- Google Mobile Ads (AdMob) & UMP Consent ---
-dontwarn com.google.android.gms.ads.**
-dontwarn com.google.android.ump.**
