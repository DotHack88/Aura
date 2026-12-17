package com.muse.app.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class ProfileHelpersTest {

    @Test
    fun `local part of email becomes capitalized display name`() {
        assertEquals("Emanuele", ProfileHelpers.displayNameFromEmail("emanuele@muse.app"))
    }

    @Test
    fun `dot separated local part keeps only first character capitalized`() {
        assertEquals("First.last", ProfileHelpers.displayNameFromEmail("first.last@muse.app"))
    }

    @Test
    fun `string without at sign is capitalized as is`() {
        assertEquals("Abc", ProfileHelpers.displayNameFromEmail("abc"))
    }

    @Test
    fun `null email falls back to generic user`() {
        assertEquals("Utente Muse", ProfileHelpers.displayNameFromEmail(null))
    }

    @Test
    fun `empty email falls back to generic user`() {
        assertEquals("Utente Muse", ProfileHelpers.displayNameFromEmail(""))
    }

    @Test
    fun `email with empty local part falls back to generic user`() {
        assertEquals("Utente Muse", ProfileHelpers.displayNameFromEmail("@muse.app"))
    }

    @Test
    fun `sync time is formatted as HH MM in the given zone`() {
        assertEquals("09:41", ProfileHelpers.formatSyncTime(34_860_000L, TimeZone.getTimeZone("UTC")))
    }

    @Test
    fun `epoch zero formats as midnight`() {
        assertEquals("00:00", ProfileHelpers.formatSyncTime(0L, TimeZone.getTimeZone("UTC")))
    }
}
