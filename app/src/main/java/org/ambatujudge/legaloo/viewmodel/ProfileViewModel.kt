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
import org.ambatujudge.legaloo.data.AuthRepository
import org.ambatujudge.legaloo.data.AvatarStore
import org.ambatujudge.legaloo.data.CoinWallet
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.data.remote.ApiException

/** How the session on this screen ended, so the screen can navigate away. */
enum class SignOut { LOGGED_OUT, ACCOUNT_DELETED }

/** The "Hapus Akun" confirmation dialog. */
data class DeleteAccountUiState(
    val open: Boolean = false,
    val password: String = "",
    val passwordError: String? = null,
    val formError: String? = null,
    val isDeleting: Boolean = false,
) {
    /** The red button: needs a password, and not twice. */
    val canSubmit: Boolean get() = password.isNotEmpty() && !isDeleting
}

const val DELETE_NEEDS_CONNECTION = "Butuh koneksi internet untuk menghapus akun"

/** Snackbar after a bio/border change made offline. */
const val PROFILE_SAVED_OFFLINE = "Tersimpan di HP. Dikirim otomatis saat online."

/**
 * Where a failed `DELETE /me` is shown. Offline gets its own message (deleting is never queued); field "password"
 * (422 empty, 403 wrong) goes under the password field; anything else, like 409 for the last admin, is a form error.
 * A 401 never gets here in practice: the client already ended the session and the app went to the login screen.
 */
fun DeleteAccountUiState.withError(e: ApiException): DeleteAccountUiState = when {
    e.status == 0 -> copy(isDeleting = false, formError = DELETE_NEEDS_CONNECTION)
    e.field == "password" -> copy(isDeleting = false, passwordError = e.detail)
    else -> copy(isDeleting = false, formError = e.detail)
}

data class ProfileUiState(
    val photo: Bitmap? = null,
    val photoBusy: Boolean = false,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    /** A one-off message for the snackbar; cleared with [ProfileViewModel.onMessageShown]. */
    val message: String? = null,
    /** Logout is sending the offline results first: the dialog stays open and shows "Mengirim…". */
    val loggingOut: Boolean = false,
    val deleteAccount: DeleteAccountUiState = DeleteAccountUiState(),
    /** Set once the session ended here; the screen navigates away. */
    val signedOut: SignOut? = null,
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
    /** Offline results not sent yet: the logout dialog warns that they may be lost. */
    val pendingCount: StateFlow<Int> = LegalooRepository.pendingCount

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
        viewModelScope.launch {
            // Queued bio/border changes go first, so the wallet below already has them.
            try { LegalooRepository.syncPending() } catch (_: ApiException) { }
            try { CoinWallet.refresh() } catch (_: ApiException) { }
        }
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

    /** Saves the bio; offline it is shown at once and sent later. A refusal (e.g. too long) shows in the snackbar. */
    fun saveBio(bio: String) = editProfile { CoinWallet.updateBio(bio) }

    /** Puts on an owned border (null takes it off); works offline like [saveBio]. */
    fun equipBorder(borderId: String?) = editProfile { CoinWallet.equip(borderId) }

    private fun editProfile(change: suspend () -> Boolean) {
        viewModelScope.launch {
            try {
                if (change()) _state.update { it.copy(message = PROFILE_SAVED_OFFLINE) }
            } catch (e: ApiException) {
                _state.update { it.copy(message = e.detail) }
            }
        }
    }

    /** Tries to send the offline results first, then removes this account's data from the phone (see [AuthRepository.logout]). */
    fun logout() {
        if (_state.value.loggingOut || _state.value.signedOut != null) return
        _state.update { it.copy(loggingOut = true) }
        viewModelScope.launch {
            AuthRepository.logout()
            _state.update { it.copy(loggingOut = false, signedOut = SignOut.LOGGED_OUT) }
        }
    }

    fun openDeleteAccount() = _state.update { it.copy(deleteAccount = DeleteAccountUiState(open = true)) }

    /** Not while the request is running: the answer decides what happens next. */
    fun closeDeleteAccount() = _state.update { if (it.deleteAccount.isDeleting) it else it.copy(deleteAccount = DeleteAccountUiState()) }

    fun onDeletePasswordChange(value: String) = _state.update {
        it.copy(deleteAccount = it.deleteAccount.copy(password = value, passwordError = null, formError = null))
    }

    /** `DELETE /me`. On success the phone's data is gone too and the screen goes to the login screen. */
    fun deleteAccount() {
        val form = _state.value.deleteAccount
        if (!form.canSubmit) return
        _state.update { it.copy(deleteAccount = form.copy(isDeleting = true, passwordError = null, formError = null)) }
        viewModelScope.launch {
            try {
                AuthRepository.deleteAccount(form.password)
                _state.update { it.copy(deleteAccount = DeleteAccountUiState(), signedOut = SignOut.ACCOUNT_DELETED) }
            } catch (e: ApiException) {
                _state.update { it.copy(deleteAccount = it.deleteAccount.withError(e)) }
            }
        }
    }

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
