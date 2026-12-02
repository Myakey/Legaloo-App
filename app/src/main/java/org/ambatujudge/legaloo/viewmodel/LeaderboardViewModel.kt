package org.ambatujudge.legaloo.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.Leaderboard
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.remote.ApiException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LeaderboardUiState(
    val board: Leaderboard? = null,
    /** When [board] was fetched (epoch millis), 0 if never. */
    val updatedAt: Long = 0L,
    val isLoading: Boolean = false,
    /** The last refresh failed; [board] (if any) is the saved copy. */
    val error: String? = null,
) {
    val isStale: Boolean get() = error != null && board != null
}

/** "Terakhir diperbarui …" in Indonesian: relative when recent, the date otherwise. */
internal fun lastUpdatedText(savedAt: Long, now: Long, locale: Locale = Locale.forLanguageTag("id-ID")): String {
    val minutes = (now - savedAt).coerceAtLeast(0) / 60_000
    return when {
        minutes < 1 -> "Terakhir diperbarui baru saja"
        minutes < 60 -> "Terakhir diperbarui $minutes menit lalu"
        minutes < 24 * 60 -> "Terakhir diperbarui ${minutes / 60} jam lalu"
        else -> "Terakhir diperbarui " + SimpleDateFormat("d MMM yyyy, HH.mm", locale).format(Date(savedAt))
    }
}

/** The leaderboard: the saved copy right away, then a fresh one from the server when online. */
class LeaderboardViewModel : ViewModel() {
    private val _state = MutableStateFlow(
        LegalooRepository.cachedLeaderboard()?.let { LeaderboardUiState(board = it.board, updatedAt = it.savedAt) } ?: LeaderboardUiState(),
    )
    val state: StateFlow<LeaderboardUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val fresh = LegalooRepository.getLeaderboard()
                _state.update { it.copy(board = fresh.board, updatedAt = fresh.savedAt, isLoading = false) }
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false, error = if (e.status == 0) "Kamu sedang offline." else e.detail) }
            }
        }
    }
}
