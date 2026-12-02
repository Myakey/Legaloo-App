package org.ambatujudge.legaloo.data

import org.ambatujudge.legaloo.data.remote.ApiClient

/** All functions throw [org.ambatujudge.legaloo.data.remote.ApiException] on failure. */
object AuthRepository {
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
        LegalooRepository.clear()
        return user
    }

    /** Reloads the account (`GET /me`), e.g. on app start, so the stored jenjang matches the server. */
    suspend fun refreshMe(): MeResponse {
        val me = ApiClient.get<MeResponse>("/me")
        SessionStore.updateEducationLevel(me.educationLevel)
        return me
    }

    private fun store(response: AuthResponse): User {
        LegalooRepository.clear()
        SessionStore.save(response)
        return response.user
    }
}
