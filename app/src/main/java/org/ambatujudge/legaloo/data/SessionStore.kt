package org.ambatujudge.legaloo.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.ambatujudge.legaloo.data.remote.ApiException

/** Keeps the bearer token across app restarts. Tokens last 30 days; there is no refresh. */
object SessionStore {
    private const val PREFS = "legaloo_session"
    private const val KEY_TOKEN = "token"
    private const val KEY_NAME = "user_name"
    private const val KEY_EMAIL = "user_email"
    private const val KEY_EDUCATION_LEVEL = "education_level"
    private const val KEY_LEADERBOARD = "leaderboard_json"
    private const val KEY_LEADERBOARD_AT = "leaderboard_at"

    private var prefs: SharedPreferences? = null

    private val _expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits when the server rejected the token (401). The app should go to the login screen. */
    val expired: SharedFlow<Unit> = _expired.asSharedFlow()

    private val _educationLevelRequired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits when the server says the account has no jenjang yet. The app should open the jenjang screen. */
    val educationLevelRequired: SharedFlow<Unit> = _educationLevelRequired.asSharedFlow()

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    val token: String? get() = prefs?.getString(KEY_TOKEN, null)
    val isLoggedIn: Boolean get() = token != null
    val userName: String? get() = prefs?.getString(KEY_NAME, null)
    val userEmail: String? get() = prefs?.getString(KEY_EMAIL, null)

    /** The account's jenjang, or null when it has none yet (or a session from before jenjang, until `refreshMe`). */
    val educationLevel: EducationLevel? get() =
        prefs?.getString(KEY_EDUCATION_LEVEL, null)?.let { stored -> EducationLevel.entries.firstOrNull { it.name == stored } }

    /** Logged in without a jenjang: the app must ask for one before loading courses (the server answers 409). */
    val needsEducationLevel: Boolean get() = isLoggedIn && educationLevel == null

    fun save(auth: AuthResponse) {
        prefs?.edit()
            ?.putString(KEY_TOKEN, auth.token)
            ?.putString(KEY_NAME, auth.user.name)
            ?.putString(KEY_EMAIL, auth.user.email)
            ?.putString(KEY_EDUCATION_LEVEL, auth.user.educationLevel?.name)
            ?.apply()
        CoinWallet.reload() // coins and borders belong to the account
    }

    /** The last leaderboard response (raw JSON) and when it was saved. Cleared on logout with everything else. */
    fun saveLeaderboard(json: String, savedAt: Long) {
        prefs?.edit()?.putString(KEY_LEADERBOARD, json)?.putLong(KEY_LEADERBOARD_AT, savedAt)?.apply()
    }

    fun leaderboardJson(): Pair<String, Long>? {
        val p = prefs ?: return null
        val json = p.getString(KEY_LEADERBOARD, null) ?: return null
        return json to p.getLong(KEY_LEADERBOARD_AT, 0L)
    }

    fun updateEducationLevel(level: EducationLevel?) {
        prefs?.edit()?.putString(KEY_EDUCATION_LEVEL, level?.name)?.apply()
    }

    /**
     * Course data answers 409 with field "educationLevel" while the account has no jenjang.
     * Returns true when [e] is that error: the stored jenjang is cleared and [educationLevelRequired] fires.
     */
    fun handleMissingEducationLevel(e: ApiException): Boolean {
        if (e.status != 409 || e.field != "educationLevel") return false
        updateEducationLevel(null)
        _educationLevelRequired.tryEmit(Unit)
        return true
    }

    /**
     * Ends the session: forgets the token, what the repository holds in memory, the chat, and the profile photo.
     * Room keeps its data (wiped by logout or account deletion, or when another account logs in).
     */
    fun clear() {
        prefs?.edit()?.clear()?.apply()
        LegalooRepository.clear()
        ChatRepository.clear()
        AvatarStore.delete()
        CoinWallet.reload()
    }

    fun expire() {
        if (!isLoggedIn) return
        clear()
        _expired.tryEmit(Unit)
    }
}
