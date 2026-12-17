package com.muse.app.ui.profile

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test TDD (Task 9) di [ProfileViewModel].
 *
 * Fake a mano di [ProfileAuthPort] (niente mock), pure-JVM con scope
 * Unconfined per testare il flusso di stato senza coroutines-test.
 */
class ProfileViewModelTest {

    class FakeAuthPort : ProfileAuthPort {
        val logins = mutableListOf<Pair<String, String>>()
        val registers = mutableListOf<Pair<String, String>>()
        val resets = mutableListOf<String>()
        var failNext: Boolean = false

        override suspend fun signInWithEmail(email: String, password: String): Result<String> {
            logins.add(email to password)
            if (failNext) return Result.failure(IllegalStateException("auth down"))
            return Result.success("uid-$email")
        }

        override suspend fun registerWithEmail(email: String, password: String): Result<String> {
            registers.add(email to password)
            if (failNext) return Result.failure(IllegalStateException("auth down"))
            return Result.success("uid-$email")
        }

        override suspend fun sendPasswordReset(email: String): Result<Unit> {
            resets.add(email)
            if (failNext) return Result.failure(IllegalStateException("auth down"))
            return Result.success(Unit)
        }
    }

    private fun vm(port: FakeAuthPort = FakeAuthPort()) =
        ProfileViewModel(port, CoroutineScope(Dispatchers.Unconfined))

    @Test
    fun `email login with valid credentials signs in with the uid`() = runBlocking {
        val port = FakeAuthPort()
        val vm = vm(port)

        vm.emailLogin("a@b.com", "secret1")

        val s = vm.state.value
        assertEquals(listOf("a@b.com" to "secret1"), port.logins)
        assertTrue(s.isSignedIn)
        assertEquals("uid-a@b.com", s.signedInUid)
        assertNull(s.error)
        assertFalse(s.isBusy)
    }

    @Test
    fun `email login rejects a short password without calling the port`() = runBlocking {
        val port = FakeAuthPort()
        val vm = vm(port)

        vm.emailLogin("a@b.com", "12345")

        assertTrue(port.logins.isEmpty())
        assertEquals("La password deve avere almeno 6 caratteri.", vm.state.value.error)
        assertFalse(vm.state.value.isSignedIn)
    }

    @Test
    fun `email login rejects a malformed email without calling the port`() = runBlocking {
        val port = FakeAuthPort()
        val vm = vm(port)

        vm.emailLogin("not-an-email", "secret1")

        assertTrue(port.logins.isEmpty())
        assertEquals("Indirizzo email non valido.", vm.state.value.error)
    }

    @Test
    fun `email login surfaces a generic Italian error when the port fails`() = runBlocking {
        val port = FakeAuthPort().apply { failNext = true }
        val vm = vm(port)

        vm.emailLogin("a@b.com", "secret1")

        assertEquals(listOf("a@b.com" to "secret1"), port.logins)
        assertEquals(ProfileViewModel.GENERIC_AUTH_ERROR, vm.state.value.error)
        assertFalse(vm.state.value.isSignedIn)
    }

    @Test
    fun `email register with valid credentials signs in with the uid`() = runBlocking {
        val port = FakeAuthPort()
        val vm = vm(port)

        vm.emailRegister("n@b.com", "secret1")

        assertEquals(listOf("n@b.com" to "secret1"), port.registers)
        assertTrue(vm.state.value.isSignedIn)
        assertEquals("uid-n@b.com", vm.state.value.signedInUid)
    }

    @Test
    fun `email register surfaces a generic error when the port fails`() = runBlocking {
        val port = FakeAuthPort().apply { failNext = true }
        val vm = vm(port)

        vm.emailRegister("n@b.com", "secret1")

        assertEquals(ProfileViewModel.GENERIC_REGISTER_ERROR, vm.state.value.error)
        assertFalse(vm.state.value.isSignedIn)
    }

    @Test
    fun `forgot password validates the email before calling the port`() = runBlocking {
        val port = FakeAuthPort()
        val vm = vm(port)

        vm.forgotPassword("bad")

        assertTrue(port.resets.isEmpty())
        assertEquals("Indirizzo email non valido.", vm.state.value.error)
        assertFalse(vm.state.value.isResetSent)
    }

    @Test
    fun `forgot password flags isResetSent on success`() = runBlocking {
        val port = FakeAuthPort()
        val vm = vm(port)

        vm.forgotPassword("a@b.com")

        assertEquals(listOf("a@b.com"), port.resets)
        assertTrue(vm.state.value.isResetSent)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `forgot password surfaces a generic error when the port fails`() = runBlocking {
        val port = FakeAuthPort().apply { failNext = true }
        val vm = vm(port)

        vm.forgotPassword("a@b.com")

        assertEquals(ProfileViewModel.GENERIC_RESET_ERROR, vm.state.value.error)
        assertFalse(vm.state.value.isResetSent)
    }

    @Test
    fun `validateCredentials returns null for valid input`() {
        assertNull(ProfileViewModel.validateCredentials("a@b.com", "secret1"))
    }

    @Test
    fun `reset clears stale sign-in and reset-sent flags`() = runBlocking {
        val port = FakeAuthPort()
        val vm = vm(port)

        // Stato "sporco" dopo un login/ripristino riuscito
        vm.emailLogin("a@b.com", "secret1")
        vm.forgotPassword("a@b.com")
        val before = vm.state.value
        assertTrue(before.isSignedIn)
        assertTrue(before.isResetSent)

        vm.reset()

        val s = vm.state.value
        assertFalse(s.isSignedIn)
        assertNull(s.signedInUid)
        assertFalse(s.isResetSent)
        assertNull(s.error)
        assertFalse(s.isBusy)
    }
}
