package com.muse.app.ui.settings

import com.muse.app.data.remote.AvatarRepository

/**
 * Adattatore Firebase per il seam [AvatarStore]: delega a [AvatarRepository]
 * (che usa Firebase Storage + Firestore). Così la VM resta pura e lo screen
 * passa qui il repository reale.
 */
class FirebaseAvatarStore(
    private val repository: AvatarRepository
) : AvatarStore {
    override suspend fun uploadAvatar(uid: String, jpegBytes: ByteArray): Result<String> =
        repository.uploadAvatar(uid, jpegBytes)

    override suspend fun removeAvatar(uid: String): Result<Unit> =
        repository.removeAvatar(uid)

    override suspend fun loadAvatar(uid: String): Result<String?> =
        repository.loadAvatar(uid)
}
