package com.muse.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarResolverTest {

    @Test
    fun `null name and email gives question mark`() {
        assertEquals("?", AvatarResolver.initials(null, null))
    }

    @Test
    fun `name with two words gives two initials`() {
        assertEquals("ER", AvatarResolver.initials("Emanuele Rossi", null))
    }

    @Test
    fun `single word name gives one initial`() {
        assertEquals("E", AvatarResolver.initials("Emanuele", null))
    }

    @Test
    fun `falls back to email local part first letter when name is blank`() {
        assertEquals("A", AvatarResolver.initials("   ", "a@example.com"))
    }

    @Test
    fun `email with no name and no local part gives question mark`() {
        assertEquals("?", AvatarResolver.initials(null, "@example.com"))
    }

    @Test
    fun `colorFor is stable for the same seed`() {
        assertEquals(
            AvatarResolver.colorFor("a@example.com"),
            AvatarResolver.colorFor("a@example.com")
        )
    }

    @Test
    fun `colorFor differs across two distinct seeds (spot check)`() {
        // Spot-check: two seeds very likely to land on different palette slots.
        assertNotEquals(
            AvatarResolver.colorFor("a@example.com"),
            AvatarResolver.colorFor("b@other.com")
        )
    }

    @Test
    fun `colorFor always returns a palette entry`() {
        val c = AvatarResolver.colorFor("whatever")
        assertTrue(AvatarResolver.PALETTE.contains(c))
    }
}
