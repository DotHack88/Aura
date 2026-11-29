package com.muse.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.muse.app.MuseApplication

/**
 * Riceve i comandi Play/Pausa, Precedente e Successivo dai pulsanti del widget
 * e li inoltra a PlayerManager (stesso processo della riproduzione).
 */
class AuraWidgetControlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? MuseApplication ?: return
        val pm = runCatching { app.playerManager }.getOrNull() ?: return

        when (intent.action) {
            ACTION_PLAY_PAUSE -> pm.resumeLastSession()
            // Da idle anche prev/next "riaccendono" la sessione salvata
            // (PlayerManager.resumeLastSession): stesso comportamento del
            // widget di Spotify. Con sessione attiva restano i comandi
            // standard del player.
            ACTION_NEXT -> if (pm.playerState.value.currentTrack != null) pm.next() else pm.resumeLastSession()
            ACTION_PREV -> if (pm.playerState.value.currentTrack != null) pm.previous() else pm.resumeLastSession()
            else -> Log.w("AuraWidget", "Azione sconosciuta: ${intent.action}")
        }
        // L'aggiornamento visuale del widget arriva automaticamente dal
        // flusso playerState di PlayerManager (WidgetSync.onStateChanged).
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.muse.app.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.muse.app.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.muse.app.widget.ACTION_PREV"
    }
}
