package com.muse.app.ui.profile

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Seam di auth email/password (Task 9): astrae Firebase così
 * [ProfileViewModel] resta pura e testabile su JVM (niente Firebase nei test).
 */
interface ProfileAuthPort {
    /** Accesso; sul successo ritorna l'`uid` dell'utente. */
    suspend fun signInWithEmail(email: String, password: String): Result<String>

    /** Registrazione; sul successo ritorna l'`uid` dell'utente. */
    suspend fun registerWithEmail(email: String, password: String): Result<String>

    /** Invia la email di ripristino password. */
    suspend fun sendPasswordReset(email: String): Result<Unit>
}

/** Stato UI (immutabile) della sezione login email/password. */
data class AuthUiState(
    val isBusy: Boolean = false,
    val isSignedIn: Boolean = false,
    val signedInUid: String? = null,
    val error: String? = null,
    val isResetSent: Boolean = false
)

/**
 * Stato logico del login email/password (Task 9). Classe pura (non un
 * [androidx ViewModel], in coerenza col progetto che oggi non ne usa):
 * espone un unico [StateFlow] + sink di eventi.
 *
 * - [port] astrae Firebase (impl in [FirebaseProfileAuthPort]);
 * - [scope] è iniettabile per test pure-JVM.
 *
 * La validazione è a livello client (formato email + lunghezza password) e i
 * messaggi di errore sono generici in italiano (mai i dettagli dell'eccezione
 * Firebase).
 */
class ProfileViewModel(
    private val port: ProfileAuthPort,
    private val scope: CoroutineScope
) {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    /** Accesso email/password: valida, poi chiama [ProfileAuthPort.signInWithEmail]. */
    fun emailLogin(email: String, password: String) {
        val invalid = validateCredentials(email, password)
        if (invalid != null) {
            _state.update { it.copy(error = invalid) }
            return
        }
        scope.launch {
            _state.update { it.copy(isBusy = true, error = null, isResetSent = false) }
            port.signInWithEmail(email, password).fold(
                onSuccess = { uid ->
                    _state.update {
                        it.copy(isBusy = false, isSignedIn = true, signedInUid = uid, error = null)
                    }
                },
                onFailure = {
                    _state.update { it.copy(isBusy = false, error = GENERIC_AUTH_ERROR) }
                }
            )
        }
    }

    /** Registrazione email/password: stessa validazione, poi [ProfileAuthPort.registerWithEmail]. */
    fun emailRegister(email: String, password: String) {
        val invalid = validateCredentials(email, password)
        if (invalid != null) {
            _state.update { it.copy(error = invalid) }
            return
        }
        scope.launch {
            _state.update { it.copy(isBusy = true, error = null, isResetSent = false) }
            port.registerWithEmail(email, password).fold(
                onSuccess = { uid ->
                    _state.update {
                        it.copy(isBusy = false, isSignedIn = true, signedInUid = uid, error = null)
                    }
                },
                onFailure = {
                    _state.update { it.copy(isBusy = false, error = GENERIC_REGISTER_ERROR) }
                }
            )
        }
    }

    /** "Password dimenticata?": valida l'email, poi [ProfileAuthPort.sendPasswordReset]. */
    fun forgotPassword(email: String) {
        val invalid = validateEmail(email)
        if (invalid != null) {
            _state.update { it.copy(error = invalid, isResetSent = false) }
            return
        }
        scope.launch {
            _state.update { it.copy(isBusy = true, error = null, isResetSent = false) }
            port.sendPasswordReset(email).fold(
                onSuccess = {
                    _state.update { it.copy(isBusy = false, isResetSent = true, error = null) }
                },
                onFailure = {
                    _state.update { it.copy(isBusy = false, error = GENERIC_RESET_ERROR) }
                }
            )
        }
    }

    /**
     * Azzera lo stato UI (chiamato dal logout): evita che flag stantii
     * (isSignedIn, isResetSent, error) riemergano alla card login del
     * successivo accesso.
     */
    fun reset() {
        _state.value = AuthUiState()
    }

    companion object {
        const val MIN_PASSWORD_LENGTH = 6

        /** Formato email (validazione client; il server resta la fonte di verità). */
        val EMAIL_REGEX = Regex("^[A-Za-z0-9+._%\\-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

        const val GENERIC_AUTH_ERROR = "Accesso non riuscito: verifica le credenziali."
        const val GENERIC_REGISTER_ERROR = "Registrazione non riuscita: riprova."
        const val GENERIC_RESET_ERROR = "Invio della email di ripristino non riuscito: riprova."

        /** Ritorna l'errore di validazione (messaggio italiano) o `null` se email valida. */
        fun validateEmail(email: String): String? = when {
            email.isBlank() -> "Inserisci un indirizzo email."
            !EMAIL_REGEX.matches(email.trim()) -> "Indirizzo email non valido."
            else -> null
        }

        /** Ritorna l'errore di validazione (messaggio italiano) o `null` se valida. */
        fun validatePassword(password: String): String? =
            if (password.length < MIN_PASSWORD_LENGTH) {
                "La password deve avere almeno $MIN_PASSWORD_LENGTH caratteri."
            } else {
                null
            }

        /** Email + password; ritorna il primo errore (messaggio italiano) o `null`. */
        fun validateCredentials(email: String, password: String): String? =
            validateEmail(email) ?: validatePassword(password)
    }
}
