package org.ambatujudge.legaloo.viewmodel

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.CompleteRequest
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.Lesson
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.data.Stars
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.data.UnitKind
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.navigation.Routes
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Shown on the result screen: [stars] for this play, [bestStars] kept on the level map.
 * [showsStars] is false for material units (INTRO, ILLUSTRATED, ADVANCED), which only say the unit is done.
 */
data class LessonResult(val stars: Int, val bestStars: Int, val showsStars: Boolean = true)

data class LessonUiState(
    val lesson: Lesson? = null,
    val loadError: String? = null,
    val step: Int = 0,
    /** Selected option per quiz step index. */
    val answers: Map<Int, Int> = emptyMap(),
    /** Question step indexes whose answer has been checked. */
    val checked: Set<Int> = emptySet(),
    /** Per challenge step: how many times it was checked until it was right. */
    val attempts: Map<Int, Int> = emptyMap(),
    /** Per challenge step: whether the first check was right. */
    val firstTry: Map<Int, Boolean> = emptyMap(),
    /** Challenge steps answered right at least once; further checks no longer count. */
    val solved: Set<Int> = emptySet(),
    val hintsUsed: Int = 0,
    val isSubmitting: Boolean = false,
    val submitError: String? = null,
    val result: LessonResult? = null,
    val finished: Boolean = false,
) {
    val totalSteps: Int get() = lesson?.steps?.size ?: 0
    val quiz: StepContent.Quiz? get() = lesson?.steps?.getOrNull(step)?.content as? StepContent.Quiz
    val drag: StepContent.Drag? get() = lesson?.steps?.getOrNull(step)?.content as? StepContent.Drag
    val spot: StepContent.Spot? get() = lesson?.steps?.getOrNull(step)?.content as? StepContent.Spot
    /** Drag and spot steps are checked by the game itself, not by the PERIKSA button. */
    val isInteractive: Boolean get() = drag != null || spot != null
    /** The current step needs an answer (a challenge). */
    val isQuestion: Boolean get() = quiz != null || isInteractive
    /** Quiz: selected option index. Drag: dropped zone index. Spot: number of differences found. */
    val selected: Int get() = answers[step] ?: -1
    val isChecked: Boolean get() = step in checked
    val isLastStep: Boolean get() = step == totalSteps - 1
    val selectedIsCorrect: Boolean get() = isCorrect(lesson?.steps?.getOrNull(step)?.content, selected)
    /** How many times the current step has been tried; used to restart a game on retry. */
    val currentAttempt: Int get() = attempts[step] ?: 0

    /** A LESSON must get its challenge right, so a wrong answer offers COBA LAGI instead of LANJUT. */
    val mustRetry: Boolean get() = lesson?.type == LevelType.LESSON && isQuestion && isChecked && !selectedIsCorrect

    /** True when every question in the level was answered correctly. */
    val allCorrect: Boolean get() = lesson?.steps.orEmpty().withIndex().all { (i, s) ->
        if (!s.content.isChallenge) return@all true
        isCorrect(s.content, answers[i] ?: -1)
    }

    /** LESSON: total tries until right (1 = first try). Extra tries on every challenge add up. */
    val lessonAttempts: Int get() = 1 + attempts.values.sumOf { (it - 1).coerceAtLeast(0) }

    /** PRACTICE: challenges right on the first try. */
    val correctCount: Int get() = firstTry.values.count { it }

    /** Material units (1, 2, 4) only need finishing: no stars and no attempts sent. */
    val isMaterialUnit: Boolean get() = lesson?.unitKind?.givesStars == false

    /** The stars this play earns, by the backend's rules. Shown if the server's number is missing. */
    val localStars: Int get() = Stars.forLevel(lesson?.type ?: LevelType.LESSON, lesson?.unitKind, lessonAttempts, correctCount, hintsUsed)

    /** The /complete body for this play: material units send no attempts, so the server gives 0 stars. */
    fun completeRequest(minutesSpent: Int, clientId: String): CompleteRequest = when {
        isMaterialUnit -> CompleteRequest(minutesSpent = minutesSpent, clientId = clientId)
        lesson?.unitKind == UnitKind.QUIZ || lesson?.type == LevelType.PRACTICE ->
            CompleteRequest(minutesSpent = minutesSpent, clientId = clientId, correctCount = correctCount, hintsUsed = hintsUsed)
        else -> CompleteRequest(minutesSpent = minutesSpent, clientId = clientId, attempts = lessonAttempts, hintsUsed = hintsUsed)
    }

    private fun isCorrect(content: StepContent?, answer: Int): Boolean = when (content) {
        is StepContent.Quiz -> content.options.getOrNull(answer)?.correct == true
        is StepContent.Drag -> content.zones.getOrNull(answer)?.correct == true
        is StepContent.Spot -> answer == content.differences.size
        else -> false
    }
}

private val StepContent.isChallenge: Boolean
    get() = this is StepContent.Quiz || this is StepContent.Drag || this is StepContent.Spot

/** Records a check of the current step: counts the attempt and the first-try result. */
internal fun LessonUiState.recordCheck(): LessonUiState {
    val s = copy(checked = checked + step)
    if (step in solved) return s
    val right = s.selectedIsCorrect
    return s.copy(
        attempts = attempts + (step to currentAttempt + 1),
        firstTry = if (step in firstTry) firstTry else firstTry + (step to right),
        solved = if (right) solved + step else solved,
    )
}

class LessonViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    val courseId: Int = checkNotNull(savedStateHandle[Routes.COURSE_ID_ARG])
    val levelId: Int = checkNotNull(savedStateHandle[Routes.LEVEL_ID_ARG])

    private val _state = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    private var startedAt = 0L
    /** One id per play, so resending after a failed request is counted once by the server. */
    private var clientId = UUID.randomUUID().toString()

    init { load() }

    fun load() {
        _state.update { it.copy(loadError = null) }
        viewModelScope.launch {
            try {
                val lesson = LegalooRepository.getLesson(courseId, levelId)
                startedAt = SystemClock.elapsedRealtime()
                clientId = UUID.randomUUID().toString()
                _state.update { LessonUiState(lesson = lesson) }
            } catch (e: ApiException) {
                _state.update { it.copy(loadError = e.detail) }
            }
        }
    }

    fun select(option: Int) = _state.update { if (it.isChecked) it else it.copy(answers = it.answers + (it.step to option)) }

    /**
     * Answer of a drag (zone index) or spot (differences found) step. It is checked right away,
     * because the game has already shown whether it was right.
     */
    fun submitInteractive(answer: Int) = _state.update {
        if (it.isChecked || !it.isInteractive) it else it.copy(answers = it.answers + (it.step to answer)).recordCheck()
    }

    /** A game showed a hint. Any hint caps the level at 2 stars. */
    fun hintShown() = _state.update { it.copy(hintsUsed = it.hintsUsed + 1) }

    /** Returns false when already on the first step (the caller should close the lesson). */
    fun back(): Boolean {
        val s = _state.value
        if (s.step == 0) return false
        _state.update { it.copy(step = it.step - 1, submitError = null) }
        return true
    }

    /** The primary button: PERIKSA, COBA LAGI, LANJUT or SELESAI. */
    fun primary() {
        val s = _state.value
        when {
            s.isQuestion && !s.isChecked -> if (s.quiz != null && s.selected >= 0) _state.update { it.recordCheck() }
            s.mustRetry -> _state.update { it.copy(checked = it.checked - it.step, answers = it.answers - it.step) }
            !s.isLastStep -> _state.update { it.copy(step = it.step + 1) }
            else -> finish()
        }
    }

    /** Leaves the result screen. */
    fun closeResult() = _state.update { it.copy(finished = true) }

    private fun finish() {
        val s = _state.value
        if (s.isSubmitting) return
        val minutes = ((SystemClock.elapsedRealtime() - startedAt) / 60_000.0).roundToInt().coerceIn(1, 60)
        val request = s.completeRequest(minutes, clientId)
        _state.update { it.copy(isSubmitting = true, submitError = null) }
        viewModelScope.launch {
            try {
                val response = LegalooRepository.completeLevel(courseId, levelId, request)
                val result = if (s.isMaterialUnit) {
                    LessonResult(stars = 0, bestStars = 0, showsStars = false)
                } else {
                    val stars = response.stars.takeIf { it > 0 } ?: s.localStars
                    LessonResult(stars, maxOf(response.bestStars, stars))
                }
                _state.update { it.copy(isSubmitting = false, result = result) }
            } catch (e: ApiException) {
                _state.update { it.copy(isSubmitting = false, submitError = e.detail) }
            }
        }
    }
}
