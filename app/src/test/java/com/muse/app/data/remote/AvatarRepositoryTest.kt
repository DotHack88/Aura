package com.muse.app.data.remote

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test TDD (Task 6) della [AvatarRepository].
 *
 * Fakes a mano per i due port (niente mock): il repository non tocca Firebase,
 * è testabile su JVM e la sua responsabilità è l'orchestrazione
 * storage→docs + validazione degli input, non il transport.
 */
class AvatarRepositoryTest {

    class FakeStorage : AvatarStorage {
        val uploaded = mutableListOf<Pair<String, ByteArray>>()
        val deleted = mutableListOf<String>()
        var failUpload: Boolean = false

        override suspend fun uploadJpeg(uid: String, jpegBytes: ByteArray): String {
            if (failUpload) throw IllegalStateException("storage down")
            uploaded.add(uid to jpegBytes)
            return "https://cdn.example/avatars/$uid.jpg"
        }

        override suspend fun deleteAvatar(uid: String) {
            deleted.add(uid)
        }
    }

    class FakeDocs : AvatarDocs {
        val urls = mutableMapOf<String, String>()
        override suspend fun setAvatarUrl(uid: String, avatarUrl: String) {
            urls[uid] = avatarUrl
        }

        override suspend fun getAvatarUrl(uid: String): String? = urls[uid]
    }

    private fun repo(storage: AvatarStorage = FakeStorage(), docs: AvatarDocs = FakeDocs()) =
        AvatarRepository(storage, docs)

    @Test
    fun `upload writes the storage object then the Firestore doc and returns the url`() = runBlocking {
        val storage = FakeStorage()
        val docs = FakeDocs()
        val r = repo(storage, docs)

        val res = r.uploadAvatar("uid-1", byteArrayOf(1, 2, 3))

        assertTrue(res.isSuccess)
        assertEquals("https://cdn.example/avatars/uid-1.jpg", res.getOrNull())
        assertEquals(1, storage.uploaded.size)
        assertEquals("uid-1", storage.uploaded[0].first)
        assertEquals("https://cdn.example/avatars/uid-1.jpg", docs.urls["uid-1"])
    }

    @Test
    fun `empty uid fails without touching storage or docs`() = runBlocking {
        val storage = FakeStorage()
        val docs = FakeDocs()
        val r = repo(storage, docs)

        val res = r.uploadAvatar("  ", byteArrayOf(1))

        assertTrue(res.isFailure)
        assertTrue(storage.uploaded.isEmpty())
        assertTrue(docs.urls.isEmpty())
    }

    @Test
    fun `empty bytes fail without touching storage or docs`() = runBlocking {
        val storage = FakeStorage()
        val docs = FakeDocs()
        val r = repo(storage, docs)

        val res = r.uploadAvatar("uid-1", ByteArray(0))

        assertTrue(res.isFailure)
        assertTrue(storage.uploaded.isEmpty())
        assertTrue(docs.urls.isEmpty())
    }

    @Test
    fun `storage failure propagates and the doc is left untouched`() = runBlocking {
        val storage = FakeStorage().apply { failUpload = true }
        val docs = FakeDocs()
        val r = repo(storage, docs)

        val res = r.uploadAvatar("uid-1", byteArrayOf(1))

        assertTrue(res.isFailure)
        assertTrue(docs.urls.isEmpty())
    }

    @Test
    fun `remove deletes the object and clears the doc url`() = runBlocking {
        val storage = FakeStorage()
        val docs = FakeDocs()
        val r = repo(storage, docs)

        val res = r.removeAvatar("uid-1")

        assertTrue(res.isSuccess)
        assertEquals(listOf("uid-1"), storage.deleted)
        assertEquals("", docs.urls["uid-1"])
    }

    @Test
    fun `remove with blank uid fails without touching storage`() = runBlocking {
        val storage = FakeStorage()
        val r = repo(storage)

        assertTrue(r.removeAvatar("").isFailure)
        assertTrue(storage.deleted.isEmpty())
    }

    @Test
    fun `loadAvatar returns the stored url and null when absent`() = runBlocking {
        val docs = FakeDocs()
        val r = repo(docs = docs)

        // assente -> null
        assertEquals(null, r.loadAvatar("uid-9").getOrNull())

        docs.urls["uid-1"] = "https://cdn.example/avatars/uid-1.jpg"
        assertEquals("https://cdn.example/avatars/uid-1.jpg", r.loadAvatar("uid-1").getOrNull())
    }

    @Test
    fun `loadAvatar with blank uid fails`() = runBlocking {
        val r = repo()
        assertTrue(r.loadAvatar("  ").isFailure)
    }
}
