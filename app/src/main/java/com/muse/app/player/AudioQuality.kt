package com.muse.app.player

import android.content.Context
import android.content.SharedPreferences

/**
 * Qualità audio a scelta dell'utente. `AUTOMATIC` delega alla rete
 * (Wi-Fi senza cap, dati con cap MEDIUM); i tier espliciti fissano un cap.
 */
enum class AudioQuality(val key: String) {
    AUTOMATIC("automatic"),
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    MAX("max");

    companion object {
        /** Key nota -> tier; key sconosciuta -> [AUTOMATIC]. */
        fun fromKey(key: String): AudioQuality =
            entries.firstOrNull { it.key == key } ?: AUTOMATIC
    }
}

/** Cap di bitrate (bps) per un tier su una rete. `null` = nessun cap. */
fun resolveCap(quality: AudioQuality, isWifi: Boolean): Int? = when (quality) {
    AudioQuality.MAX -> null
    AudioQuality.LOW -> LOW_CAP_BPS
    AudioQuality.MEDIUM -> MEDIUM_CAP_BPS
    AudioQuality.HIGH -> HIGH_CAP_BPS
    AudioQuality.AUTOMATIC -> if (isWifi) null else MEDIUM_CAP_BPS
}

const val LOW_CAP_BPS: Int = 64_000
const val MEDIUM_CAP_BPS: Int = 128_000
const val HIGH_CAP_BPS: Int = 192_000

/**
 * Wrapper su [SharedPreferences] (file `aura_settings`, chiave `audio_quality`).
 * Default [AudioQuality.AUTOMATIC].
 */
class AudioQualityPref(private val prefs: SharedPreferences) {
    companion object {
        const val PREFS_FILE = "aura_settings"
        const val KEY = "audio_quality"

        fun from(context: Context): AudioQualityPref =
            AudioQualityPref(context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE))
    }

    fun current(): AudioQuality =
        AudioQuality.fromKey(prefs.getString(KEY, AudioQuality.AUTOMATIC.key) ?: AudioQuality.AUTOMATIC.key)

    fun set(quality: AudioQuality) {
        prefs.edit().putString(KEY, quality.key).apply()
    }
}
