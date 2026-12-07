package org.ambatujudge.legaloo.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.ambatujudge.legaloo.data.SessionStore
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Error thrown for any failed request. [detail] is already in Indonesian and ready to show. */
class ApiException(val status: Int, val detail: String, val field: String? = null) : Exception(detail) {
    /** No answer at all (no connection or a timeout): the only failure that may be retried later or queued. */
    val isOffline: Boolean get() = status == OFFLINE

    companion object {
        /** No answer from the server: no connection or a timeout. */
        const val OFFLINE = 0

        /**
         * The server answered, but the app can't read the answer (an app bug or an incompatible server). Kept apart
         * from [OFFLINE] so a parsing bug shows an error instead of being queued as if the phone were offline.
         */
        const val UNREADABLE = -1
    }
}

@Serializable
private data class ApiError(val detail: String? = null, val field: String? = null)

object ApiClient {
    const val BASE_URL = "https://legaloo-backend.vercel.app"
    const val NETWORK_ERROR = "Tidak dapat terhubung ke server. Periksa koneksi internetmu."

    /**
     * [coerceInputValues]: a null for a field that has a default (e.g. `"caption": null`) or an unknown enum value
     * in a field with a default becomes that default, instead of failing the whole response.
     */
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    // Vercel cold starts can take a few seconds, so be generous with the read timeout.
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Judge grading can take up to ~45 s when the AI falls back to other models.
    private val slowHttp = http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()

    /** A GET that may answer 304. [etag] is the header as received (e.g. `W/"3f2a"`), sent back as If-None-Match. */
    data class Conditional(val notModified: Boolean, val body: String, val etag: String?)

    suspend fun getConditional(path: String, etag: String?): Conditional {
        val (code, text, newEtag) = call("GET", path, null, auth = true, headers = etag?.let { mapOf("If-None-Match" to it) }.orEmpty())
        if (code == 304) return Conditional(true, "", etag)
        if (code in 200..299) return Conditional(false, text, newEtag)
        throw failure(code, text, auth = true)
    }

    /** POST with the long read timeout (Judge grading). */
    suspend inline fun <reified B, reified T> postSlow(path: String, body: B): T =
        decode(execute("POST", path, json.encodeToString(body), auth = true, slow = true))

    suspend inline fun <reified T> get(path: String, auth: Boolean = true): T =
        decode(execute("GET", path, null, auth))

    suspend inline fun <reified B, reified T> post(path: String, body: B, auth: Boolean = true): T =
        decode(execute("POST", path, json.encodeToString(body), auth))

    /** POST without a body (e.g. buying a border). */
    suspend inline fun <reified T> postEmpty(path: String): T =
        decode(execute("POST", path, "", auth = true))

    suspend inline fun <reified B, reified T> patch(path: String, body: B): T =
        decode(execute("PATCH", path, json.encodeToString(body), auth = true))

    suspend inline fun <reified B, reified T> put(path: String, body: B, auth: Boolean = true): T =
        decode(execute("PUT", path, json.encodeToString(body), auth))

    /** DELETE with a JSON body (OkHttp allows one), e.g. `DELETE /me` with the password. A 204 has no body to read. */
    suspend inline fun <reified B> delete(path: String, body: B) {
        execute("DELETE", path, json.encodeToString(body), auth = true)
    }

    /** A response the app can't read becomes an [ApiException], so screens show an error instead of crashing. */
    @PublishedApi
    internal inline fun <reified T> decode(text: String): T = try {
        json.decodeFromString(text)
    } catch (e: IllegalArgumentException) { // SerializationException is an IllegalArgumentException
        throw ApiException(ApiException.UNREADABLE, "Data dari server tidak bisa dibaca. Coba perbarui aplikasi.")
    }

    /**
     * Runs the request and returns the response body on 2xx. Otherwise throws [ApiException].
     * A 401 on an authenticated request ends the session (see [SessionStore.expire]).
     */
    @PublishedApi
    internal suspend fun execute(method: String, path: String, body: String?, auth: Boolean, slow: Boolean = false): String {
        val (code, text) = call(method, path, body, auth, slow = slow)
        if (code in 200..299) return text
        throw failure(code, text, auth)
    }

    private suspend fun call(
        method: String, path: String, body: String?, auth: Boolean,
        headers: Map<String, String> = emptyMap(), slow: Boolean = false,
    ): Triple<Int, String, String?> = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(BASE_URL + path)
            .method(method, body?.toRequestBody(jsonMedia))
        if (auth) SessionStore.token?.let { builder.header("Authorization", "Bearer $it") }
        headers.forEach { (k, v) -> builder.header(k, v) }
        try {
            (if (slow) slowHttp else http).newCall(builder.build()).execute().use { Triple(it.code, it.body?.string().orEmpty(), it.header("ETag")) }
        } catch (e: IOException) {
            throw ApiException(ApiException.OFFLINE, NETWORK_ERROR)
        }
    }

    private fun failure(code: Int, text: String, auth: Boolean): ApiException {
        if (code == 401 && auth) SessionStore.expire()
        val error = runCatching { json.decodeFromString<ApiError>(text) }.getOrNull()
        return ApiException(code, error?.detail ?: "Terjadi kesalahan ($code). Coba lagi nanti.", error?.field)
    }
}
