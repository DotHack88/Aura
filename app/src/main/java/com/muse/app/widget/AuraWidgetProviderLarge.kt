package com.muse.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

/**
 * Widget esteso 4x2 (cover + titolo/artista + prev/play/next).
 *
 * Condivide lo stesso stato del 4x1: a ogni [onUpdate] delega a
 * [WidgetSync], che aggiorna tutte le istanze installate.
 */
class AuraWidgetProviderLarge : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetSync.refreshWidgets(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSync.refreshWidgets(context)
    }
}
