package org.ambatujudge.legaloo.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Keeps the bearer token across app restarts. Tokens last 30 days; there is no refresh. */
object SessionStore {
    private const val PREFS = "legaloo_session"
    private const val KEY_TOKEN = "token"
    private const val KEY_NAME = "user_name"
    private const val KEY_EMAIL = "user_email"
    private const val KEY_EDUCATION_LEVEL = "education_level"

    private var prefs: SharedPreferences? = null

    private val _expired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits when the server rejected the token (401). The app should go to the login screen. */
    val expired: SharedFlow<Unit> = _expired.asSharedFlow()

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
    }

    fun updateEducationLevel(level: EducationLevel?) {
        prefs?.edit()?.putString(KEY_EDUCATION_LEVEL, level?.name)?.apply()
    }

    fun clear() {
        prefs?.edit()?.clear()?.apply()
        LegalooRepository.clear()
    }

    fun expire() {
        if (!isLoggedIn) return
        clear()
        _expired.tryEmit(Unit)
    }
}
