package com.muse.app.data.remote

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test TDD (Task 8) di [SuggestionRepository].
 *
 * Fake a mano del port [SuggestionDocs] (niente mock): il repository non tocca
 * Firebase, è testabile su JVM e la sua responsabilità è validazione degli
 * input + orchestrazione della scrittura.
 */
class SuggestionRepositoryTest {

    class FakeDocs : SuggestionDocs {
        val written = mutableListOf<Pair<String, String>>()
        var failWrite: Boolean = false

        override suspend fun addSuggestion(uid: String, text: String) {
            if (failWrite) throw IllegalStateException("firestore down")
            written.add(uid to text)
        }
    }

    private fun repo(docs: FakeDocs = FakeDocs()) = SuggestionRepository(docs)

    @Test
    fun `add with a valid text and uid writes the doc and succeeds`() = runBlocking {
        val docs = FakeDocs()
        val res = repo(docs).add("Migliorare i buffer", "uid-1")

        assertTrue(res.isSuccess)
        assertEquals(listOf("uid-1" to "Migliorare i buffer"), docs.written)
    }

    @Test
    fun `add with text over 2000 chars fails without writing`() = runBlocking {
        val docs = FakeDocs()
        val res = repo(docs).add("x".repeat(2001), "uid-1")

        assertTrue(res.isFailure)
        assertTrue(docs.written.isEmpty())
    }

    @Test
    fun `add with exactly 2000 chars succeeds`() = runBlocking {
        val docs = FakeDocs()
        val res = repo(docs).add("x".repeat(2000), "uid-1")

        assertTrue(res.isSuccess)
        assertEquals(1, docs.written.size)
    }

    @Test
    fun `add with a blank uid fails without writing`() = runBlocking {
        val docs = FakeDocs()
        val res = repo(docs).add("ciao", "   ")

        assertTrue(res.isFailure)
        assertTrue(docs.written.isEmpty())
    }

    @Test
    fun `add with empty text fails without writing`() = runBlocking {
        val docs = FakeDocs()
        val res = repo(docs).add("", "uid-1")

        assertTrue(res.isFailure)
        assertTrue(docs.written.isEmpty())
    }

    @Test
    fun `add propagates the transport failure`() = runBlocking {
        val docs = FakeDocs().apply { failWrite = true }
        val res = repo(docs).add("ciao", "uid-1")

        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun `add trims whitespace before validating and writing, matching the web mirror`() = runBlocking {
        val docs = FakeDocs()
        val res = repo(docs).add("  ciao  ", "uid-1")

        assertTrue(res.isSuccess)
        assertEquals(listOf("uid-1" to "ciao"), docs.written)
    }
}
