package com.muse.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleSignHelperTest {
    @Test
    fun `formats zero and missing duration as 0-00`() =
        assertEquals("0:00", GoogleSignHelper.formatDurationText(0))

    @Test
    fun `formats seconds-only tracks`() =
        assertEquals("0:45", GoogleSignHelper.formatDurationText(45_000))

    @Test
    fun `formats hours tracks with h-m-s style`() =
        assertEquals("1:01:01", GoogleSignHelper.formatDurationText(3_661_000))

    @Test
    fun `formats plain minutes`() =
        assertEquals("5:30", GoogleSignHelper.formatDurationText(330_000))

    @Test
    fun `no error when user cancels picker`() =
        assertNull(GoogleSignHelper.resultMessage(GoogleSignHelper.RESULT_CANCELED, hasAccount = false))

    @Test
    fun `no error when account is returned`() =
        assertNull(GoogleSignHelper.resultMessage(resultCode = 1, hasAccount = true))

    @Test
    fun `error message on non-cancel failure`() =
        assertNotNull(GoogleSignHelper.resultMessage(resultCode = 1, hasAccount = false))
}

