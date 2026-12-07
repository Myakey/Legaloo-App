package org.ambatujudge.legaloo.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What the sync status chip shows. [pending] is the number of results waiting in the Room queue. */
sealed interface SyncStatus {
    /** Online and nothing waiting: the server has everything. */
    data object Synced : SyncStatus

    /** `POST /sync` is running (the sync worker, or Home on opening). */
    data class Syncing(val pending: Int) : SyncStatus

    /** Online with results waiting: the sync worker sends them on its next run (it retries with backoff). */
    data class Pending(val pending: Int) : SyncStatus

    /** No connection. Everything keeps working from Room; [pending] results are sent automatically once online. */
    data class Offline(val pending: Int) : SyncStatus
}

/** Offline wins, then an empty queue is Synced whatever else is going on. */
fun syncStatusOf(online: Boolean, pending: Int, syncing: Boolean): SyncStatus = when {
    !online -> SyncStatus.Offline(pending)
    pending == 0 -> SyncStatus.Synced
    syncing -> SyncStatus.Syncing(pending)
    else -> SyncStatus.Pending(pending)
}

/**
 * Whether the phone has a working internet connection, from Android's default network callback.
 * A network counts only once Android validated it (Wi-Fi without internet is offline).
 * The sync itself doesn't depend on this: WorkManager waits for a network on its own.
 */
object Connectivity {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    @Volatile private var started = false

    fun init(context: Context) {
        if (started) return
        started = true
        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        val current = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
        _online.value = current.hasInternet()
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                _online.value = capabilities.hasInternet()
            }

            override fun onLost(network: Network) {
                _online.value = false
            }
        })
    }

    private fun NetworkCapabilities?.hasInternet(): Boolean =
        this != null &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

/** The sync status for the screens: connection, queue size (Room) and whether a sync is running. */
object SyncMonitor {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val status: StateFlow<SyncStatus> =
        combine(Connectivity.online, LegalooRepository.pendingCount, LegalooRepository.syncing) { online, pending, syncing ->
            syncStatusOf(online, pending, syncing)
        }.stateIn(scope, SharingStarted.Eagerly, SyncStatus.Synced)
}
