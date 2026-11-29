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
import com.muse.app.player.PlayerManager
import com.muse.app.player.QueueSnapshot
import com.muse.app.player.TrackLite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
 *   variazione rilevante (brano, play/pausa, caricamento, passi di progresso
 *   di [PROGRESS_STEP_MS]). Persiste uno snello snapshot in
 *   [android.content.SharedPreferences] e aggiorna subito i RemoteViews.
 * - Quando il processo riparte e non c'è ancora sessione attiva
 *   ([PlayerState.currentTrack] == null), il widget mostra l'ultima sessione
 *   salvata **in pausa** (come il widget di Spotify): il tasto play la
 *   riprende tramite [com.muse.app.player.PlayerManager.resumeLastSession].
 * - I pulsanti (Play/Pausa, Precedente, Successivo) agiscono sul player
 *   tramite [AuraWidgetControlReceiver] che inoltra le azioni a
 *   [com.muse.app.player.PlayerManager] — e da idle ripristinano la coda.
 */
object WidgetSync {

    private const val PREFS = "aura_widget_state"
    private const val KEY_SIG = "widget_signature"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_THUMB = "thumbnail_url"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_DURATION = "duration_ms"
    private const val KEY_PROGRESS = "progress_ms"

    /** Soglia (in dp) per distinguere il widget 4x2 da quello 4x1. */
    private const val LARGE_MIN_WIDTH_DP = 240f

    /** Granularità del progresso nel widget: refresh a ogni salto di 15 s. */
    const val PROGRESS_STEP_MS = 15_000L

    /** Copertine "up next" mostrate nella riga inferiore del widget 4x2. */
    private const val UPNEXT_COUNT = 5

    /** Id delle ImageView "up next" nel layout large (in ordine 0..4). */
    private val UPNEXT_IDS = listOf(
        R.id.widget_upnext_0, R.id.widget_upnext_1, R.id.widget_upnext_2,
        R.id.widget_upnext_3, R.id.widget_upnext_4
    )

    /** Da chiamare a ogni variazione rilevante dello stato del player (throttled internamente). */
    fun onStateChanged(appContext: Context, state: PlayerState) {
        val context = appContext.applicationContext
        val track = state.currentTrack
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        if (track == null) {
            // Stato iniziale (processo appena ripartito, player non ancora
            // ripristinato): non azzerare la sessione salvata. Se ne esiste
            // una, rimarcarla in pausa e rinfrescare i widget — il tasto
            // play la riprende via PlayerManager.resumeLastSession().
            // Firma "idle|hasSession": evita refresh continui quando solo
            // isLoading/pietre dello stato muteano mentre nessun brano è attivo.
            val hasSaved = !prefs.getString(KEY_TITLE, null).isNullOrEmpty()
            val idleSig = "idle|$hasSaved"
            if (prefs.getString(KEY_SIG, null) == idleSig) return
            if (hasSaved && prefs.getBoolean(KEY_IS_PLAYING, false)) {
                prefs.edit().putBoolean(KEY_IS_PLAYING, false).apply()
            }
            prefs.edit().putString(KEY_SIG, idleSig).apply()
            refreshWidgets(context)
            return
        }

        // Firma: aggiorna solo quando cambia qualcosa di rilevante. Il
        // progresso entra a scatti di [PROGRESS_STEP_MS], non a ogni tick.
        val progressBucket = state.positionMs / PROGRESS_STEP_MS
        val signature = "${track.id}|${state.isPlaying}|${state.isLoading}|$progressBucket"
        if (prefs.getString(KEY_SIG, null) == signature) return

        val thumbUrl = track.thumbnailUrl.takeIf { it.isNotEmpty() }
        prefs.edit()
            .putString(KEY_SIG, signature)
            .putString(KEY_TITLE, track.title)
            .putString(KEY_ARTIST, track.artist)
            .putString(KEY_THUMB, thumbUrl)
            .putBoolean(KEY_IS_PLAYING, state.isPlaying)
            .putLong(KEY_DURATION, state.durationMs)
            .putLong(KEY_PROGRESS, state.positionMs)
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
        // hasSession (non "hasTrack"): il widget mostra l'ultima sessione
        // salvata anche a player fermo; senza nessuna sessione mostra lo
        // stato idle con logo + suggerimento.
        val hasSession = !prefs.getString(KEY_TITLE, null).isNullOrEmpty()
        val title = if (hasSession) {
            prefs.getString(KEY_TITLE, null) ?: ""
        } else {
            appContext.getString(R.string.widget_idle_hint)
        }
        val artist = if (hasSession) prefs.getString(KEY_ARTIST, null) ?: "" else ""
        val thumbUrl = prefs.getString(KEY_THUMB, null)
        val isPlaying = hasSession && prefs.getBoolean(KEY_IS_PLAYING, false)
        val durationMs = prefs.getLong(KEY_DURATION, 0L)
        val progressMs = prefs.getLong(KEY_PROGRESS, 0L)

        // Riga "Up Next" (solo 4x2): i prossimi brani dalla coda salvata da
        // PlayerManager.saveQueueSnapshot. Invariante condivisa: qui leggiamo
        // lo stesso snapshot che la ripresa da idle usa come fonte di verità.
        val upNext = readUpNextQueue(appContext)

        for (id in ids) {
            val layout = layoutForWidget(appContext, manager, id)
            val views = buildViews(
                appContext, layout, title, artist, isPlaying,
                hasSession, durationMs, progressMs, upNext
            )
            // Testo/pulsanti pubblicati subito (sincrono): il widget non deve
            // restare sull'anteprima di default in attesa della rete.
            manager.updateAppWidget(id, views)
            val targets = buildThumbnailTargets(layout, hasSession, thumbUrl, upNext)
            refreshThumbnails(appContext, views, targets, manager, id)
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
     *
     * @param hasSession true se esiste una sessione salvata da mostrare
     *                   (anche in pausa); false → aspetto idle con logo.
     * @param durationMs 0 per le radio live (barra di avanzamento nascosta).
     */
    private fun buildViews(
        context: Context,
        layout: Int,
        title: String,
        artist: String,
        isPlaying: Boolean,
        hasSession: Boolean,
        durationMs: Long,
        progressMs: Long,
        upNext: List<TrackLite>
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.widget_title, title)
            setTextViewText(R.id.widget_artist, artist)
            // Il tasto play mostra la freccia quando è in pausa/idle e la
            // barra di pausa quando riproduce: da idle, al tap, la coda
            // salvata riparte (PlayerManager.resumeLastSession).
            setImageViewResource(
                R.id.widget_btn_play,
                if (isPlaying) R.drawable.widget_ctrl_pause else R.drawable.widget_ctrl_play
            )
            // Miniatura: copertina con sessione; logo Aura nello stato idle.
            setViewVisibility(
                R.id.widget_thumb,
                if (hasSession) android.view.View.VISIBLE else android.view.View.INVISIBLE
            )
            if (!hasSession) {
                setImageViewResource(R.id.widget_thumb, R.drawable.ic_launcher_foreground)
            }

            // Barra di avanzamento: visibile solo se la durata è nota
            // (le radio HTTP live hanno durationMs <= 0) e c'è una sessione.
            val showProgress = hasSession && durationMs > 0
            setViewVisibility(R.id.widget_progress, if (showProgress) android.view.View.VISIBLE else android.view.View.INVISIBLE)
            if (showProgress) {
                val max = durationMs.toInt().coerceAtLeast(1)
                val progress = progressMs.toInt().coerceIn(0, max)
                // RemoteViews: progress via setInt (metodo "setProgress"/"setMax").
                setInt(R.id.widget_progress, "setMax", max)
                setInt(R.id.widget_progress, "setProgress", progress)
            }

            // Riga "Up Next": presente solo nel layout large e solo se c'è
            // effettivamente una coda da mostrare. Le copertine vere arrivano
            // asincrono via refreshThumbnails; qui gestiamo la visibilità.
            if (layout == R.layout.widget_music_large) {
                val showUpNext = upNext.isNotEmpty()
                setViewVisibility(
                    R.id.widget_upnext_row,
                    if (showUpNext) android.view.View.VISIBLE else android.view.View.GONE
                )
            }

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
            // Toccare la barra o le copertine "up next" apre l'app (il seek e
            // lo skip da RemoteViews non sono possibili): comportamento coerente.
            setOnClickPendingIntent(R.id.widget_progress, openApp)
            if (layout == R.layout.widget_music_large) {
                UPNEXT_IDS.forEach { setOnClickPendingIntent(it, openApp) }
            }
        }
        return views
    }

    /**
     * Legge i prossimi [UPNEXT_COUNT] brani dalla coda salvata da
     * [PlayerManager.saveQueueSnapshot] (stesso snapshot usato per la ripresa
     * da idle). Ritorna una lista (possibilmente vuota) di [TrackLite], già
     * limitata ai "prossimi" rispetto all'indice corrente.
     *
     * Fonte di verità unica: i nomi di file/chave di prefs vengono da
     * [PlayerManager], così se lo snapshot cambia nome non serve toccare qui.
     */
    private fun readUpNextQueue(context: Context): List<TrackLite> {
        val raw = context
            .getSharedPreferences(PlayerManager.SNAPSHOT_PREFS, Context.MODE_PRIVATE)
            .getString(PlayerManager.KEY_SNAPSHOT, null)
        val snapshot = QueueSnapshot.fromJson(raw) ?: return emptyList()
        if (snapshot.tracks.isEmpty()) return emptyList()
        val start = snapshot.index.coerceIn(0, snapshot.tracks.size - 1) + 1
        return snapshot.tracks
            .subList(start, (start + UPNEXT_COUNT).coerceAtMost(snapshot.tracks.size))
            .filter { it.thumbnailUrl.isNotEmpty() }
            .take(UPNEXT_COUNT)
    }

    /**
     * Costruisce l'insieme di (id ImageView, url) da caricare per una istanza:
     * la copertina principale (solo se c'è sessione) più le copertine up-next
     * del layout large (mappate in ordine su [UPNEXT_IDS]).
     */
    private fun buildThumbnailTargets(
        layout: Int,
        hasSession: Boolean,
        thumbUrl: String?,
        upNext: List<TrackLite>
    ): List<Pair<Int, String>> {
        val targets = mutableListOf<Pair<Int, String>>()
        if (hasSession && !thumbUrl.isNullOrEmpty()) {
            targets += R.id.widget_thumb to thumbUrl
        }
        if (layout == R.layout.widget_music_large) {
            upNext.forEachIndexed { i, track ->
                targets += UPNEXT_IDS[i] to track.thumbnailUrl
            }
        }
        return targets
    }

    /**
     * Scarica le copertine in background via Coil (una per target) e pubblica
     * **un solo** aggiornamento finale con tutti i bitmap arrivati. Non si
     * fanno N publish concorrenti sullo stesso RemoteViews (non è thread-safe).
     * La bitmap va copiata in forma mutable, requisito di
     * [RemoteViews.setImageViewBitmap].
     */
    private fun refreshThumbnails(
        context: Context,
        views: RemoteViews,
        targets: List<Pair<Int, String>>,
        manager: AppWidgetManager,
        widgetId: Int
    ) {
        if (targets.isEmpty()) return
        val appContext = context.applicationContext
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scope.launch {
            val bitmaps = withContext(Dispatchers.IO) {
                targets
                    .map { (viewId, url) -> viewId to loadThumbnail(appContext, url) }
                    .filter { it.second != null }
                    .associate { (viewId, bitmap) -> viewId to bitmap!! }
            }
            if (bitmaps.isNotEmpty()) {
                bitmaps.forEach { (viewId, bitmap) -> views.setImageViewBitmap(viewId, bitmap) }
                manager.updateAppWidget(widgetId, views)
            }
        }
    }

    /** Ritorna un bitmap mutable per [url], oppure null se non scaricabile. */
    private suspend fun loadThumbnail(
        context: Context,
        url: String
    ): android.graphics.Bitmap? {
        return try {
            val request = ImageRequest.Builder(context)
                .data(url)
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
                if (bitmap.isMutable) bitmap else bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
            } else null
        } catch (_: Exception) {
            // Nessun thumbnail scaricabile: il widget mantiene il placeholder.
            null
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
