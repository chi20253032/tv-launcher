package com.example.m3etvlauncher.core

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.m3etvlauncher.data.PrefsRepository
import com.example.m3etvlauncher.data.Weather
import com.example.m3etvlauncher.data.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class NetState(val connected: Boolean = false, val wifi: Boolean = false, val ethernet: Boolean = false)

/** Weather for the home clock: refreshed every 30 minutes (120 when refreshing slowly). */
class WeatherModel(scope: CoroutineScope, prefs: PrefsRepository, repo: WeatherRepository) {
    private val _weather = MutableStateFlow<Weather?>(null)
    val weather = _weather.asStateFlow()
    init {
        scope.launch {
            prefs.prefs.map { Triple(it.weatherLat, it.weatherLon, it.slowRefresh) }.distinctUntilChanged().collectLatest { (lat, lon, slow) ->
                delay(1500)   // after the first screen is up
                while (true) {
                    _weather.value = runCatching { repo.current(lat, lon) }.getOrNull() ?: _weather.value
                    delay((if (slow) 120 else 30) * 60_000L)
                }
            }
        }
    }
}

/** Whether the device is online, and how. */
class NetworkModel(app: Application) : AutoCloseable {
    private val cm = app.getSystemService(ConnectivityManager::class.java)
    private val _state = MutableStateFlow(NetState())
    val state = _state.asStateFlow()
    private fun update() {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        _state.value = NetState(
            connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
            ethernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true,
        )
    }
    private val cb = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = update()
        override fun onLost(network: Network) = update()
        override fun onCapabilitiesChanged(network: Network, c: NetworkCapabilities) = update()
    }
    private val registered = runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess
    init { update() }
    override fun close() { if (registered) runCatching { cm.unregisterNetworkCallback(cb) } }
}
