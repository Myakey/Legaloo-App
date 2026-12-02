package org.ambatujudge.legaloo.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.data.remote.ApiException

/**
 * Courses and progress for the logged-in user, shared by every screen.
 * The server computes level states, so this is refreshed on screen entry rather than cached.
 * All suspend functions throw [org.ambatujudge.legaloo.data.remote.ApiException] on failure.
 */
/** Longest Judge reasoning the app sends (the server also limits it). */
const val JUDGE_REASONING_MAX = 500

object LegalooRepository {
    private val _courses = MutableStateFlow<List<Course>>(emptyList())
    val courses: StateFlow<List<Course>> = _courses.asStateFlow()

    private val _progress = MutableStateFlow<UserProgress?>(null)
    val progress: StateFlow<UserProgress?> = _progress.asStateFlow()

    private val _lastExamResult = MutableStateFlow<ExamResult?>(null)
    /** The latest graded exam, for the exam result screen. */
    val lastExamResult: StateFlow<ExamResult?> = _lastExamResult.asStateFlow()

    /** The questions of [lastExamResult], in order, so the review can show their text and options. */
    var lastExamQuestions: List<StepContent.Quiz> = emptyList()
        private set

    suspend fun refreshCourses() {
        _courses.value = ApiClient.get<List<Course>>("/courses")
    }

    suspend fun refreshProgress() {
        _progress.value = ApiClient.get<UserProgress>("/me/progress")
    }

    suspend fun getLesson(courseId: Int, levelId: Int): Lesson =
        ApiClient.get<LessonDto>("/courses/$courseId/levels/$levelId/lesson").toLesson()

    /**
     * Reports a finished level and updates the course map and home screen from the response.
     * Resending the same [CompleteRequest.clientId] after a failure is applied once by the server.
     */
    suspend fun completeLevel(courseId: Int, levelId: Int, request: CompleteRequest): CompleteResponse {
        val result = ApiClient.post<CompleteRequest, CompleteResponse>(
            "/courses/$courseId/levels/$levelId/complete",
            request.copy(minutesSpent = request.minutesSpent.coerceIn(0, 60)),
        )
        applyUpdate(result.course, result.progress)
        return result
    }

    /**
     * Sends a chapter exam to be graded (needs a connection: the answer key is server-only).
     * [answers] holds one chosen option index per question, null when skipped.
     * Passing can open the next chapter, so the whole course list is refreshed afterwards (best effort).
     */
    suspend fun submitExam(courseId: Int, levelId: Int, answers: List<Int?>, minutesSpent: Int, questions: List<StepContent.Quiz> = emptyList()): ExamResult {
        val result = ApiClient.post<ExamSubmitRequest, ExamResult>(
            "/courses/$courseId/levels/$levelId/exam",
            ExamSubmitRequest(answers, minutesSpent.coerceIn(0, 60)),
        )
        applyUpdate(result.course, result.progress)
        lastExamQuestions = questions
        _lastExamResult.value = result
        if (result.nextCourseUnlocked) {
            try { refreshCourses() } catch (_: ApiException) { /* the map refreshes on its next screen entry */ }
        }
        return result
    }

    /** The Judge cases of a chapter. 404/403 until the chapter is finished. Needs a connection. */
    suspend fun getJudgeCases(courseId: Int): List<JudgeCase> =
        ApiClient.get<JudgeCourse>("/courses/$courseId/judge").cases.filter { it.options.size >= 2 && it.correctIndex >= 0 }.sortedBy { it.position }

    /**
     * Sends a Judge answer. FULL costs 1 token (403 with field "tokens" when none are left); the token count in
     * [progress] is updated from the response, then courses and progress are refreshed for the new stars (best effort).
     */
    suspend fun answerJudge(caseId: Int, request: JudgeAnswerRequest): JudgeAnswerResponse {
        val body = request.copy(reasoning = request.reasoning?.trim()?.take(JUDGE_REASONING_MAX))
        val result = ApiClient.post<JudgeAnswerRequest, JudgeAnswerResponse>("/judge/$caseId/answer", body)
        _progress.update { it?.copy(tokensLeft = result.tokensLeft, tokensMax = result.tokensMax) }
        try {
            refreshProgress()
            refreshCourses()
        } catch (_: ApiException) { /* the stars show on the next refresh */ }
        return result
    }

    /** `GET /leaderboard` (top 20 + my position). Online only; the response is saved for [cachedLeaderboard]. */
    suspend fun getLeaderboard(): CachedLeaderboard {
        val board = ApiClient.get<Leaderboard>("/leaderboard")
        val now = System.currentTimeMillis()
        SessionStore.saveLeaderboard(ApiClient.json.encodeToString(Leaderboard.serializer(), board), now)
        return CachedLeaderboard(board, now)
    }

    /** The last leaderboard saved on this device, or null. */
    fun cachedLeaderboard(): CachedLeaderboard? {
        val (json, savedAt) = SessionStore.leaderboardJson() ?: return null
        val board = runCatching { ApiClient.json.decodeFromString(Leaderboard.serializer(), json) }.getOrNull() ?: return null
        return CachedLeaderboard(board, savedAt)
    }

    /** Token Hakim ran out: show 0 right away, before the next progress refresh. */
    fun markNoTokens() = _progress.update { it?.copy(tokensLeft = 0) }

    private fun applyUpdate(course: Course, progress: UserProgress) {
        _courses.update { list ->
            if (list.none { it.id == course.id }) list + course
            else list.map { if (it.id == course.id) course else it }
        }
        _progress.value = progress
    }

    fun clear() {
        _courses.value = emptyList()
        _progress.value = null
        _lastExamResult.value = null
        lastExamQuestions = emptyList()
    }
}

@Serializable
internal data class LessonStepDto(
    val position: Int,
    val kind: String,
    val modeLabel: String = "",
    val title: String? = null,
    val mascotMessage: String = "",
    val content: JsonObject = JsonObject(emptyMap()),
)

@Serializable
internal data class LessonDto(
    val courseId: Int,
    val levelId: Int,
    val type: LevelType,
    val title: String,
    val steps: List<LessonStepDto>,
    val unitKind: UnitKind? = null,
    val exam: ExamInfo? = null,
) {
    fun toLesson() = Lesson(
        courseId = courseId,
        levelId = levelId,
        type = type,
        title = title,
        unitKind = unitKind,
        exam = exam,
        steps = steps.sortedBy { it.position }.mapNotNull { step ->
            // Unknown kinds, content the app can't parse, and SPOT scenes it can't draw are skipped, never a crash.
            val content: StepContent = runCatching {
                when (step.kind) {
                    "READ" -> ApiClient.json.decodeFromJsonElement(StepContent.Read.serializer(), step.content)
                    "EXAMPLES" -> ApiClient.json.decodeFromJsonElement(StepContent.Examples.serializer(), step.content)
                    "QUIZ" -> ApiClient.json.decodeFromJsonElement(StepContent.Quiz.serializer(), step.content)
                    "IMAGE" -> ApiClient.json.decodeFromJsonElement(StepContent.Image.serializer(), step.content)
                        .takeIf { it.imageUrl.isNotBlank() }
                    "CASE" -> ApiClient.json.decodeFromJsonElement(StepContent.Case.serializer(), step.content)
                        .takeIf { it.story.isNotBlank() }
                    "DRAG" -> ApiClient.json.decodeFromJsonElement(StepContent.Drag.serializer(), step.content)
                        .takeIf(DragScenes::canDraw)
                    "SPOT" -> ApiClient.json.decodeFromJsonElement(StepContent.Spot.serializer(), step.content)
                        .takeIf(SpotScenes::canDraw)
                    else -> null
                }
            }.getOrNull() ?: return@mapNotNull null
            LessonStep(step.modeLabel, step.title, step.mascotMessage, content)
        },
    )
}
