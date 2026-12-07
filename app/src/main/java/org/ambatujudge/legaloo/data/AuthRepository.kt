package org.ambatujudge.legaloo.data

import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.data.remote.ApiException

/** Shown on the login screen after `DELETE /me` succeeded. */
const val ACCOUNT_DELETED_NOTICE = "Akun kamu sudah dihapus"

/** All functions throw [org.ambatujudge.legaloo.data.remote.ApiException] on failure. */
object AuthRepository {
    /** A one-off message for the login screen (e.g. [ACCOUNT_DELETED_NOTICE]), taken with [takeLoginNotice]. */
    @Volatile private var loginNotice: String? = null

    fun takeLoginNotice(): String? = loginNotice.also { loginNotice = null }

    /** The jenjang is fixed once registered; a 422 for it comes back with field "educationLevel". */
    suspend fun register(name: String, email: String, password: String, educationLevel: EducationLevel): User =
        store(ApiClient.post("/auth/register", RegisterRequest(name, email, password, educationLevel), auth = false))

    suspend fun login(email: String, password: String): User =
        store(ApiClient.post("/auth/login", LoginRequest(email, password), auth = false))

    /**
     * Sets the jenjang of an older account that has none ([SessionStore.needsEducationLevel]).
     * The server answers 409 once it is set. The course list belongs to the jenjang, so it is cleared.
     */
    suspend fun setEducationLevel(level: EducationLevel): User {
        val user = ApiClient.put<EducationLevelRequest, User>("/me/education-level", EducationLevelRequest(level))
        SessionStore.updateEducationLevel(user.educationLevel)
        LegalooRepository.forgetCourses()
        return user
    }

    /** Reloads the account (`GET /me`), e.g. on app start, so the stored jenjang matches the server. */
    suspend fun refreshMe(): MeResponse {
        val me = ApiClient.get<MeResponse>("/me")
        SessionStore.updateEducationLevel(me.educationLevel)
        LegalooRepository.recordOwnerIfMissing(me.id)
        return me
    }

    /**
     * Logout: first tries to send what is still in the offline queue, then removes this account's cached data and ends
     * the session. Whatever couldn't be sent (offline) stays queued under this account and is sent when it logs in again.
     */
    suspend fun logout() {
        try { LegalooRepository.syncPending() } catch (_: ApiException) { /* offline: kept for the next login */ }
        LegalooRepository.onLogout()
        SessionStore.clear()
    }

    /**
     * `DELETE /me`: the server deletes the account and all its data. Needs a connection and is never queued.
     * On success everything of this account leaves the phone too: Room (the sync queue is thrown away on purpose,
     * not sent first), the wallet copy (coins, borders, bio), the study log, the photo, the chat and the token.
     * Throws [ApiException]: 422/403 with field "password", 409 for the last admin, status 0 offline.
     * A 401 ends the session like any other request.
     */
    suspend fun deleteAccount(password: String) {
        ApiClient.delete("/me", DeleteAccountRequest(password))
        LegalooRepository.wipeAccount()
        CoinWallet.forgetAccount() // before the session: its key is the account's email
        StudyLog.clear()
        SessionStore.clear()
        loginNotice = ACCOUNT_DELETED_NOTICE
    }

    private suspend fun store(response: AuthResponse): User {
        LegalooRepository.clear()
        LegalooRepository.onAccountLogin(response.user.id)
        SessionStore.save(response)
        return response.user
    }
}
