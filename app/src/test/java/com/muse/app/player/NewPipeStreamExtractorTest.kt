package com.muse.app.player

import com.muse.app.player.NewPipeStreamExtractor.AudioStreamCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Test della logica di selezione audio cap-aware (Task 2).
 *
 * I helper [NewPipeStreamExtractor.pickAudioStreamUrl] e
 * [NewPipeStreamExtractor.audioCacheKey] sono puri (nessuna dipendenza da NewPipe
 * né da coroutine), quindi testabili in JVM senza fakes di AudioStream.
 */
class NewPipeStreamExtractorTest {

    private fun p(bitrate: Int, url: String) = AudioStreamCandidate(bitrate, url, progressive = true)
    private fun h(bitrate: Int, url: String) = AudioStreamCandidate(bitrate, url, progressive = false)

    @Test
    fun `no cap picks highest progressive`() {
        val streams = listOf(p(32_000, "url-32k"), p(128_000, "url-128k"), p(192_000, "url-192k"))
        val result = NewPipeStreamExtractor.pickAudioStreamUrl(streams, null, null)
        assertEquals("url-192k", result)
    }

    @Test
    fun `cap 128_000 picks highest progressive at or below cap`() {
        val streams = listOf(p(64_000, "url-64k"), p(128_000, "url-128k"), p(192_000, "url-192k"))
        val result = NewPipeStreamExtractor.pickAudioStreamUrl(streams, 128_000, null)
        assertEquals("url-128k", result)
    }

    @Test
    fun `cap 64_000 with all-too-big progresses falls back to lowest progressive not HLS`() {
        val streams = listOf(p(96_000, "url-96k"), p(128_000, "url-128k"), p(192_000, "url-192k"))
        val result = NewPipeStreamExtractor.pickAudioStreamUrl(streams, 64_000, "https://hls.example.com/stream.m3u8")
        assertEquals("url-96k", result)
    }

    @Test
    fun `no progressive available returns HLS`() {
        val streams = listOf(h(96_000, "url-96k-hls-seg"))
        val result = NewPipeStreamExtractor.pickAudioStreamUrl(streams, null, "https://hls.example.com/stream.m3u8")
        assertEquals("https://hls.example.com/stream.m3u8", result)
    }

    @Test
    fun `empty candidates with null HLS returns null`() {
        val result = NewPipeStreamExtractor.pickAudioStreamUrl(emptyList(), null, null)
        assertNull(result)
    }

    @Test
    fun `stream with empty url is ignored in selection`() {
        val streams = listOf(p(192_000, ""), p(128_000, "url-128k"))
        val result = NewPipeStreamExtractor.pickAudioStreamUrl(streams, null, null)
        assertEquals("url-128k", result)
    }

    @Test
    fun `cache key encodes cap so different caps yield distinct keys`() {
        assertEquals("video123:0", NewPipeStreamExtractor.audioCacheKey("video123", null))
        assertEquals("video123:128000", NewPipeStreamExtractor.audioCacheKey("video123", 128_000))
        // Chiave distinta tra cap assente e cap presente
        val withoutCap = NewPipeStreamExtractor.audioCacheKey("video123", null)
        val withCap = NewPipeStreamExtractor.audioCacheKey("video123", 128_000)
        org.junit.Assert.assertNotEquals(withoutCap, withCap)
    }
}
