package com.muse.app.player

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Brano ridotto a ciò che serve per ripristinare la riproduzione:
 * i campi obbligatori di [Track] (il resto ha default nel data class).
 */
data class TrackLite(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val durationMs: Long
)

/**
 * Snapshot della coda del player per il ripristino da idle (widget home screen).
 * Persistito da [PlayerManager.saveQueueSnapshot] e letto da [PlayerManager.resumeLastSession].
 */
data class QueueSnapshot(
    val tracks: List<TrackLite> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0L
) {
    companion object {
        private val snapshotGson = Gson()

        fun toJson(snapshot: QueueSnapshot): String = snapshotGson.toJson(snapshot)

        /** Ritorna null se la stringa è vuota o non valida (snapshot corrotto → no-op a valle). */
        fun fromJson(raw: String?): QueueSnapshot? {
            if (raw.isNullOrEmpty()) return null
            return try {
                snapshotGson.fromJson(raw, object : TypeToken<QueueSnapshot>() {}.type)
            } catch (_: Exception) {
                null
            }
        }
    }
}
