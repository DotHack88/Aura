package com.muse.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/**
 * Widget compatto 4x1 (info su musica + play/pausa + avanti).
 *
 * A ogni [onUpdate] delega a [WidgetSync], che pubblica i RemoteViews
 * aggiornati per tutte le istanze (4x1 e 4x2).
 */
class AuraWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetSync.refreshWidgets(context)
    }

    /**
     * Primo widget installato: forza subito un refresh in modo che, se c'è
     * già un brano in riproduzione, mostri lo stato corrente invece
     * dell'anteprima di default del launcher.
     */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSync.refreshWidgets(context)
    }
}
