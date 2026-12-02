package org.ambatujudge.legaloo.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.AuthRepository
import org.ambatujudge.legaloo.data.EducationLevel
import org.ambatujudge.legaloo.data.remote.ApiException

data class EducationLevelUiState(
    /** Checking `GET /me` first: a session saved before jenjang existed may already have one on the server. */
    val isChecking: Boolean = true,
    val checkError: String? = null,
    val selected: EducationLevel? = null,
    val error: String? = null,
    val confirming: Boolean = false,
    val isSaving: Boolean = false,
    /** The account has a jenjang now; go to Home. */
    val done: Boolean = false,
)

/** For older accounts without a jenjang. The screen can't be skipped: every course request needs one. */
class EducationLevelViewModel : ViewModel() {
    private val _state = MutableStateFlow(EducationLevelUiState())
    val state: StateFlow<EducationLevelUiState> = _state.asStateFlow()

    init { check() }

    fun check() {
        _state.update { it.copy(isChecking = true, checkError = null) }
        viewModelScope.launch {
            try {
                val me = AuthRepository.refreshMe()
                _state.update { it.copy(isChecking = false, done = me.educationLevel != null) }
            } catch (e: ApiException) {
                _state.update { it.copy(isChecking = false, checkError = e.detail) }
            }
        }
    }

    fun select(level: EducationLevel) = _state.update { if (it.isSaving) it else it.copy(selected = level, error = null) }

    /** SIMPAN: validates, then asks for confirmation. */
    fun save() = _state.update {
        val error = AuthValidator.educationLevel(it.selected)
        if (it.isSaving) it else it.copy(error = error, confirming = error == null)
    }

    fun dismissConfirm() = _state.update { it.copy(confirming = false) }

    fun confirm() {
        val current = _state.value
        val level = current.selected ?: return
        if (current.isSaving) return
        _state.update { it.copy(confirming = false, isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                AuthRepository.setEducationLevel(level)
                _state.update { it.copy(isSaving = false, done = true) }
            } catch (e: ApiException) {
                if (e.status == 409) {
                    // Already set (e.g. on another device): sync it and go on with what the server has.
                    val synced = try { AuthRepository.refreshMe().educationLevel } catch (_: ApiException) { null }
                    if (synced != null) return@launch _state.update { it.copy(isSaving = false, done = true) }
                }
                _state.update { it.copy(isSaving = false, error = e.detail) }
            }
        }
    }
}
