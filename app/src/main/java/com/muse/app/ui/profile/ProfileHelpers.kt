package com.muse.app.ui.profile

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Helper puri per la schermata Profilo (restyling "Account card", opzione 1).
 * Testati in [ProfileHelpersTest] — nessuna dipendenza da Compose/Firebase.
 */
object ProfileHelpers {

    private const val GENERIC_USER = "Utente Muse"

    /**
     * Nome visivo da email: parte prima di `@` con la prima lettera maiuscola
     * ("emanuele@muse.app" → "Emanuele"). Nessun `@` o parte locale vuota → [GENERIC_USER].
     */
    fun displayNameFromEmail(email: String?): String {
        val localPart = email?.substringBefore('@')
        if (localPart.isNullOrEmpty()) return GENERIC_USER
        return localPart.replaceFirstChar { it.uppercase() }
    }

    /**
     * Formatta [ms] in "HH:mm" nella [tz] data (default: zona sistema).
     * Usato per la cella "Sync HH:MM" della card account.
     */
    fun formatSyncTime(ms: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        fmt.timeZone = tz
        return fmt.format(Date(ms))
    }
}
