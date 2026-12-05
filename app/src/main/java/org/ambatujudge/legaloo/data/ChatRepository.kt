package org.ambatujudge.legaloo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.ambatujudge.legaloo.data.remote.ApiClient
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit

/** `POST /chat` body. The backend uses snake_case here; voice_mode is always sent, even when false. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ChatRequest(val query: String, @EncodeDefault @SerialName("voice_mode") val voiceMode: Boolean = false)

enum class ChatStatus { STREAMING, DONE, ERROR }

/** One bubble. A bot message starts empty while [ChatStatus.STREAMING] (typing indicator) and grows as text arrives. */
data class ChatMessage(val id: Long, val fromUser: Boolean, val text: String, val status: ChatStatus = ChatStatus.DONE)

/** Failed chat request; [message] is ready to show. */
class ChatException(message: String) : Exception(message)

/**
 * Turns streamed bytes into text. A UTF-8 character split across two chunks is held back
 * until the rest arrives, so "é" or an emoji never comes out as garbage.
 */
class Utf8ChunkDecoder {
    private val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private var pending = ByteArray(0)

    fun decode(bytes: ByteArray, count: Int = bytes.size): String = decode(pending + bytes.copyOf(count), endOfInput = false)

    /** Call once the stream ended: whatever is still held back (an incomplete character) comes out as a replacement. */
    fun finish(): String = decode(pending, endOfInput = true)

    private fun decode(input: ByteArray, endOfInput: Boolean): String {
        val inBuf = ByteBuffer.wrap(input)
        val out = CharBuffer.allocate(input.size + 2)
        decoder.decode(inBuf, out, endOfInput)
        if (endOfInput) decoder.flush(out)
        pending = ByteArray(inBuf.remaining()).also { inBuf.get(it) }
        if (endOfInput) decoder.reset()
        out.flip()
        return out.toString()
    }
}

/**
 * Tanya Legaloo. Needs a login (the Bearer token, any account, no jenjang needed); rate-limited by the server.
 * The conversation lives here so it survives switching tabs; it is cleared on logout.
 */
object ChatRepository {
    private const val NETWORK_ERROR = "Tidak dapat terhubung ke server. Periksa koneksi internetmu."
    private const val SESSION_ENDED = "Sesi berakhir, silakan masuk lagi"
    const val MAX_QUERY = 2000

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()
    private var nextId = 1L

    // The answer streams slowly (model generation), so allow long pauses between bytes.
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun add(fromUser: Boolean, text: String, status: ChatStatus = ChatStatus.DONE): Long {
        val id = nextId++
        _messages.update { it + ChatMessage(id, fromUser, text, status) }
        return id
    }

    fun update(id: Long, transform: (ChatMessage) -> ChatMessage) =
        _messages.update { list -> list.map { if (it.id == id) transform(it) else it } }

    fun clear() {
        _messages.value = emptyList()
    }

    /**
     * Asks the question and emits the answer in pieces as the server sends them.
     * Throws [ChatException] on a connection problem or a non-2xx answer. Cancelling the collector cancels the call.
     */
    fun ask(query: String): Flow<String> = flow {
        val body = ApiClient.json.encodeToString(ChatRequest.serializer(), ChatRequest(query.take(MAX_QUERY)))
        val token = SessionStore.token
        if (token == null) {
            SessionStore.expire()
            throw ChatException(SESSION_ENDED)
        }
        val request = Request.Builder().url(ApiClient.BASE_URL + "/chat")
            .header("Authorization", "Bearer $token")
            .post(body.toRequestBody(jsonMedia)).build()
        val call = http.newCall(request)
        currentCoroutineContext().job.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                // Checked before reading the stream: a 401 is a JSON error, not an answer. It ends the session.
                if (response.code == 401) {
                    SessionStore.expire()
                    throw ChatException(SESSION_ENDED)
                }
                if (!response.isSuccessful) throw ChatException(errorMessage(response.code))
                val source = response.body?.source() ?: throw ChatException(errorMessage(response.code))
                val decoder = Utf8ChunkDecoder()
                val buffer = ByteArray(1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = source.read(buffer)
                    if (read == -1) break
                    val text = decoder.decode(buffer, read)
                    if (text.isNotEmpty()) emit(text)
                }
                decoder.finish().takeIf { it.isNotEmpty() }?.let { emit(it) }
            }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive() // a cancel shows up as an IOException: let it stay a cancel
            throw ChatException(NETWORK_ERROR)
        }
    }.flowOn(Dispatchers.IO)

    internal fun errorMessage(code: Int): String = when (code) {
        429 -> "Pak Singa sedang menjawab banyak pertanyaan. Tunggu sebentar, lalu coba lagi."
        422 -> "Pertanyaanmu terlalu panjang atau kosong. Coba tulis lebih singkat."
        in 500..599 -> "Pak Singa sedang tidak bisa menjawab. Coba lagi nanti."
        else -> "Terjadi kesalahan ($code). Coba lagi nanti."
    }
}
