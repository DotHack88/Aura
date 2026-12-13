package com.muse.app.ui.settings

/**
 * Risolve l'avatar "iniziali su sfondo colorato" in modo puro (nessun I/O),
 * con la medesima semantica del mirror web `web/src/lib/avatar.ts`:
 * - [initials] -> 1-2 lettere iniziali maiuscole, o "?" se non c'è nulla.
 * - [colorFor] -> colore stabile della palette a partire da un seed (es. uid/email).
 *
 * La palette è fissa (non randomizzata per chiamata): stesso seed -> sempre
 * stesso colore, su entrambe le piattaforme.
 */
object AvatarResolver {

    /** Palette fissa di 8 colori accessibili (ARGB, testo bianco sopra). */
    val PALETTE: Array<Long> = arrayOf(
        0xFF5C6BC0L, // indaco
        0xFF26A69AL, // teal
        0xFFEF5350L, // rosso
        0xFFAB47BCL, // viola
        0xFF42A5F5L, // azzurro
        0xFFFF7043L, // arancio
        0xFF66BB6AL, // verde
        0xFF8D6E63L  // marrone
    )

    /**
     * 1-2 iniziali maiuscole: prime 1-2 parole di [name]; se assente/vuota,
     * prima lettera di [email] (prima di `@`); altrimenti "?"
     */
    fun initials(name: String?, email: String?): String {
        val trimmedName = name?.trim().orEmpty()
        if (trimmedName.isNotEmpty()) {
            val words = trimmedName.split(' ').filter { it.isNotEmpty() }
            val letters = words.take(2).map { it.first().uppercaseChar() }
            if (letters.isNotEmpty()) return letters.joinToString("")
        }
        val local = email?.trim()?.substringBefore('@')?.trim().orEmpty()
        return local.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }

    /** Colore della palette (ARGB) stabile per [seed]; stesso seed -> stesso colore. */
    fun colorFor(seed: String): Long =
        PALETTE[(seed.hashCode() and Int.MAX_VALUE) % PALETTE.size]
}
