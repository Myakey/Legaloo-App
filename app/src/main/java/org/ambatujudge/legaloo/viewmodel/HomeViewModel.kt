package org.ambatujudge.legaloo.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.CoinWallet
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.SyncMonitor
import org.ambatujudge.legaloo.data.SyncStatus
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.data.remote.ApiException

class HomeViewModel : ViewModel() {
    val progress: StateFlow<UserProgress?> = LegalooRepository.progress
    val courses: StateFlow<List<Course>> = LegalooRepository.courses
    /** Synced / syncing / waiting / offline, for the chip under the greeting. */
    val syncStatus: StateFlow<SyncStatus> = SyncMonitor.status

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun refresh() {
        if (_isLoading.value) return
        _isLoading.value = true
        _error.value = null
        // App start / after login: the offline bundle (304 when unchanged). Best effort, never blocks Home.
        viewModelScope.launch {
            try { LegalooRepository.refreshContentIfNeeded() } catch (_: ApiException) { }
        }
        viewModelScope.launch {
            // Results played offline go first, so the map and stars below include them.
            try { LegalooRepository.syncPending() } catch (_: ApiException) { }
            // Coins, borders and bio live on the server (no jenjang needed). Offline, the stored copy stays shown.
            launch { try { CoinWallet.refresh() } catch (_: ApiException) { } }
            try {
                coroutineScope {
                    val p = async { LegalooRepository.refreshProgress() }
                    val c = async { LegalooRepository.refreshCourses() }
                    p.await(); c.await()
                }
            } catch (e: ApiException) {
                // No jenjang yet: MainActivity opens the jenjang screen, so keep the spinner instead of an error.
                if (!SessionStore.handleMissingEducationLevel(e)) _error.value = e.detail
            } finally {
                _isLoading.value = false
            }
        }
    }
}
