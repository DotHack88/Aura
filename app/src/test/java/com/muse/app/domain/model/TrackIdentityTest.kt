package com.muse.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Identità di un brano: due righe sono lo stesso brano solo se lo stesso video ID.
 * Versioni diverse (live, rimasterizzazioni, upload diversi) hanno ID diversi e
 * NON devono essere segnalate come "in riproduzione" quando ne suona un'altra.
 */
class TrackIdentityTest {

    private fun track(id: String, title: String, artist: String) =
        Track(id = id, title = title, artist = artist, thumbnailUrl = "", durationMs = 0L)

    @Test
    fun `stesso ID è lo stesso brano`() {
        val playing = track("abc123", "Fix You", "Coldplay")
        assertTrue(playing.isSameTrack(track("abc123", "Fix You", "Coldplay")))
    }

    @Test
    fun `ID diversi con stesso titolo e artista sono brani diversi`() {
        val playing = track("abc123", "Fix You", "Coldplay")
        val altraVersione = track("def456", "Fix You", "Coldplay")
        assertFalse(playing.isSameTrack(altraVersione))
    }

    @Test
    fun `stesso titolo ma artisti diversi sono brani diversi`() {
        val playing = track("abc123", "Fix you (1393)", "Skinny Brown")
        val altraVersione = track("def456", "Fix you (1393)", "Altra Band")
        assertFalse(playing.isSameTrack(altraVersione))
    }

    @Test
    fun `ID vuoto non corrisponde a nulla`() {
        val senzaId = track("", "Fix You", "Coldplay")
        assertFalse(senzaId.isSameTrack(senzaId))
        assertFalse(track("abc123", "Fix You", "Coldplay").isSameTrack(senzaId))
    }

    @Test
    fun `stream radio con URL come ID corrisponde solo a sé stessa`() {
        val radio = track("https://stream.radio.it/live", "Radio Deejay", "Radio")
        assertTrue(radio.isSameTrack(track("https://stream.radio.it/live", "Radio Deejay", "Radio")))
        assertFalse(radio.isSameTrack(track("abc123", "Fix You", "Coldplay")))
    }
}
