package org.ambatujudge.legaloo.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.data.local.CacheEntity
import org.ambatujudge.legaloo.data.local.ContentBundleEntity
import org.ambatujudge.legaloo.data.local.LocalDao
import org.ambatujudge.legaloo.data.local.LocalStore
import org.ambatujudge.legaloo.data.local.PendingEventEntity
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer

private const val KEY_COURSES = "courses"
private const val KEY_PROGRESS = "progress"
/** Which account the Room data belongs to (user id). */
private const val KEY_OWNER = "owner"

/** Longest Judge reasoning the app sends (the server also limits it). */
const val JUDGE_REASONING_MAX = 500

/**
 * Courses and progress for the logged-in user, shared by every screen.
 * The server computes level states, so they are refreshed on screen entry. Offline, the last server copy
 * (Room) plus the results waiting in the sync queue are shown instead, and lessons come from the `/content` bundle.
 * All suspend functions throw [org.ambatujudge.legaloo.data.remote.ApiException] on failure.
 */
object LegalooRepository {
    /** Prefetches pictures into Coil's disk cache. Set by the activity (it needs a Context). */
    var imagePrefetcher: ((List<String>) -> Unit)? = null

    /** Something was queued for `/sync`: the activity schedules the sync worker. */
    var onQueued: (() -> Unit)? = null

    private val dao: LocalDao? get() = LocalStore.dao
    private val json get() = ApiClient.json
    private val coursesSerializer = ListSerializer(Course.serializer())

    @Volatile private var bundle: ContentBundle? = null
    @Volatile private var contentChecked = false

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

    /** Coins paid for [lastExamResult], null when it earned no new stars. */
    var lastExamCoins: CoinReward? = null
        private set

    /** `GET /courses`; offline, the last copy plus unsynced results. Throws only when there is no copy either. */
    suspend fun refreshCourses() {
        try {
            val list = ApiClient.get<List<Course>>("/courses")
            dao?.saveCache(CacheEntity(KEY_COURSES, json.encodeToString(coursesSerializer, list), System.currentTimeMillis()))
            publish(withPending(list))
        } catch (e: ApiException) {
            val cached = if (e.status == 0) cached(KEY_COURSES, coursesSerializer) else null
            publish(withPending(cached ?: throw e))
        }
    }

    /** `GET /me/progress`; offline, the last copy. */
    suspend fun refreshProgress() {
        try {
            val p = ApiClient.get<UserProgress>("/me/progress")
            saveProgress(p)
            _progress.value = p
            StudyLog.onProgress(p)
        } catch (e: ApiException) {
            _progress.value = (if (e.status == 0) cached(KEY_PROGRESS, UserProgress.serializer()) else null) ?: throw e
        }
    }

    /**
     * The lesson from the server; offline, from the `/content` bundle. Exams are never played from the bundle
     * (their answer key is server-only, so they need a connection anyway).
     */
    suspend fun getLesson(courseId: Int, levelId: Int): Lesson = try {
        ApiClient.get<LessonDto>("/courses/$courseId/levels/$levelId/lesson").toLesson()
    } catch (e: ApiException) {
        if (e.status != 0) throw e
        val level = loadBundle()?.level(courseId, levelId)
        if (level == null || level.unitKind == UnitKind.EXAM) throw e
        level.toLessonDto(courseId).toLesson()
    }

    /**
     * Reports a finished level and updates the course map and home screen from the response.
     * Without a connection the result is queued for `/sync` (same [CompleteRequest.clientId], so it can't count twice)
     * and the map is updated locally; then null is returned and the caller shows [localStars].
     */
    suspend fun completeLevel(courseId: Int, levelId: Int, request: CompleteRequest, localStars: Int = 0): CompleteResponse? {
        val body = request.copy(minutesSpent = request.minutesSpent.coerceIn(0, 60))
        return try {
            val result = ApiClient.post<CompleteRequest, CompleteResponse>("/courses/$courseId/levels/$levelId/complete", body)
            applyUpdate(result.course, result.progress)
            result
        } catch (e: ApiException) {
            val store = dao
            if (e.status != 0 || store == null) throw e
            val event = SyncEvent.levelComplete(courseId, levelId, body, playedAtNow())
            store.enqueue(
                PendingEventEntity(
                    clientId = event.clientId, type = event.type, playedAt = event.playedAt,
                    json = json.encodeToString(SyncEvent.serializer(), event),
                    courseId = courseId, levelId = levelId, stars = localStars, createdAt = System.currentTimeMillis(),
                ),
            )
            publish(withPending(_courses.value))
            onQueued?.invoke()
            null
        }
    }

    /** A Judge verdict played offline: queued for `/sync` (verdict only, at most 1 star). */
    suspend fun queueJudgeVerdict(caseId: Int, verdict: Int, clientId: String = java.util.UUID.randomUUID().toString()): Boolean {
        val store = dao ?: return false
        val event = SyncEvent.judgeVerdict(clientId, caseId, verdict, playedAtNow())
        store.enqueue(
            PendingEventEntity(
                clientId = clientId, type = event.type, playedAt = event.playedAt,
                json = json.encodeToString(SyncEvent.serializer(), event), createdAt = System.currentTimeMillis(),
            ),
        )
        onQueued?.invoke()
        return true
    }

    /**
     * Sends the queue to `POST /sync`, oldest first, [SYNC_BATCH] at a time. Every answered event leaves the queue
     * (APPLIED, DUPLICATE, REJECTED), and courses/progress are replaced by the server's. Returns how many are left.
     * Throws [ApiException] when the server can't be reached (the worker retries later).
     */
    suspend fun syncPending(): Int {
        val store = dao ?: return 0
        while (true) {
            val batch = store.pending().take(SYNC_BATCH)
            if (batch.isEmpty()) return 0
            val events = batch.mapNotNull { runCatching { json.decodeFromString(SyncEvent.serializer(), it.json) }.getOrNull() }
            val unreadable = batch.map { it.clientId } - events.map { it.clientId }.toSet()
            if (unreadable.isNotEmpty()) store.remove(unreadable)
            if (events.isEmpty()) continue
            val response = ApiClient.post<SyncRequest, SyncResponse>("/sync", SyncRequest(events))
            val done = answeredIds(response.results)
            store.remove(done)
            // The server's balance replaces the coins previewed offline (no second animation).
            CoinWallet.onServerCoins(null, null, response.coinsBalance, CoinRules.weeklyStreak(response.progress.streakCount), animate = false)
            store.saveCache(CacheEntity(KEY_COURSES, json.encodeToString(coursesSerializer, response.courses), System.currentTimeMillis()))
            saveProgress(response.progress)
            publish(withPending(response.courses))
            _progress.value = response.progress
            if (done.isEmpty()) return store.pendingCount() // nothing moved: stop instead of looping
        }
    }

    suspend fun pendingCount(): Int = dao?.pendingCount() ?: 0

    /** `GET /content` once per session (app start, login): a 304 keeps the stored bundle. Pictures are prefetched. */
    suspend fun refreshContentIfNeeded() {
        if (contentChecked) return
        refreshContent()
        contentChecked = true
    }

    suspend fun refreshContent() {
        val store = dao ?: return
        val stored = store.bundle()
        val answer = ApiClient.getConditional("/content", stored?.etag?.takeIf { stored.json.isNotEmpty() })
        val fresh = if (answer.notModified) loadBundle() else {
            // A bundle the app can't read is ignored (the stored one stays): offline support must never crash the app.
            val parsed = try {
                json.decodeFromString(ContentBundle.serializer(), answer.body)
            } catch (e: IllegalArgumentException) { // SerializationException is an IllegalArgumentException
                android.util.Log.w("Legaloo", "Content bundle not readable, keeping the stored one", e)
                return
            }
            store.saveBundle(ContentBundleEntity(version = parsed.version, etag = answer.etag, json = answer.body, savedAt = System.currentTimeMillis()))
            bundle = parsed
            parsed
        }
        fresh?.imageUrls()?.takeIf { it.isNotEmpty() }?.let { imagePrefetcher?.invoke(it) }
    }

    private suspend fun loadBundle(): ContentBundle? {
        bundle?.let { return it }
        val stored = dao?.bundle() ?: return null
        return runCatching { json.decodeFromString(ContentBundle.serializer(), stored.json) }.getOrNull()?.also { bundle = it }
    }

    /** The server copy with the unsynced level results laid over it. */
    private suspend fun withPending(courses: List<Course>): List<Course> {
        val pending = dao?.pending().orEmpty()
            .filter { it.type == SyncEvent.LEVEL_COMPLETE && it.courseId != null && it.levelId != null }
            .map { PendingLevel(it.courseId!!, it.levelId!!, it.stars) }
        return mergeOffline(courses, pending)
    }

    /**
     * Called on login/register before anything is shown. If the stored data belongs to another account it is wiped
     * first (and awaited), so nobody sees or syncs someone else's results. The same account keeps its queue.
     */
    suspend fun onAccountLogin(userId: String) {
        val store = dao ?: return
        val owner = store.cache(KEY_OWNER)?.json
        if (belongsToAnotherAccount(owner, userId)) wipe(store)
        store.saveCache(CacheEntity(KEY_OWNER, userId, System.currentTimeMillis()))
    }

    /** Explicit logout: removes everything stored on the device for this account, queue included (awaited). */
    suspend fun wipeLocal() {
        dao?.let { wipe(it) }
    }

    private suspend fun wipe(store: LocalDao) {
        store.clearQueue()
        store.clearCache()
        store.clearBundle()
    }

    private suspend fun <T> cached(key: String, serializer: KSerializer<T>): T? =
        dao?.cache(key)?.let { runCatching { json.decodeFromString(serializer, it.json) }.getOrNull() }

    private suspend fun saveProgress(p: UserProgress) {
        dao?.saveCache(CacheEntity(KEY_PROGRESS, json.encodeToString(UserProgress.serializer(), p), System.currentTimeMillis()))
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
        lastExamCoins = serverCoins(result.coinsEarned, result.coinMultiplier, result.coinsBalance)
        lastExamQuestions = questions
        _lastExamResult.value = result
        if (result.nextCourseUnlocked) {
            try { refreshCourses() } catch (_: ApiException) { /* the map refreshes on its next screen entry */ }
        }
        return result
    }

    /** The Judge cases of a chapter. 404/403 until the chapter is finished. Offline, from the bundle (verdict only). */
    suspend fun getJudgeCases(courseId: Int): List<JudgeCase> {
        val cases = try {
            ApiClient.get<JudgeCourse>("/courses/$courseId/judge").cases
        } catch (e: ApiException) {
            if (e.status != 0) throw e
            loadBundle()?.judgeCases(courseId)?.takeIf { it.isNotEmpty() } ?: throw e
        }
        return cases.filter { it.options.size >= 2 && it.correctIndex >= 0 }.sortedBy { it.position }
    }

    /**
     * Sends a Judge answer. FULL costs 1 token (403 with field "tokens" when none are left); the token count in
     * [progress] is updated from the response, then courses and progress are refreshed for the new stars (best effort).
     */
    suspend fun answerJudge(caseId: Int, request: JudgeAnswerRequest): JudgeAnswerResponse {
        val body = request.copy(reasoning = request.reasoning?.trim()?.take(JUDGE_REASONING_MAX))
        val result = ApiClient.postSlow<JudgeAnswerRequest, JudgeAnswerResponse>("/judge/$caseId/answer", body)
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
        val list = _courses.value
        publish(if (list.none { it.id == course.id }) list + course else list.map { if (it.id == course.id) course else it })
        _progress.value = progress
        StudyLog.onProgress(progress)
    }

    private fun publish(list: List<Course>) {
        _courses.value = list
    }

    /** Best stars of a level on the current map, 0 if unknown. */
    fun knownBestStars(courseId: Int, levelId: Int): Int =
        _courses.value.firstOrNull { it.id == courseId }?.levels?.firstOrNull { it.id == levelId }?.stars ?: 0

    /**
     * The coins the server paid in an answer: the wallet takes its balance and the coin animation plays.
     * Also marks today as studied. Call after [progress] holds the progress after the play.
     */
    fun serverCoins(earned: Int?, multiplier: Double?, balance: Int?): CoinReward? {
        StudyLog.markStudiedToday()
        return CoinWallet.onServerCoins(earned, multiplier, balance, CoinRules.weeklyStreak(_progress.value?.streakCount ?: 0))
    }

    /** Offline: previews the coins for a queued star result until `/sync` sends the real balance. */
    fun previewCoins(previousBest: Int, newBest: Int): CoinReward? {
        StudyLog.markStudiedToday()
        return CoinWallet.preview(previousBest, newBest, _progress.value?.streakCount ?: 0)
    }

    /**
     * Forgets what is in memory (login, token expiry, jenjang change). The Room data (bundle, last copies and the
     * sync queue) stays, so results played offline survive logging in again; [onAccountLogin] wipes it when a
     * different account logs in, and [wipeLocal] on an explicit logout.
     */
    fun clear() {
        bundle = null
        contentChecked = false
        _courses.value = emptyList()
        _progress.value = null
        _lastExamResult.value = null
        lastExamQuestions = emptyList()
    }
}

@Serializable
data class LessonStepDto(
    val position: Int,
    val kind: String,
    // The server may send null for these text fields (e.g. mascotMessage in /content), so they are nullable here.
    val modeLabel: String? = null,
    val title: String? = null,
    val mascotMessage: String? = null,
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
            LessonStep(step.modeLabel.orEmpty(), step.title, step.mascotMessage.orEmpty(), content)
        },
    )
}
