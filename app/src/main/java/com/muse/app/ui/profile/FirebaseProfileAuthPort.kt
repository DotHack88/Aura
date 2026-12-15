package com.muse.app.ui.profile

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Implementazione [ProfileAuthPort] su Firebase Auth (Task 9). I task di
 * login/registrazione/reset sono `await()`ati; la `CancellationException`
 * viene ri-propagata (non ingoiata: la guida la coroutines della VM) e gli
 * errori Firebase diventano `Result.failure` con l'eccezione originale.
 */
class FirebaseProfileAuthPort(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) : ProfileAuthPort {

    override suspend fun signInWithEmail(email: String, password: String): Result<String> {
        return try {
            val result = firebaseAuth.signInWithEmailAndPassword(email, password).await()
            Result.success(requireNotNull(result.user?.uid) { "Accesso riuscito ma uid assente." })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun registerWithEmail(email: String, password: String): Result<String> {
        return try {
            val result = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
            Result.success(requireNotNull(result.user?.uid) { "Registrazione riuscita ma uid assente." })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        return try {
            firebaseAuth.sendPasswordResetEmail(email).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
