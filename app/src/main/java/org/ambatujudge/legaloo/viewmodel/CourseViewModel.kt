package org.ambatujudge.legaloo.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.SyncMonitor
import org.ambatujudge.legaloo.data.SyncStatus
import org.ambatujudge.legaloo.data.remote.ApiException

class CourseViewModel : ViewModel() {
    val courses: StateFlow<List<Course>> = LegalooRepository.courses
    val syncStatus: StateFlow<SyncStatus> = SyncMonitor.status

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun refresh() {
        if (_isLoading.value) return
        _isLoading.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                LegalooRepository.refreshCourses()
            } catch (e: ApiException) {
                // No jenjang yet: MainActivity opens the jenjang screen, so keep the spinner instead of an error.
                if (!SessionStore.handleMissingEducationLevel(e)) _error.value = e.detail
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun getCourseById(id: Int): Course? = courses.value.firstOrNull { it.id == id }
}
