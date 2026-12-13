package com.muse.app.player

import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Abstrazione del tipo di rete attiva, per poter testare la logica
 * di cap senza [ConnectivityManager].
 */
interface NetworkTypeProvider {
    fun isWifi(): Boolean
}

/**
 * Implementazione reale: rete attiva senza [NetworkCapabilities.TRANSPORT_WIFI]
 * (o assente) = false = si tratta come connessione dati.
 */
class ConnectivityManagerNetworkTypeProvider(
    private val cm: ConnectivityManager,
) : NetworkTypeProvider {
    override fun isWifi(): Boolean =
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            ?: false
}
