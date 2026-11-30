package com.muse.app.data.remote

import android.content.Context
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.muse.app.R
import kotlinx.coroutines.tasks.await

/** Errore del login Google con messaggio user-facing in italiano. */
class GoogleSignInException(message: String) : Exception(message)

/**
 * Login Google su Android (progetto canone `aura-452ee`).
 *
 * API reale di `play-services-auth:21.0.0` (verificata sui jar): il flow moderno
 * Task-based non esiste qui — si usa il classico intent flow:
 *
 *   1. UI costruisce `GoogleSignInClient` = `GoogleSignIn.getClient(context, buildOptions(context))`
 *   2. UI registra un Activity-Result su `client.signInIntent`
 *   3. dal risultato si estrae l'account con `GoogleSignIn.getSignedInAccountFromIntent(data)`
 *   4. se l'account è presente: `completeFbAuth(account.idToken)`
 *
 * La logica "pura" (mapping dello stato → messaggio, formattazione durata) vive qui
 * ed è testabile su JVM.
 */
object GoogleSignHelper {

    /** Valore di [android.app.Activity.RESULT_CANCELED] (0). */
    const val RESULT_CANCELED = 0

    /**
     * Opzioni Google Sign-In con ID-token per il progetto Firebase corrente.
     * `R.string.default_web_client_id` è generato dal plugin google-services
     * (qui il client type-3 di `aura-452ee`).
     */
    fun buildOptions(context: Context): GoogleSignInOptions =
        GoogleSignInOptions.Builder()
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .build()

    /**
     * Puro. Traduce l'esito del launch intent nel messaggio da mostrare.
     *
     * @param resultCode result code del launcher Activity-Result
     * @param hasAccount se `getSignedInAccountFromIntent` ha prodotto un account valido
     * @return messaggio in italiano, oppure `null` se **non** mostrare errore
     *   (successo oppure annullamento esplicito dell'utente).
     */
    fun resultMessage(resultCode: Int, hasAccount: Boolean): String? = when {
        hasAccount -> null
        resultCode == RESULT_CANCELED -> null
        else -> "Impossibile completare l'accesso con Google. Riprova."
    }

    /** Scambia l'ID-token con le credenziali Firebase e completa l'auth. */
    suspend fun completeFbAuth(idToken: String): FirebaseUser {
        val cred = GoogleAuthProvider.getCredential(idToken, null)
        val result = FirebaseAuth.getInstance().signInWithCredential(cred).await()
        return result.user
            ?: throw GoogleSignInException("Login Google completato ma sessione mancante.")
    }

    /** Formatta [durationMs] nel formato "m:ss" o "h:mm:ss" usato dalla web (es. "3:30"). */
    fun formatDurationText(durationMs: Long): String {
        val totalSec = durationMs / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
