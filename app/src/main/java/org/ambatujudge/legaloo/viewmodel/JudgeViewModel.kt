package org.ambatujudge.legaloo.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.JUDGE_REASONING_MAX
import org.ambatujudge.legaloo.data.JudgeAnswerRequest
import org.ambatujudge.legaloo.data.JudgeAnswerResponse
import org.ambatujudge.legaloo.data.JudgeCase
import org.ambatujudge.legaloo.data.JudgeMode
import org.ambatujudge.legaloo.data.KeyPointResult
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.Stars
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.navigation.Routes

/** Where a Judge play is. */
enum class JudgePhase {
    /** Reading the scenario and picking 1 of the 4 verdicts. */
    CHOOSE,

    /** Verdict checked in the app; the explanation shows, then "Kenapa?" (or verdict-only when that's not possible). */
    VERDICT_CHECKED,

    /** "Hakim sedang menilai...": waiting for the server. */
    GRADING,

    /** Stars and feedback. */
    RESULT,
}

/** What the result screen shows. [saved] is false for an offline verdict-only play the server hasn't seen. */
data class JudgeOutcome(
    val stars: Int,
    val bestStars: Int,
    val verdictCorrect: Boolean,
    val graded: Boolean,
    val points: List<KeyPointResult> = emptyList(),
    val feedback: String = "",
    val note: String? = null,
    val saved: Boolean = true,
)

data class JudgeUiState(
    val cases: List<JudgeCase> = emptyList(),
    val isLoading: Boolean = true,
    val loadError: String? = null,
    /** The case being played, null on the case list. */
    val caseId: Int? = null,
    val phase: JudgePhase = JudgePhase.CHOOSE,
    val verdict: Int = -1,
    val reasoning: String = "",
    val reasoningError: String? = null,
    /** Token Hakim left today, from the progress; null when unknown (the server decides then). */
    val tokensLeft: Int? = null,
    /** A send failed for lack of connection: reasoning is off, verdict-only stays local. */
    val offline: Boolean = false,
    /** The server said there are no tokens left today. */
    val noTokens: Boolean = false,
    /** Why reasoning isn't available, or why the last send failed. */
    val message: String? = null,
    val outcome: JudgeOutcome? = null,
) {
    val current: JudgeCase? get() = cases.firstOrNull { it.id == caseId }
    val verdictCorrect: Boolean get() = current?.options?.getOrNull(verdict)?.correct == true

    /** "Kenapa?" needs a connection and a token. */
    val canReason: Boolean get() = !offline && !noTokens && (tokensLeft ?: 1) > 0
}

/** Reasoning check before spending a token: 1–3 sentences, at most [JUDGE_REASONING_MAX] characters. */
internal fun judgeReasoningError(text: String): String? {
    val t = text.trim()
    return when {
        t.isEmpty() -> "Tulis alasanmu dulu, ya."
        t.length < 10 -> "Alasanmu terlalu pendek. Ceritakan kenapa putusan itu adil."
        t.length > JUDGE_REASONING_MAX -> "Alasanmu maksimal $JUDGE_REASONING_MAX karakter."
        else -> null
    }
}

internal fun JudgeUiState.openCase(id: Int): JudgeUiState =
    copy(caseId = id, phase = JudgePhase.CHOOSE, verdict = -1, reasoning = "", reasoningError = null, outcome = null, message = null)

internal fun JudgeUiState.chooseVerdict(index: Int): JudgeUiState =
    if (phase != JudgePhase.CHOOSE || current?.options?.getOrNull(index) == null) this else copy(verdict = index)

/** PERIKSA: the verdict is graded in the app. */
internal fun JudgeUiState.checkVerdict(): JudgeUiState =
    if (phase != JudgePhase.CHOOSE || verdict < 0) this else copy(phase = JudgePhase.VERDICT_CHECKED, message = unavailableMessage())

/** Why "Kenapa?" can't be played right now, or null when it can. */
internal fun JudgeUiState.unavailableMessage(): String? = when {
    offline -> "Kamu sedang offline. Alasan butuh koneksi internet, jadi main tanpa alasan dulu (maks. 1 bintang)."
    noTokens || (tokensLeft ?: 1) <= 0 -> "Token Hakim habis hari ini. Belajar tiap hari menambah tokenmu. Main tanpa alasan dulu (maks. 1 bintang)."
    else -> null
}

/** The server answered: show the result and keep the best stars on the case list. */
internal fun JudgeUiState.applyResponse(response: JudgeAnswerResponse): JudgeUiState = copy(
    phase = JudgePhase.RESULT,
    tokensLeft = response.tokensLeft,
    cases = cases.map { if (it.id == caseId) it.copy(bestStars = maxOf(it.bestStars, response.bestStars)) else it },
    outcome = JudgeOutcome(
        stars = response.stars,
        bestStars = response.bestStars,
        verdictCorrect = response.verdictCorrect,
        graded = response.graded,
        points = response.points,
        feedback = response.feedback,
        note = response.note,
    ),
    message = null,
)

/** No connection for a verdict-only play: grade it here; the verdict waits in the sync queue ([JudgeOutcome.saved] false). */
internal fun JudgeUiState.localVerdictOnly(): JudgeUiState {
    val stars = Stars.forJudgeVerdictOnly(verdictCorrect)
    return copy(
        phase = JudgePhase.RESULT,
        offline = true,
        outcome = JudgeOutcome(
            stars = stars,
            bestStars = maxOf(current?.bestStars ?: 0, stars),
            verdictCorrect = verdictCorrect,
            graded = false,
            note = "Kamu sedang offline. Putusanmu tersimpan di perangkat dan dikirim otomatis saat online. Main lagi saat online dengan alasan untuk bintang lebih banyak.",
            saved = false,
        ),
    )
}

/** A failed send: back to the verdict step with the right mode and message. */
internal fun JudgeUiState.applyError(e: ApiException, mode: JudgeMode): JudgeUiState = when {
    e.status == 0 && mode == JudgeMode.VERDICT_ONLY -> localVerdictOnly()
    e.status == 0 -> copy(phase = JudgePhase.VERDICT_CHECKED, offline = true).let { it.copy(message = it.unavailableMessage()) }
    e.status == 403 && e.field == "tokens" -> copy(phase = JudgePhase.VERDICT_CHECKED, noTokens = true, tokensLeft = 0).let { it.copy(message = it.unavailableMessage()) }
    else -> copy(phase = JudgePhase.VERDICT_CHECKED, message = e.detail)
}

/** Judge Mode for one chapter: the case list, then scenario → verdict → reasoning → feedback. */
class JudgeViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    val courseId: Int = checkNotNull(savedStateHandle[Routes.COURSE_ID_ARG])

    private val _state = MutableStateFlow(JudgeUiState(tokensLeft = LegalooRepository.progress.value?.tokensLeft))
    val state: StateFlow<JudgeUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val cases = LegalooRepository.getJudgeCases(courseId)
                _state.update { it.copy(isLoading = false, cases = cases) }
            } catch (e: ApiException) {
                _state.update { it.copy(isLoading = false, loadError = if (e.status == 0) "Mode Hakim butuh koneksi internet." else e.detail) }
            }
        }
    }

    fun openCase(id: Int) = _state.update { it.openCase(id) }

    /** Back to the case list. Not while the server is grading. */
    fun closeCase() = _state.update { if (it.phase == JudgePhase.GRADING) it else it.copy(caseId = null, outcome = null) }

    fun chooseVerdict(index: Int) = _state.update { it.chooseVerdict(index) }

    fun checkVerdict() = _state.update { it.checkVerdict() }

    fun onReasoningChange(text: String) = _state.update { it.copy(reasoning = text.take(JUDGE_REASONING_MAX), reasoningError = null) }

    /** "Kenapa?" → KIRIM: graded by AI, costs 1 token. */
    fun sendReasoning() {
        val s = _state.value
        if (s.phase != JudgePhase.VERDICT_CHECKED || !s.canReason) return
        val error = judgeReasoningError(s.reasoning)
        if (error != null) return _state.update { it.copy(reasoningError = error) }
        send(JudgeAnswerRequest(s.verdict, JudgeMode.FULL, s.reasoning.trim()))
    }

    /** Without reasoning (offline or no tokens): free, at most 1 star. */
    fun sendVerdictOnly() {
        val s = _state.value
        if (s.phase != JudgePhase.VERDICT_CHECKED) return
        if (s.offline) return queueOffline()
        send(JudgeAnswerRequest(s.verdict, JudgeMode.VERDICT_ONLY))
    }

    /** Offline verdict-only: graded here, queued for `/sync`. */
    private fun queueOffline() {
        val s = _state.value
        val caseId = s.caseId ?: return
        val previousBest = s.current?.bestStars ?: 0
        _state.update { it.localVerdictOnly() }
        _state.value.outcome?.let { LegalooRepository.previewCoins(previousBest, it.bestStars) }
        viewModelScope.launch { LegalooRepository.queueJudgeVerdict(caseId, s.verdict) }
    }

    /** Main lagi: the same case from the start (stars keep the best). */
    fun replay() = _state.update { s -> s.caseId?.let { s.openCase(it) } ?: s }

    private fun send(request: JudgeAnswerRequest) {
        val caseId = _state.value.caseId ?: return
        _state.update { it.copy(phase = JudgePhase.GRADING, message = null) }
        val previousBest = _state.value.current?.bestStars ?: 0
        viewModelScope.launch {
            try {
                val response = LegalooRepository.answerJudge(caseId, request)
                _state.update { it.applyResponse(response) }
                LegalooRepository.serverCoins(response.coinsEarned, response.coinMultiplier, response.coinsBalance)
            } catch (e: ApiException) {
                if (e.status == 403 && e.field == "tokens") LegalooRepository.markNoTokens()
                if (e.status == 0 && request.mode == JudgeMode.VERDICT_ONLY) LegalooRepository.queueJudgeVerdict(caseId, request.verdict)
                _state.update { it.applyError(e, request.mode) }
                if (e.status == 0 && request.mode == JudgeMode.VERDICT_ONLY) _state.value.outcome?.let { LegalooRepository.previewCoins(previousBest, it.bestStars) }
            }
        }
    }
}
