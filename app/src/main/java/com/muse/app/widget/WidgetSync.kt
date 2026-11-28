package com.muse.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.muse.app.MainActivity
import com.muse.app.R
import com.muse.app.domain.model.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Provider dei widget Aura in due dimensioni:
 *  - 4x1  → [@xml/aura_widget_info]        (layout [R.layout.widget_music])
 *  - 4x2  → [@xml/aura_widget_info_large]  (layout [R.layout.widget_music_large])
 *
 * I due info XML dichiarano i rispettivi provider ([AuraWidgetProvider],
 * [AuraWidgetProviderLarge]); il layout esatto di ogni istanza è determinato
 * dalla larghezza del `WidgetInfo` associato (vedi [WidgetSync.layoutForWidget]).
 */

/**
 * Ponte tra il player (in-process) e i widget della home screen.
 *
 * - [onStateChanged] è chiamato da [com.muse.app.player.PlayerManager] a ogni
 *   variazione rilevante (brano, play/pausa, caricamento). Persiste uno snello
 *   snapshot in [android.content.SharedPreferences] e aggiorna subito i RemoteViews.
 * - I pulsanti (Play/Pausa, Precedente, Successivo) agiscono sul player tramite
 *   [AuraWidgetControlReceiver] che inoltra le azioni a [PlayerManager].
 */
object WidgetSync {

    private const val PREFS = "aura_widget_state"
    private const val KEY_SIG = "widget_signature"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_THUMB = "thumbnail_url"
    private const val KEY_IS_PLAYING = "is_playing"

    /** Soglia (in dp) per distinguere il widget 4x2 da quello 4x1. */
    private const val LARGE_MIN_WIDTH_DP = 240f

    /** Da chiamare a ogni variazione dello stato del player (throttled internamente). */
    fun onStateChanged(appContext: Context, state: PlayerState) {
        val context = appContext.applicationContext
        val track = state.currentTrack

        // Firma: aggiorna solo quando cambia qualcosa di rilevante, non a
        // ogni tick del progresso (che viene aggiornato ~1/secondo).
        val signature = "${track?.id}|${state.isPlaying}|${state.isLoading}"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_SIG, null) == signature) return

        val thumbUrl = track?.thumbnailUrl?.takeIf { it.isNotEmpty() }
        prefs.edit()
            .putString(KEY_SIG, signature)
            .putString(KEY_TITLE, track?.title)
            .putString(KEY_ARTIST, track?.artist)
            .putString(KEY_THUMB, thumbUrl)
            .putBoolean(KEY_IS_PLAYING, state.isPlaying)
            .apply()

        refreshWidgets(context)
    }

    /** Ricostruisce e pubblica i RemoteViews di ogni widget Aura installato. */
    fun refreshWidgets(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager
            .getAppWidgetIds(ComponentName(appContext, AuraWidgetProvider::class.java)) +
            manager.getAppWidgetIds(ComponentName(appContext, AuraWidgetProviderLarge::class.java))
        if (ids.isEmpty()) return

        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val hasTrack = !prefs.getString(KEY_TITLE, null).isNullOrEmpty()
        val title = prefs.getString(KEY_TITLE, null)
            ?: appContext.getString(R.string.widget_no_track)
        val artist = prefs.getString(KEY_ARTIST, null) ?: ""
        val thumbUrl = prefs.getString(KEY_THUMB, null)
        val isPlaying = hasTrack && prefs.getBoolean(KEY_IS_PLAYING, false)

        for (id in ids) {
            val layout = layoutForWidget(appContext, manager, id)
            val views = buildViews(appContext, layout, title, artist, isPlaying, hasTrack)
            // Testo/pulsanti pubblicati subito (sincrono): il widget non deve
            // restare sull'anteprima di default in attesa della rete.
            manager.updateAppWidget(id, views)
            refreshThumbnail(appContext, views, thumbUrl, manager, id)
        }
    }

    /**
     * Scegli il layout corretto per l'istanza del widget in base alla sua
     * larghezza dichiarata dal launcher (in dp). Il 4x2 ha minWidth 250dp,
     * il 4x1 ha minWidth 180dp.
     */
    private fun layoutForWidget(context: Context, manager: AppWidgetManager, widgetId: Int): Int {
        val info = manager.getAppWidgetInfo(widgetId) ?: return R.layout.widget_music
        val dp = info.minWidth / context.resources.displayMetrics.density
        return if (dp >= LARGE_MIN_WIDTH_DP) R.layout.widget_music_large else R.layout.widget_music
    }

    /**
     * Costruisce i RemoteViews sul [layout] passato, popolando tutti i
     * `@+id/widget_*` condivisi dai due layout.
     */
    private fun buildViews(
        context: Context,
        layout: Int,
        title: String,
        artist: String,
        isPlaying: Boolean,
        hasTrack: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.widget_title, title)
            setTextViewText(R.id.widget_artist, artist)
            // Se non c'è un brano, il tasto play è disabilitato e mostra "play"
            // (che è lo stato corretto per far partire la riproduzione).
            setImageViewResource(
                R.id.widget_btn_play,
                if (isPlaying) R.drawable.widget_ctrl_pause else R.drawable.widget_ctrl_play
            )
            setViewVisibility(R.id.widget_thumb, if (hasTrack) android.view.View.VISIBLE else android.view.View.INVISIBLE)

            setOnClickPendingIntent(R.id.widget_btn_play, controlIntent(context, AuraWidgetControlReceiver.ACTION_PLAY_PAUSE))

            // Il 4x1 non ha il tasto "precedente": se presente (layout large), collegalo.
            R.id.widget_btn_prev.let {
                if (layout == R.layout.widget_music_large) {
                    setOnClickPendingIntent(it, controlIntent(context, AuraWidgetControlReceiver.ACTION_PREV))
                }
            }
            R.id.widget_btn_next.let {
                setOnClickPendingIntent(it, controlIntent(context, AuraWidgetControlReceiver.ACTION_NEXT))
            }

            val openApp = android.app.PendingIntent.getActivity(
                context,
                0,
                android.content.Intent(context, MainActivity::class.java).apply {
                    flags = android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            setOnClickPendingIntent(R.id.widget_thumb, openApp)
            setOnClickPendingIntent(R.id.widget_title, openApp)
        }
        return views
    }

    /**
     * Scarica la copertina in background via Coil e pubblica un **secondo**
     * aggiornamento con il bitmap (il testo è già stato pubblicato in modo
     * sincrono dal chiamante). La bitmap va copiata in forma mutable,
     * requisito di [RemoteViews.setImageViewBitmap].
     */
    private fun refreshThumbnail(
        context: Context,
        views: RemoteViews,
        thumbUrl: String?,
        manager: AppWidgetManager,
        widgetId: Int
    ) {
        if (thumbUrl.isNullOrEmpty()) return
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scope.launch {
            try {
                val request = ImageRequest.Builder(context)
                    .data(thumbUrl)
                    .size(320, 320)
                    .allowHardware(false)
                    .build()
                val result = Coil.imageLoader(context).execute(request)
                if (result is SuccessResult) {
                    val source = result.drawable
                    val bitmap = if (source is android.graphics.drawable.BitmapDrawable) {
                        source.bitmap
                    } else {
                        android.graphics.Bitmap.createBitmap(
                            source.intrinsicWidth.coerceAtLeast(1),
                            source.intrinsicHeight.coerceAtLeast(1),
                            android.graphics.Bitmap.Config.ARGB_8888
                        ).also { b ->
                            val canvas = android.graphics.Canvas(b)
                            source.setBounds(0, 0, canvas.width, canvas.height)
                            source.draw(canvas)
                        }
                    }
                    val mutable = if (bitmap.isMutable) {
                        bitmap
                    } else {
                        bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                    }
                    views.setImageViewBitmap(R.id.widget_thumb, mutable)
                    manager.updateAppWidget(widgetId, views)
                }
            } catch (_: Exception) {
                // Nessun thumbnail scaricabile: il widget mantiene il placeholder
                // di default già mostrato insieme al testo.
            }
        }
    }

    private fun controlIntent(context: Context, action: String): android.app.PendingIntent {
        val intent = android.content.Intent(context, AuraWidgetControlReceiver::class.java).setAction(action)
        return android.app.PendingIntent.getBroadcast(
            context,
            0,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
    }
}
