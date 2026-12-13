package com.muse.app.ui.settings

import com.muse.app.player.AudioQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Sink dei suggerimenti (Task 4: seam, sostituito dal [SuggestionRepository]
 * in Task 8). Iniettato, mai costruito internamente: la VM resta pura e
 * testabile su JVM.
 */
interface SuggestionSink {
    suspend fun add(text: String, uid: String): Result<Unit>
}

/**
 * Stub di [SuggestionSink] per Task 4: nessun backend ancora (il Task 8 lo
 * sostituisce col repository Firestore). Restituisce un fallimento così
 * l'UI non conferma mai un invio che non è realmente partito.
 */
object NoopSuggestionSink : SuggestionSink {
    override suspend fun add(text: String, uid: String): Result<Unit> =
        Result.failure(IllegalStateException("L'invio dei suggerimenti sarà attivo a breve."))
}

/**
 * Seam dell'avatar (Task 6): astrae [com.muse.app.data.remote.AvatarRepository]
 * così la VM resta testabile su JVM. Implementazione Firebase in
 * [FirebaseAvatarStore]; [NoopAvatarStore] è lo stub usato finché lo screen
 * non la fornisce (niente caricamento silenzioso: fallisce).
 */
interface AvatarStore {
    /** Carica l'avatar e ritorna l'URL (già scritto su Firestore). */
    suspend fun uploadAvatar(uid: String, jpegBytes: ByteArray): Result<String>

    /** Rimuove l'avatar (oggetto + campo `avatarUrl`). */
    suspend fun removeAvatar(uid: String): Result<Unit>

    /** Ritorna l'`avatarUrl` persistita di [uid] (null se assente). */
    suspend fun loadAvatar(uid: String): Result<String?>
}

/** Stub di [AvatarStore] per il Task 4 (sostituito da [FirebaseAvatarStore]). */
object NoopAvatarStore : AvatarStore {
    private val notReady = IllegalStateException("Il caricamento avatar sarà attivo a breve.")
    override suspend fun uploadAvatar(uid: String, jpegBytes: ByteArray): Result<String> = Result.failure(notReady)
    override suspend fun removeAvatar(uid: String): Result<Unit> = Result.failure(notReady)
    override suspend fun loadAvatar(uid: String): Result<String?> = Result.success(null)
}

/**
 * Stato UI della sezione Impostazioni. Immutabile (copy su ogni transizione).
 */
data class SettingsUiState(
    val avatarUrl: String? = null,
    val avatarPickPending: Boolean = false,
    val avatarUploading: Boolean = false,
    val avatarError: String? = null,
    val selectedQuality: AudioQuality = AudioQuality.AUTOMATIC,
    val suggestionDraft: String = "",
    val suggestionSubmitting: Boolean = false,
    val suggestionSent: Boolean = false,
    val suggestionError: String? = null
)

/**
 * Stato logico della sezione Impostazioni (Task 4). Classe pura (non è un
 * [androidx ViewModel], in coerenza con il progetto che oggi non ne usa):
 * espone un unico [StateFlow] + sink di eventi.
 *
 * Dipende da seam iniettati, non da oggetti Android/Firebase:
 * - [currentQualityProvider] / [applyAudioQuality] astraggono
 *   `AudioQualityPref` + `PlayerManager.applyAudioQuality` (Task 1/3);
 * - [suggestionSink] è il seam del suggerimento (Task 8 lo realizza su
 *   Firestore);
 * - `userName`/`userEmail`/`uid`/`avatarUrl` sono valori immutabili forniti
 *   dallo screen; [scope] è iniettabile per test pure-JVM.
 * - [avatarStore] è il seam dell'avatar (Task 6): upload/rimozione/read-back.
 */
class SettingsViewModel(
    private val currentQualityProvider: () -> AudioQuality,
    private val applyAudioQuality: (AudioQuality) -> Unit,
    private val suggestionSink: SuggestionSink,
    val userName: String? = null,
    val userEmail: String? = null,
    val uid: String? = null,
    avatarUrl: String? = null,
    private val onPickAvatar: ((String) -> Unit)? = null,
    private val avatarStore: AvatarStore = NoopAvatarStore,
    private val scope: CoroutineScope
) {

    private val _state = MutableStateFlow(
        SettingsUiState(
            avatarUrl = avatarUrl,
            selectedQuality = currentQualityProvider()
        )
    )
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    /** Iniziali + colore avatar puri, delegati ad [AvatarResolver]. */
    val avatarInitials: String get() = AvatarResolver.initials(userName, userEmail)
    val avatarColor: Long get() = AvatarResolver.colorFor(seedForColor())

    private fun seedForColor(): String = uid ?: userEmail ?: "muse"

    /** Seleziona un tier: lo applica al player e aggiorna lo stato. */
    fun onQualitySelected(quality: AudioQuality) {
        applyAudioQuality(quality)
        _state.update { it.copy(selectedQuality = quality) }
    }

    /**
     * Seam avatar (Task 4): registra la pending-pick e inoltra la stringa
     * URI. L'upload vero (Task 6) scriverà su `avatarUrl` + Firestore.
     */
    fun onPickAvatar(uriString: String) {
        _state.update { it.copy(avatarPickPending = true) }
        onPickAvatar?.invoke(uriString)
    }

    /**
     * Carica l'avatar (Task 6): passa i byte JPEG al [avatarStore], azzera il
     * flag pending e imposta l'URL sul successo. Al fallimento conserva l'avatar
     * precedente ("keep previous avatar on failure") e mostra l'errore.
     * Senza uid non si tenta nemmeno l'invio.
     */
    fun uploadAvatar(jpegBytes: ByteArray) {
        val uid = requireUid()
        if (uid == null) {
            _state.update { it.copy(avatarError = "Accedi per caricare l'avatar.") }
            return
        }
        scope.launch {
            _state.update { it.copy(avatarUploading = true, avatarError = null) }
            avatarStore.uploadAvatar(uid, jpegBytes).fold(
                onSuccess = { url ->
                    _state.update {
                        it.copy(
                            avatarUploading = false,
                            avatarUrl = url,
                            avatarPickPending = false,
                            avatarError = null
                        )
                    }
                },
                onFailure = {
                    _state.update {
                        it.copy(avatarUploading = false, avatarError = "Caricamento non riuscito: riprova.")
                    }
                }
            )
        }
    }

    /** Rimuove l'avatar: azzera l'URL sul successo, conserva l'avatar al fallimento. */
    fun removeAvatar() {
        val uid = requireUid()
        if (uid == null) {
            _state.update { it.copy(avatarError = "Accedi per gestire l'avatar.") }
            return
        }
        scope.launch {
            _state.update { it.copy(avatarUploading = true, avatarError = null) }
            avatarStore.removeAvatar(uid).fold(
                onSuccess = {
                    _state.update { it.copy(avatarUploading = false, avatarUrl = null, avatarError = null) }
                },
                onFailure = {
                    _state.update {
                        it.copy(avatarUploading = false, avatarError = "Rimozione non riuscita: riprova.")
                    }
                }
            )
        }
    }

    /**
     * Segna un errore lato UI (es. fallimento del resize, che la VM non fa).
     * Conserva l'avatar precedente, azzera il pending e mostra il messaggio.
     */
    fun reportAvatarError(message: String) {
        _state.update { it.copy(avatarError = message, avatarPickPending = false, avatarUploading = false) }
    }

    /** Ri-legge l'`avatarUrl` persistita dal [avatarStore] (es. all'apertura). */
    fun refreshAvatar() {
        val uid = requireUid() ?: return
        scope.launch {
            avatarStore.loadAvatar(uid).getOrNull()?.let { url ->
                _state.update { it.copy(avatarUrl = url.ifEmpty { null }) }
            }
        }
    }

    /** Aggiorna la bozza di suggerimento (validazione al submit, non qui). */
    fun updateSuggestionDraft(text: String) {
        _state.update { it.copy(suggestionDraft = text, suggestionSent = false, suggestionError = null) }
    }

    /**
     * Validazione a livello VM (Task 4): non autenticato, testo vuoto o
     * > [MAX_SUGGESTION_LENGTH] rifiutati prima di chiamare il sink. Su testo
     * valido [suggestionSink] è chiamato; il draft è svuotato solo al
     * successo. Un fallimento del sink mantiene la bozza e mostra l'errore.
     */
    fun submitSuggestion() {
        val uid = requireUid()
        if (uid == null) {
            _state.update { it.copy(suggestionError = "Accedi per inviare un suggerimento.") }
            return
        }
        val text = _state.value.suggestionDraft.trim()
        if (text.isEmpty()) {
            _state.update { it.copy(suggestionError = "Scrivi qualcosa prima di inviare.") }
            return
        }
        if (text.length > MAX_SUGGESTION_LENGTH) {
            _state.update {
                it.copy(suggestionError = "Il suggerimento può avere al massimo $MAX_SUGGESTION_LENGTH caratteri.")
            }
            return
        }
        scope.launch {
            _state.update { it.copy(suggestionSubmitting = true, suggestionError = null) }
            suggestionSink.add(text, uid).fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            suggestionSubmitting = false,
                            suggestionDraft = "",
                            suggestionSent = true,
                            suggestionError = null
                        )
                    }
                },
                onFailure = {
                    _state.update {
                        it.copy(suggestionSubmitting = false, suggestionError = "Invio non riuscito: riprova.")
                    }
                }
            )
        }
    }

    private fun requireUid(): String? = uid?.takeIf { it.isNotBlank() }

    companion object {
        const val MAX_SUGGESTION_LENGTH = 2000
    }
}
