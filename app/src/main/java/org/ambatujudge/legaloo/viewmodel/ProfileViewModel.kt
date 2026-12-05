package org.ambatujudge.legaloo.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ambatujudge.legaloo.data.AvatarStore
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.data.remote.ApiException

data class ProfileUiState(
    val photo: Bitmap? = null,
    val photoBusy: Boolean = false,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    /** A one-off message for the snackbar; cleared with [ProfileViewModel.onMessageShown]. */
    val message: String? = null,
)

/** First letters of the first two words of [name], for the photo placeholder ("Budi Santoso" -> "BS"). */
fun initialsOf(name: String?): String =
    name.orEmpty().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }

class ProfileViewModel : ViewModel() {
    // Streak, name and daily goal come from /me/progress; points and levels from /courses. Home loads the same data.
    val progress: StateFlow<UserProgress?> = LegalooRepository.progress
    val courses: StateFlow<List<Course>> = LegalooRepository.courses

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val photo = withContext(Dispatchers.IO) { runCatching { AvatarStore.load() }.getOrNull() }
            _state.update { it.copy(photo = photo) }
        }
        refresh()
    }

    fun refresh() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch { try { org.ambatujudge.legaloo.data.CoinWallet.refresh() } catch (_: ApiException) { } }
        viewModelScope.launch {
            try {
                coroutineScope {
                    val p = async { LegalooRepository.refreshProgress() }
                    val c = async { LegalooRepository.refreshCourses() }
                    p.await(); c.await()
                }
            } catch (e: ApiException) {
                _state.update { it.copy(loadError = e.detail) }
            } finally {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    /** Where the camera app should save the shot. */
    fun captureUri(): Uri? = AvatarStore.captureUri()

    /** Result of the camera: true when a shot was saved, false when the student backed out. */
    fun onCameraResult(saved: Boolean) {
        if (saved) changePhoto(AvatarStore::saveCapture)
        else viewModelScope.launch(Dispatchers.IO) { AvatarStore.discardCapture() }
    }

    fun onPhotoPicked(uri: Uri) = changePhoto { AvatarStore.saveFrom(uri) }

    fun removePhoto() = changePhoto { AvatarStore.delete(); true }

    fun onAppMissing(camera: Boolean) = _state.update {
        it.copy(message = if (camera) "Tidak ada aplikasi kamera di HP ini." else "Galeri tidak bisa dibuka di HP ini.")
    }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    /** Runs [save] off the main thread, then shows whatever photo is on disk: the new one, or the old one if saving failed. */
    private fun changePhoto(save: () -> Boolean) {
        if (_state.value.photoBusy) return
        _state.update { it.copy(photoBusy = true) }
        viewModelScope.launch {
            val (saved, photo) = withContext(Dispatchers.IO) {
                val saved = runCatching(save).getOrDefault(false)
                saved to runCatching { AvatarStore.load() }.getOrNull()
            }
            _state.update {
                it.copy(photoBusy = false, photo = photo, message = if (saved) null else "Foto tidak bisa dipakai. Coba foto lain.")
            }
        }
    }
}
