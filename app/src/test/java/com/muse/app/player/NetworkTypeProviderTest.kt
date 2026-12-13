package com.muse.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pina la tabella di risoluzione cap attraversando il seam [NetworkTypeProvider],
 * usando un fake a stato fisso (no mock, no classi framework).
 *
 * Nota: [ConnectivityManagerNetworkTypeProvider] non viene testato qui: in un
 * unit test JVM la sua dipendenza (android.net.ConnectivityManager) non è
 * fittabile a mano (costruttore package-private, NetworkCapabilities finale)
 * senza una libreria di mocking. Il suo corpo è la one-liner
 * `getNetworkCapabilities(activeNetwork)?.hasTransport(WIFI) ?: false`,
 * verificata a compile; la sua semantica è già coperta dal caso AUTOMATIC
 * di questa classe (Wi-Fi = senza cap, dati = cap MEDIUM).
 */
class NetworkTypeProviderTest {

    /** Fake NetworkTypeProvider (no mocks, per project rules). */
    private class FixedWifiProvider(private val wifi: Boolean) : NetworkTypeProvider {
        override fun isWifi(): Boolean = wifi
    }

    @Test
    fun `automatic on wifi resolves to no cap`() =
        assertNull(resolveCap(AudioQuality.AUTOMATIC, FixedWifiProvider(true).isWifi()))

    @Test
    fun `automatic on data resolves to medium cap`() =
        assertEquals(128_000, resolveCap(AudioQuality.AUTOMATIC, FixedWifiProvider(false).isWifi()))

    @Test
    fun `explicit tiers ignore the network type`() {
        val wifi = FixedWifiProvider(true).isWifi()
        assertEquals(64_000, resolveCap(AudioQuality.LOW, wifi))
        assertEquals(128_000, resolveCap(AudioQuality.MEDIUM, wifi))
        assertEquals(192_000, resolveCap(AudioQuality.HIGH, wifi))
        assertNull(resolveCap(AudioQuality.MAX, wifi))
    }
}
