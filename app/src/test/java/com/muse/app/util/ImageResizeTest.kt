package com.muse.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Test del helper puro [ImageResize.targetSize] (Task 6): calcola le
 * dimensioni target mantenendo l'aspect ratio con il lato lungo ≤ [maxSide],
 * e mai sotto 1×1. Le ops Bitmap vere (decode + compress JPEG) richiedono
 * Android e restano instrumented; qui si fissa solo la matematica.
 */
class ImageResizeTest {

    @Test
    fun `a square source is clamped to the max side`() {
        val (w, h) = ImageResize.targetSize(1000, 1000, 512)
        assertEquals(512, w)
        assertEquals(512, h)
    }

    @Test
    fun `a wide source scales the long side down to max`() {
        val (w, h) = ImageResize.targetSize(2000, 1000, 512)
        assertEquals(512, w)
        // alto = 1000 * 512/2000 = 256
        assertEquals(256, h)
    }

    @Test
    fun `a tall source scales the long side down to max`() {
        val (w, h) = ImageResize.targetSize(500, 2000, 512)
        assertEquals(128, w)
        assertEquals(512, h)
    }

    @Test
    fun `a small source is returned unchanged`() {
        val (w, h) = ImageResize.targetSize(300, 200, 512)
        assertEquals(300, w)
        assertEquals(200, h)
    }

    @Test
    fun `zero or negative input falls back to max side without crashing`() {
        val (w, h) = ImageResize.targetSize(0, 0, 512)
        assertEquals(512, w)
        assertEquals(512, h)
    }
}
