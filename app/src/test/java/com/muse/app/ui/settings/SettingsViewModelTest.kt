package com.muse.app.ui.settings

import com.muse.app.player.AudioQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test TDD (Task 4) della [SettingsViewModel].
 *
 * Fakes a mano (niente mock), pure-JVM: la VM non costruisce PlayerManager
 * né Firebase — dipende dai seam `currentQualityProvider` / `applyAudioQuality`
 * e da un [SuggestionSink] iniettato, quindi è testabile su JVM.
 */
class SettingsViewModelTest {

    /** Fake del sink suggerimenti: registra le chiamate, fallisce su comando. */
    class FakeSuggestionSink : SuggestionSink {
        val submitted = mutableListOf<Pair<String, String>>() // (uid, text)
        var forceFailure: Boolean = false

        override suspend fun add(text: String, uid: String): Result<Unit> {
            if (forceFailure) return Result.failure(IllegalStateException("sink down"))
            submitted.add(uid to text)
            return Result.success(Unit)
        }
    }

    /** Fake del store avatar: registra le chiamate, simula il fallimento su comando. */
    class FakeAvatarStore : AvatarStore {
        var storedUrl: String? = null
        var failUpload: Boolean = false
        var failRemove: Boolean = false
        val uploads = mutableListOf<ByteArray>()
        val removes = mutableListOf<String>()

        override suspend fun uploadAvatar(uid: String, jpegBytes: ByteArray): Result<String> {
            if (failUpload) return Result.failure(IllegalStateException("storage down"))
            uploads.add(jpegBytes)
            val url = "https://cdn.example/avatars/$uid.jpg"
            storedUrl = url
            return Result.success(url)
        }

        override suspend fun removeAvatar(uid: String): Result<Unit> {
            if (failRemove) return Result.failure(IllegalStateException("storage down"))
            removes.add(uid)
            storedUrl = null
            return Result.success(Unit)
        }

        override suspend fun loadAvatar(uid: String): Result<String?> =
            Result.success(storedUrl)
    }

    private fun vmForAvatar(
        store: AvatarStore = FakeAvatarStore(),
        initialAvatarUrl: String? = null,
        uid: String = "uid-1"
    ): SettingsViewModel = SettingsViewModel(
        currentQualityProvider = { AudioQuality.AUTOMATIC },
        applyAudioQuality = {},
        suggestionSink = FakeSuggestionSink(),
        userName = "Emanuele Rossi",
        userEmail = "ema@example.com",
        uid = uid,
        avatarUrl = initialAvatarUrl,
        avatarStore = store,
        scope = CoroutineScope(Dispatchers.Unconfined)
    )

    private fun vmFor(
        sink: FakeSuggestionSink = FakeSuggestionSink(),
        initialQuality: AudioQuality = AudioQuality.AUTOMATIC,
        onPickAvatar: ((String) -> Unit)? = null
    ): SettingsViewModel = SettingsViewModel(
        currentQualityProvider = { initialQuality },
        applyAudioQuality = {},
        suggestionSink = sink,
        userName = "Emanuele Rossi",
        userEmail = "ema@example.com",
        uid = "uid-1",
        avatarUrl = null,
        onPickAvatar = onPickAvatar,
        avatarStore = FakeAvatarStore(),
        scope = CoroutineScope(Dispatchers.Unconfined)
    )

    @Test
    fun `selecting a quality applies it and updates state`() = runBlocking {
        val applied = mutableListOf<AudioQuality>()
        var pref = AudioQuality.AUTOMATIC
        val vm = SettingsViewModel(
            currentQualityProvider = { pref },
            applyAudioQuality = { applied += it },
            suggestionSink = FakeSuggestionSink(),
            userName = "Emanuele",
            userEmail = null,
            uid = "u",
            avatarUrl = null,
            avatarStore = FakeAvatarStore(),
            scope = CoroutineScope(Dispatchers.Unconfined)
        )
        vm.onQualitySelected(AudioQuality.HIGH)
        pref = AudioQuality.HIGH

        assertEquals(listOf(AudioQuality.HIGH), applied)
        assertEquals(AudioQuality.HIGH, vm.state.value.selectedQuality)
    }

    @Test
    fun `avatar seam sets pending-pick flag and forwards the uri string`() {
        var picked: String? = null
        val vm = vmFor(onPickAvatar = { picked = it })
        vm.onPickAvatar("content://media/123")

        assertTrue(vm.state.value.avatarPickPending)
        assertEquals("content://media/123", picked)
    }

    @Test
    fun `empty suggestion is rejected at the VM level`() = runBlocking {
        val sink = FakeSuggestionSink()
        val vm = vmFor(sink)
        vm.updateSuggestionDraft("")
        vm.submitSuggestion()

        assertTrue(vm.state.value.suggestionError != null)
        assertTrue(sink.submitted.isEmpty())
    }

    @Test
    fun `suggestion over 2000 chars is rejected at the VM level`() = runBlocking {
        val sink = FakeSuggestionSink()
        val vm = vmFor(sink)
        val longText = "x".repeat(2001)
        vm.updateSuggestionDraft(longText)
        vm.submitSuggestion()

        assertTrue(vm.state.value.suggestionError != null)
        assertTrue(sink.submitted.isEmpty())
        // Draft non svuotato (la correzione spetta a chi ha scritto troppo)
        assertEquals(longText, vm.state.value.suggestionDraft)
    }

    @Test
    fun `valid suggestion calls the injected sink and clears the draft`() = runBlocking {
        val sink = FakeSuggestionSink()
        val vm = vmFor(sink)
        vm.updateSuggestionDraft("Aggiungi equalizer")
        vm.submitSuggestion()

        assertEquals(listOf("uid-1" to "Aggiungi equalizer"), sink.submitted)
        assertEquals("", vm.state.value.suggestionDraft)
        assertTrue(vm.state.value.suggestionSent)
        assertTrue(vm.state.value.suggestionError == null)
    }

    @Test
    fun `submitting while sink fails surfaces the error and keeps the draft`() = runBlocking {
        val sink = FakeSuggestionSink().apply { forceFailure = true }
        val vm = vmFor(sink)
        vm.updateSuggestionDraft("prova")
        vm.submitSuggestion()

        assertEquals("prova", vm.state.value.suggestionDraft)
        assertTrue(vm.state.value.suggestionError != null)
        assertFalse(vm.state.value.suggestionSent)
    }

    @Test
    fun `suggestion exactly 2000 chars is accepted`() = runBlocking {
        val sink = FakeSuggestionSink()
        val vm = vmFor(sink)
        val text = "x".repeat(2000)
        vm.updateSuggestionDraft(text)
        vm.submitSuggestion()

        assertEquals(listOf("uid-1" to text), sink.submitted)
        assertTrue(vm.state.value.suggestionSent)
    }

    @Test
    fun `avatar initials resolve from the user name via AvatarResolver`() {
        val vm = vmFor()
        assertEquals("ER", AvatarResolver.initials(vm.userName, vm.userEmail))
    }

    @Test
    fun `uploading a valid avatar updates the url and clears the pending flag`() = runBlocking {
        val store = FakeAvatarStore()
        val vm = vmForAvatar(store, initialAvatarUrl = null)
        vm.uploadAvatar(byteArrayOf(1, 2, 3))

        assertEquals("https://cdn.example/avatars/uid-1.jpg", vm.state.value.avatarUrl)
        assertEquals(1, store.uploads.size)
        assertFalse(vm.state.value.avatarPickPending)
        assertFalse(vm.state.value.avatarUploading)
        assertTrue(vm.state.value.avatarError == null)
    }

    @Test
    fun `a failed upload keeps the previous avatar url and surfaces the error`() = runBlocking {
        val store = FakeAvatarStore().apply { failUpload = true }
        val vm = vmForAvatar(store, initialAvatarUrl = "https://cdn.example/old.jpg")
        vm.uploadAvatar(byteArrayOf(1))

        // keep previous avatar on failure
        assertEquals("https://cdn.example/old.jpg", vm.state.value.avatarUrl)
        assertTrue(vm.state.value.avatarError != null)
        assertFalse(vm.state.value.avatarUploading)
    }

    @Test
    fun `removing the avatar clears the url`() = runBlocking {
        val store = FakeAvatarStore()
        val vm = vmForAvatar(store, initialAvatarUrl = "https://cdn.example/old.jpg")
        vm.removeAvatar()

        assertEquals(null, vm.state.value.avatarUrl)
        assertEquals(listOf("uid-1"), store.removes)
        assertTrue(vm.state.value.avatarError == null)
    }

    @Test
    fun `a failed remove keeps the previous avatar url`() = runBlocking {
        val store = FakeAvatarStore().apply { failRemove = true }
        val vm = vmForAvatar(store, initialAvatarUrl = "https://cdn.example/old.jpg")
        vm.removeAvatar()

        assertEquals("https://cdn.example/old.jpg", vm.state.value.avatarUrl)
        assertTrue(vm.state.value.avatarError != null)
    }

    @Test
    fun `uploading with no uid is rejected without touching the store`() = runBlocking {
        val store = FakeAvatarStore()
        val vm = vmForAvatar(store, uid = "  ")
        vm.uploadAvatar(byteArrayOf(1))

        assertEquals(0, store.uploads.size)
        assertTrue(vm.state.value.avatarError != null)
    }

    @Test
    fun `refreshing the avatar loads the stored url back in`() = runBlocking {
        val store = FakeAvatarStore().apply { storedUrl = "https://cdn.example/persisted.jpg" }
        val vm = vmForAvatar(store, initialAvatarUrl = null)
        vm.refreshAvatar()

        assertEquals("https://cdn.example/persisted.jpg", vm.state.value.avatarUrl)
    }
}
