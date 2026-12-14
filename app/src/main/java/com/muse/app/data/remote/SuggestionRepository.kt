package com.muse.app.data.remote

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Port per la scrittura della collection Firestore `suggestions` (Task 8).
 * Astrarre il transport mantiene [SuggestionRepository] puro e testabile su
 * JVM (niente Firebase nei test).
 */
interface SuggestionDocs {
    /**
     * Scrive `{ uid, text, createdAt = serverTimestamp() }` in `suggestions`
     * e incrementa il contatore anti-spam `users/{uid}.suggestionCount`
     * (limitato dalla regola Firestore, review 2026-12-14 MEDIUM #2).
     */
    suspend fun addSuggestion(uid: String, text: String)
}

/**
 * Implementazione Firestore di [SuggestionDocs]. `createdAt` usa
 * `serverTimestamp()` (il timestamp non può essere forgiato dal client;
 * spec A2: la regola Firestore è comunque la fonte di verità).
 *
 * Il contatore `suggestionCount` è un limite *soft* (best-effort): la regola
 * lo verifica alla create, ma il limite duro richiederebbe una Cloud
 * Function (fuori scope, spec A2) — serve comunque a bloccare lo spam
 * casuale ed è il segnale per le regole.
 */
class FirebaseSuggestionDocs(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) : SuggestionDocs {

    override suspend fun addSuggestion(uid: String, text: String) {
        firestore.collection("suggestions")
            .add(
                mapOf(
                    "uid" to uid,
                    "text" to text,
                    "createdAt" to ServerTimestamp()
                )
            )
            .await()
        // merge:true: il doc users/{uid} può non esistere ancora (campo
        // creato on-the-fly; `increment` su campo assente parte da 0).
        firestore.collection("users").document(uid)
            .set(mapOf("suggestionCount" to FieldValue.increment(1)), SetOptions.merge())
            .await()
    }
}

/**
 * Invio di suggerimenti (Task 8): validazione a livello client (testo non
 * vuoto, ≤ [MAX_SUGGESTION_LENGTH] — il limite è applicato anche dalla regola
 * Firestore server-side) e delega della scrittura al port [SuggestionDocs].
 * Ritorna `Result<Unit>`: fallimento esplicito, niente swallow silenzioso.
 */
class SuggestionRepository(
    private val docs: SuggestionDocs = FirebaseSuggestionDocs()
) {
    companion object {
        /** Limite condiviso con la regola Firestore (spec A2). */
        const val MAX_SUGGESTION_LENGTH = 2000
    }

    suspend fun add(text: String, uid: String): Result<Unit> {
        // Trim prima di validare e scrivere (coerenza col mirror web: lì
        // [addSuggestion] valida e salva il testo già trimmato).
        val trimmed = text.trim()
        val err = validate(trimmed, uid)
        if (err != null) return Result.failure(IllegalStateException(err))
        // La cancellazione (es. VM chiusa) deve propagarsi, non diventare
        // un "Invio non riuscito" (regola Kotlin: mai catturare CancellationException).
        return try {
            docs.addSuggestion(uid, trimmed)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Validazione client-side; ritorna il messaggio (null se valido). */
    private fun validate(text: String, uid: String): String? {
        if (text.isBlank()) return "Scrivi qualcosa prima di inviare."
        if (text.length > MAX_SUGGESTION_LENGTH) {
            return "Il suggerimento può avere al massimo $MAX_SUGGESTION_LENGTH caratteri."
        }
        if (uid.isBlank()) return "Accedi per inviare un suggerimento."
        return null
    }
}
