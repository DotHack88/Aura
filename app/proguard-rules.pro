# ============================================================
#  Aura — ProGuard / R8 Rules
# ============================================================

# ── Generali ────────────────────────────────────────────────
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes Exceptions
-keepattributes InnerClasses
-keepattributes EnclosingMethod
-keepattributes SourceFile,LineNumberTable   # mantieni stacktrace leggibili

# ── Kotlin ──────────────────────────────────────────────────
-keep class kotlin.** { *; }
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**
-keepclassmembers class **$WhenMappings { <fields>; }
-keepclassmembers class kotlin.Lazy { *; }

# ── Jetpack Compose ─────────────────────────────────────────
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# ── Firebase ────────────────────────────────────────────────
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Firebase Firestore — mantieni i data class per serializzazione
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
}
-keep class * {
    @com.google.firebase.firestore.DocumentId <fields>;
}

# ── Retrofit + OkHttp ───────────────────────────────────────
-keep class retrofit2.** { *; }
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keep class okio.** { *; }

# ── Gson ────────────────────────────────────────────────────
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# ── Room ────────────────────────────────────────────────────
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-keepclassmembers @androidx.room.Entity class * { *; }

# ── Coil ────────────────────────────────────────────────────
-keep class coil.** { *; }
-dontwarn coil.**

# ── NewPipeExtractor ────────────────────────────────────────
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**

# Rhino (motore JS usato da NewPipe per l'estrazione): senza -keep
# R8 in release rimuove classi caricate via reflection e rompe lo stream.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-dontwarn org.mozilla.**

# jsoup (parser HTML usato da NewPipe): -dontwarn non basta in release.
-keep class org.jsoup.** { *; }
-keepclassmembers class org.jsoup.** { *; }
-dontwarn org.jsoup.**

-dontwarn com.grack.**

# ── ExoPlayer / Media3 ──────────────────────────────────────
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ── Google Cast SDK ─────────────────────────────────────────
-keep class com.google.android.gms.cast.** { *; }
-keep class com.google.android.gms.cast.framework.** { *; }
-dontwarn com.google.android.gms.cast.**

# ── MediaRouter ─────────────────────────────────────────────
-keep class androidx.mediarouter.** { *; }
-dontwarn androidx.mediarouter.**

# ── Palette API ─────────────────────────────────────────────
-keep class androidx.palette.** { *; }

# ── App: data class / model ─────────────────────────────────
# Mantieni tutti i data class del pacchetto app (usati da Room/Firestore/Gson)
-keep class com.muse.app.data.** { *; }
-keep class com.muse.app.model.** { *; }
-keep class com.muse.app.domain.** { *; }

# ── Coroutines ──────────────────────────────────────────────
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# ── Protobuf / Firestore well-known types ────────────────────
# Firestore a runtime serve SOGLI due insiemi complementari di classi:
#   - com.google.protobuf:protobuf-javalite (ByteString, WriteStream.<clinit>)
#   - i tipi well-known com.google.type (LatLng) / com.google.rpc (Status),
#     referiti dai model com.google.firestore.v1
# I tipi type/rpc arrivano dal jar "stripped" di protolite-well-known-types
# (task stripProtoliteWellKnownTypes in app/build.gradle.kts): è l'aar Firebase
# con com/google/protobuf/* rimosso per evitare il duplicato delle 101 classi
# DescriptorProtos* (identiche) rispetto a protobuf-javalite.
# -dontwarn: silenziano solo warning di build; le classi esistono a runtime.
-dontwarn com.google.protobuf.**
-dontwarn com.google.rpc.Status
-dontwarn com.google.type.LatLng
-dontwarn com.google.type.LatLng$Builder
