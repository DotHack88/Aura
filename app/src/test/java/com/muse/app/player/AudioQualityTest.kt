package com.muse.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioQualityTest {

    @Test
    fun `max quality has no cap on any network`() {
        assertNull(resolveCap(AudioQuality.MAX, isWifi = true))
        assertNull(resolveCap(AudioQuality.MAX, isWifi = false))
    }

    @Test
    fun `automatic on wifi means no cap`() =
        assertNull(resolveCap(AudioQuality.AUTOMATIC, isWifi = true))

    @Test
    fun `automatic on data falls back to medium cap`() =
        assertEquals(128_000, resolveCap(AudioQuality.AUTOMATIC, isWifi = false))

    @Test
    fun `explicit tiers apply their caps regardless of network`() {
        assertEquals(64_000, resolveCap(AudioQuality.LOW, isWifi = true))
        assertEquals(64_000, resolveCap(AudioQuality.LOW, isWifi = false))
        assertEquals(128_000, resolveCap(AudioQuality.MEDIUM, isWifi = true))
        assertEquals(128_000, resolveCap(AudioQuality.MEDIUM, isWifi = false))
        assertEquals(192_000, resolveCap(AudioQuality.HIGH, isWifi = true))
        assertEquals(192_000, resolveCap(AudioQuality.HIGH, isWifi = false))
    }

    @Test
    fun `fromKey maps every known key`() {
        assertEquals(AudioQuality.AUTOMATIC, AudioQuality.fromKey("automatic"))
        assertEquals(AudioQuality.LOW, AudioQuality.fromKey("low"))
        assertEquals(AudioQuality.MEDIUM, AudioQuality.fromKey("medium"))
        assertEquals(AudioQuality.HIGH, AudioQuality.fromKey("high"))
        assertEquals(AudioQuality.MAX, AudioQuality.fromKey("max"))
    }

    @Test
    fun `fromKey falls back to automatic on unknown keys`() {
        assertEquals(AudioQuality.AUTOMATIC, AudioQuality.fromKey("bogus"))
        assertEquals(AudioQuality.AUTOMATIC, AudioQuality.fromKey(""))
    }

    @Test
    fun `every tier exposes its lowercase key`() {
        AudioQuality.entries.forEach { assertEquals(it.name.lowercase(), it.key) }
    }
}
