package com.muse.app.data.remote

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageReference
import kotlinx.coroutines.tasks.await

/**
 * Port per l'upload/rimozione dell'oggetto avatar su Firebase Storage.
 * Astrarre il transport mantiene [AvatarRepository] puro e testabile su JVM.
 */
interface AvatarStorage {
    /** Carica i byte JPEG su `users/{uid}/avatar` (overwrite) e ritorna l'URL di download. */
    suspend fun uploadJpeg(uid: String, jpegBytes: ByteArray): String

    /** Elimina l'oggetto `users/{uid}/avatar` (no-op se assente). */
    suspend fun deleteAvatar(uid: String)
}

/**
 * Port per lo stato avatar nel documento Firestore `users/{uid}`.
 * Scrive solo il campo `avatarUrl` (stringa; `""` = nessun avatar).
 */
interface AvatarDocs {
    suspend fun setAvatarUrl(uid: String, avatarUrl: String)
    /** Ritorna l'`avatarUrl` corrente (null se il campo è assente). */
    suspend fun getAvatarUrl(uid: String): String?
}

/**
 * Implementazione Firebase di [AvatarStorage]: oggetto su `users/{uid}/avatar`
 * (JPEG, overwrite) → URL di download.
 */
class FirebaseAvatarStorage(
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
) : AvatarStorage {

    private fun ref(uid: String): StorageReference = storage.reference.child("users/$uid/avatar")

    override suspend fun uploadJpeg(uid: String, jpegBytes: ByteArray): String {
        val metadata = StorageMetadata.Builder().setContentType("image/jpeg").build()
        ref(uid).putBytes(jpegBytes, metadata).await()
        return ref(uid).downloadUrl.await().toString()
    }

    override suspend fun deleteAvatar(uid: String) {
        ref(uid).delete().await()
    }
}

/**
 * Implementazione Firestore di [AvatarDocs]: update del campo `avatarUrl` sul
 * documento `users/{uid}` (solo quel campo, senza toccare gli altri).
 */
class FirestoreAvatarDocs(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : AvatarDocs {

    override suspend fun setAvatarUrl(uid: String, avatarUrl: String) {
        // merge-set invece di update: crea il doc `users/{uid}` se non esiste
        // (es. utente appena registrato che non ha ancora syncato nulla), senza
        // sovrascrivere gli altri campi.
        firestore.collection("users").document(uid)
            .set(mapOf("avatarUrl" to avatarUrl), SetOptions.merge())
            .await()
    }

    override suspend fun getAvatarUrl(uid: String): String? =
        firestore.collection("users").document(uid)
            .get()
            .await()
            .getString("avatarUrl")
            .takeIf { it != null }
}

/**
 * Orchestrazione dell'avatar (Task 6): valida gli input, carica il JPEG
 * (già ridimensionato via [com.muse.app.util.ImageResize]) su Storage, scrive
 * l'URL su Firestore e ritorna l'URL.
 *
 * Un errore a storage lascia il doc intatto (il doc si scrive solo dopo il
 * successo). [removeAvatar] elimina l'oggetto e azzera l'URL.
 */
class AvatarRepository(
    private val storage: AvatarStorage,
    private val docs: AvatarDocs,
) {
    companion object {
        /** Factory con i transport Firebase di default. */
        fun firebase() = AvatarRepository(FirebaseAvatarStorage(), FirestoreAvatarDocs())
    }

    suspend fun uploadAvatar(uid: String, jpegBytes: ByteArray): Result<String> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("Uid non valido per l'avatar."))
        if (jpegBytes.isEmpty()) return Result.failure(IllegalStateException("Byte immagine vuoti."))
        return runCatching {
            val url = storage.uploadJpeg(uid, jpegBytes)
            docs.setAvatarUrl(uid, url)
            url
        }
    }

    suspend fun removeAvatar(uid: String): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("Uid non valido per l'avatar."))
        return runCatching {
            storage.deleteAvatar(uid)
            docs.setAvatarUrl(uid, "")
        }
    }

    /** Ritorna l'`avatarUrl` corrente di [uid] (null se non c'è ancora). */
    suspend fun loadAvatar(uid: String): Result<String?> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("Uid non valido per l'avatar."))
        return runCatching { docs.getAvatarUrl(uid) }
    }
}
