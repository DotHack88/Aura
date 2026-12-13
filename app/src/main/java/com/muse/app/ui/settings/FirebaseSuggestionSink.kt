package com.muse.app.ui.settings

import com.muse.app.data.remote.SuggestionRepository

/**
 * Adattatore Firebase per il seam [SuggestionSink]: delega a
 * [SuggestionRepository] (che scrive su Firestore `suggestions`). Così la VM
 * resta pura e lo screen passa qui il repository reale (Task 8).
 */
class FirebaseSuggestionSink(
    private val repository: SuggestionRepository
) : SuggestionSink {
    override suspend fun add(text: String, uid: String): Result<Unit> =
        repository.add(text, uid)
}
