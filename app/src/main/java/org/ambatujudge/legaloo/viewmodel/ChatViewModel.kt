package org.ambatujudge.legaloo.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.ChatException
import org.ambatujudge.legaloo.data.ChatMessage
import org.ambatujudge.legaloo.data.ChatRepository
import org.ambatujudge.legaloo.data.ChatStatus

/** Adds one streamed piece to the answer so far. Pieces are joined as they are, with no added spaces or markdown. */
internal fun appendChunk(answer: String, chunk: String): String = answer + chunk

/** The text a finished answer keeps: trailing whitespace trimmed; an empty answer gets a fallback. */
internal fun finishAnswer(answer: String): String = answer.trimEnd().ifEmpty { "Maaf, Pak Singa belum punya jawaban. Coba tanya dengan kata lain." }

class ChatViewModel : ViewModel() {
    val messages: StateFlow<List<ChatMessage>> = ChatRepository.messages

    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()

    private var job: Job? = null

    /** True while an answer is still coming in; sending is off until it ends. */
    val isAnswering: Boolean get() = job?.isActive == true

    fun onInputChange(text: String) {
        _input.value = text.take(ChatRepository.MAX_QUERY)
    }

    fun send(text: String = _input.value) {
        val query = text.trim()
        if (query.isEmpty() || isAnswering) return
        _input.value = ""
        ChatRepository.add(fromUser = true, text = query)
        val botId = ChatRepository.add(fromUser = false, text = "", status = ChatStatus.STREAMING)
        job = viewModelScope.launch {
            var answer = ""
            try {
                ChatRepository.ask(query).collect { chunk ->
                    answer = appendChunk(answer, chunk)
                    ChatRepository.update(botId) { it.copy(text = answer) }
                }
                ChatRepository.update(botId) { it.copy(text = finishAnswer(answer), status = ChatStatus.DONE) }
            } catch (e: ChatException) {
                // Keep what already arrived; say what went wrong.
                val text = if (answer.isBlank()) e.message.orEmpty() else answer.trimEnd() + "\n\n(" + e.message + ")"
                ChatRepository.update(botId) { it.copy(text = text, status = ChatStatus.ERROR) }
            } catch (e: CancellationException) {
                // Left the tab mid-answer: keep the part that arrived.
                ChatRepository.update(botId) {
                    it.copy(text = if (answer.isBlank()) "(Jawaban terhenti.)" else answer.trimEnd() + " …", status = ChatStatus.DONE)
                }
                throw e
            }
        }
    }
}
