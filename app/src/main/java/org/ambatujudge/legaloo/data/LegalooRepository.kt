package org.ambatujudge.legaloo.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
/** Which account the Room data belongs to (user id). Cleared on logout; the queue keeps its own owner per row. */
private const val KEY_OWNER = "owner"
/** Queued items the server refused for good, until the student dismisses the notice. */
private const val KEY_REJECTED = "rejected"
private const val MAX_REJECTED = 20

/** Longest Judge reasoning the app sends (the server also limits it). */
const val JUDGE_REASONING_MAX = 500

/**
 * Courses and progress for the logged-in user, shared by every screen.
 *
 * Room is the single source of truth: [courses], [progress] and [pendingCount] are read from Room and emit again
 * whenever it changes. The network only writes into Room (the refresh functions, answers to plays, `/sync`), so the
 * screens look the same online and offline. The course map is the last server copy with the results still waiting in
 * the sync queue laid over it ([mergeOffline]). Lessons played offline come from the `/content` bundle.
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
    private val rejectedSerializer = ListSerializer(RejectedResult.serializer())

    @Volatile private var bundle: ContentBundle? = null
    @Volatile private var contentChecked = false

    /** Lives as long as the app: keeps the Room observers below running for every screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Read-modify-write of the stored course list (a play's answer replaces one course in it). */
    private val coursesLock = Mutex()

    /** One `/sync` at a time (the worker and Home can both start one), so no event is sent twice at once. */
    private val syncLock = Mutex()

    private val _syncing = MutableStateFlow(false)
    /** True while the queue is being sent, for the sync status chip. */
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    /** The progress last written to Room, for code that needs it before [progress] emits it. */
    @Volatile private var latestProgress: UserProgress? = null

    /** A Room query once Room is open; [empty] until then (and in unit tests, where it never opens). */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> fromRoom(empty: T, query: (LocalDao) -> Flow<T>): Flow<T> =
        LocalStore.ready.flatMapLatest { store -> if (store == null) flowOf(empty) else query(store) }

    /** A stored server response, decoded again only when its JSON changed. Unreadable copies count as none. */
    private fun <T> stored(key: String, serializer: KSerializer<T>): Flow<T?> =
        fromRoom<CacheEntity?>(null) { it.observeCache(key) }
            .map { it?.json }
            .distinctUntilChanged()
            .map { text -> text?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } }

    /** The logged-in account's queue, oldest first. Empty while logged out; other accounts' rows are never shown. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun ownQueue(): Flow<List<PendingEventEntity>> =
        fromRoom<CacheEntity?>(null) { it.observeCache(KEY_OWNER) }
            .map { it?.json }
            .distinctUntilChanged()
            .flatMapLatest { owner ->
                if (owner == null) flowOf(emptyList<PendingEventEntity>()) else fromRoom(emptyList<PendingEventEntity>()) { it.observePending(owner) }
            }

    private val pendingEvents: StateFlow<List<PendingEventEntity>> =
        ownQueue().stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** How many results and profile changes are waiting to be sent (for the sync status and the logout warning). */
    val pendingCount: StateFlow<Int> = pendingEvents.map { it.size }.distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, 0)

    /** What the server refused for good, for the notice on Home ([dismissRejected] clears it). */
    val rejected: StateFlow<List<RejectedResult>> = stored(KEY_REJECTED, rejectedSerializer)
        .map { it.orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The course map: the last server copy in Room with the unsynced level results laid over it. */
    val courses: StateFlow<List<Course>> =
        combine(stored(KEY_COURSES, coursesSerializer), pendingEvents.map { it.toPendingLevels() }.distinctUntilChanged()) { list, pending ->
            mergeOffline(list.orEmpty(), pending)
        }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Streak, daily target, stars and tokens: the last server copy in Room, null when there is none yet. */
    val progress: StateFlow<UserProgress?> = stored(KEY_PROGRESS, UserProgress.serializer())
        .flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, null)

    private val _lastExamResult = MutableStateFlow<ExamResult?>(null)
    /** The latest graded exam, for the exam result screen. */
    val lastExamResult: StateFlow<ExamResult?> = _lastExamResult.asStateFlow()

    /** The questions of [lastExamResult], in order, so the review can show their text and options. */
    var lastExamQuestions: List<StepContent.Quiz> = emptyList()
        private set

    /** Coins paid for [lastExamResult], null when it earned no new stars. */
    var lastExamCoins: CoinReward? = null
        private set

    /**
     * `GET /courses` into Room ([courses] then shows it). Offline with a stored copy nothing happens: the map
     * already shows that copy plus the unsynced results. Throws when offline without a copy, or on a server error.
     */
    suspend fun refreshCourses() {
        try {
            saveCourses(ApiClient.get<List<Course>>("/courses"))
        } catch (e: ApiException) {
            if (!e.isOffline || cached(KEY_COURSES, coursesSerializer) == null) throw e
        }
    }

    /** `GET /me/progress` into Room ([progress] then shows it). Offline, the stored copy stays. */
    suspend fun refreshProgress() {
        try {
            val p = ApiClient.get<UserProgress>("/me/progress")
            saveProgress(p)
            StudyLog.onProgress(p)
        } catch (e: ApiException) {
            if (!e.isOffline || cached(KEY_PROGRESS, UserProgress.serializer()) == null) throw e
        }
    }

    /**
     * A lesson, read from the `/content` bundle in Room first (online or not, so a slow connection never makes the
     * student wait; the bundle is checked for updates once per session with its ETag). The server is asked only when
     * the bundle doesn't have the level yet, and for exams: their answer key is server-only, so they need a connection.
     */
    suspend fun getLesson(courseId: Int, levelId: Int): Lesson {
        val local = loadBundle()?.level(courseId, levelId)?.takeIf { it.unitKind != UnitKind.EXAM }
        if (local != null) return local.toLessonDto(courseId).toLesson()
        if (!Connectivity.online.value) throw offline()
        return ApiClient.get<LessonDto>("/courses/$courseId/levels/$levelId/lesson").toLesson()
    }

    private fun offline() = ApiException(ApiException.OFFLINE, ApiClient.NETWORK_ERROR)

    /** The logged-in account (user id), recorded at login. Null while logged out. */
    private suspend fun currentOwner(): String? = dao?.cache(KEY_OWNER)?.json

    /** Puts an item in the logged-in account's queue and schedules a sync. False when there is no Room or no account. */
    private suspend fun enqueue(item: (owner: String) -> PendingEventEntity): Boolean {
        val store = dao ?: return false
        val owner = currentOwner() ?: return false
        store.enqueue(item(owner))
        onQueued?.invoke()
        return true
    }

    /**
     * Reports a finished level and writes the server's answer (course and progress) into Room.
     * Without a connection the result is queued for `/sync` (same [CompleteRequest.clientId], so it can't count twice);
     * the queue is part of what [courses] shows, so the map updates by itself. Then null is returned and the caller
     * shows [localStars].
     */
    suspend fun completeLevel(courseId: Int, levelId: Int, request: CompleteRequest, localStars: Int = 0): CompleteResponse? {
        val body = request.copy(minutesSpent = request.minutesSpent.coerceIn(0, 60))
        // Known to be offline: queue at once instead of waiting for the connection to time out.
        if (Connectivity.online.value) {
            try {
                val result = ApiClient.post<CompleteRequest, CompleteResponse>("/courses/$courseId/levels/$levelId/complete", body)
                applyUpdate(result.course, result.progress)
                return result
            } catch (e: ApiException) {
                if (!e.isOffline) throw e
            }
        }
        val event = SyncEvent.levelComplete(courseId, levelId, body, playedAtNow())
        val queued = enqueue { owner ->
            PendingEventEntity(
                clientId = event.clientId, type = event.type, playedAt = event.playedAt,
                json = json.encodeToString(SyncEvent.serializer(), event),
                courseId = courseId, levelId = levelId, stars = localStars, createdAt = System.currentTimeMillis(),
                ownerId = owner,
            )
        }
        if (!queued) throw offline()
        return null
    }

    /** A Judge verdict played offline: queued for `/sync` (verdict only, at most 1 star). */
    suspend fun queueJudgeVerdict(caseId: Int, verdict: Int, clientId: String = java.util.UUID.randomUUID().toString()): Boolean {
        val event = SyncEvent.judgeVerdict(clientId, caseId, verdict, playedAtNow())
        return enqueue { owner ->
            PendingEventEntity(
                clientId = clientId, type = event.type, playedAt = event.playedAt,
                json = json.encodeToString(SyncEvent.serializer(), event), createdAt = System.currentTimeMillis(),
                ownerId = owner,
            )
        }
    }

    /**
     * A bio or border change made offline, waiting for `PATCH /me/profile`. One queue item per field
     * ([profileEditId]), so a newer change replaces an older one: last write wins.
     */
    suspend fun queueProfileEdit(field: String, request: ProfileUpdateRequest): Boolean = enqueue { owner ->
        PendingEventEntity(
            clientId = profileEditId(field, owner), type = PROFILE_UPDATE, playedAt = playedAtNow(),
            json = json.encodeToString(ProfileUpdateRequest.serializer(), request), createdAt = System.currentTimeMillis(),
            ownerId = owner,
        )
    }

    /** The field was just saved on the server directly: an older queued change for it must not overwrite it later. */
    suspend fun dropProfileEdit(field: String) {
        val owner = currentOwner() ?: return
        dao?.remove(listOf(profileEditId(field, owner)))
    }

    /** The profile changes still waiting, oldest first, so the wallet can show them over the server's copy. */
    suspend fun pendingProfileEdits(): List<ProfileUpdateRequest> {
        val store = dao ?: return emptyList()
        val owner = currentOwner() ?: return emptyList()
        return store.pending(owner).filter { it.type == PROFILE_UPDATE }
            .mapNotNull { runCatching { json.decodeFromString(ProfileUpdateRequest.serializer(), it.json) }.getOrNull() }
    }

    /**
     * Sends the queue to `POST /sync`, oldest first, [SYNC_BATCH] at a time. Courses/progress in Room are replaced by
     * the server's (which already include the applied events), then every answered event leaves the queue
     * (APPLIED, DUPLICATE, REJECTED). Returns how many are left.
     * Throws [ApiException] when the server can't be reached (the worker retries later).
     */
    suspend fun syncPending(): Int {
        val store = dao ?: return 0
        return syncLock.withLock {
            // Only the logged-in account's queue is sent (with its token); other accounts' rows wait for their login.
            val owner = currentOwner() ?: return@withLock 0
            _syncing.value = true
            try {
                sendProfileEdits(store, owner)
                sendQueue(store, owner)
            } finally {
                _syncing.value = false
            }
        }
    }

    private suspend fun sendQueue(store: LocalDao, owner: String): Int {
        while (true) {
            val batch = store.pending(owner).filter { it.type != PROFILE_UPDATE }.take(SYNC_BATCH)
            if (batch.isEmpty()) return store.pendingCount(owner)
            val events = batch.mapNotNull { runCatching { json.decodeFromString(SyncEvent.serializer(), it.json) }.getOrNull() }
            val unreadable = batch.map { it.clientId } - events.map { it.clientId }.toSet()
            if (unreadable.isNotEmpty()) {
                store.remove(unreadable)
                addRejected(unreadable.map { id -> RejectedResult(id, batch.first { it.clientId == id }.type, "Data di HP ini rusak dan tidak bisa dikirim.") })
            }
            if (events.isEmpty()) continue
            val response = ApiClient.post<SyncRequest, SyncResponse>("/sync", SyncRequest(events))
            val done = answeredIds(response.results)
            // The server's copy first, then the events leave the queue: the map never shows a level going back.
            saveCourses(response.courses)
            saveProgress(response.progress)
            StudyLog.onProgress(response.progress)
            // Refused for good (e.g. the level is locked): it leaves the queue, but the student is told.
            addRejected(rejectedResults(response.results) { id -> batch.firstOrNull { it.clientId == id }?.type })
            store.remove(done)
            // The server's balance replaces the coins previewed offline (no second animation).
            CoinWallet.onServerCoins(null, null, response.coinsBalance, CoinRules.weeklyStreak(response.progress.streakCount), animate = false)
            if (done.isEmpty()) return store.pendingCount(owner) // nothing moved: stop instead of looping
        }
    }

    /**
     * Sends the queued bio/border changes with `PATCH /me/profile`. No connection or a server error: throws, and they
     * stay queued for the next try. Refused (e.g. a border not owned): dropped, the student is told, and the wallet
     * shows the server's values again.
     */
    private suspend fun sendProfileEdits(store: LocalDao, owner: String) {
        for (item in store.pending(owner).filter { it.type == PROFILE_UPDATE }) {
            val request = runCatching { json.decodeFromString(ProfileUpdateRequest.serializer(), item.json) }.getOrNull()
            if (request != null) {
                try {
                    CoinWallet.onServerWallet(ApiClient.patch<ProfileUpdateRequest, WalletDto>(GamificationApi.PROFILE, request))
                } catch (e: ApiException) {
                    if (e.isOffline || e.status == 401 || e.status >= 500) throw e
                    addRejected(listOf(RejectedResult(item.clientId, PROFILE_UPDATE, e.detail)))
                    store.removeIfUnchanged(item.clientId, item.json)
                    try { CoinWallet.refresh() } catch (_: ApiException) { /* shown on the next refresh */ }
                    continue
                }
            }
            // A newer change made while this one was sending stays queued.
            store.removeIfUnchanged(item.clientId, item.json)
        }
    }

    private suspend fun addRejected(new: List<RejectedResult>) {
        if (new.isEmpty()) return
        val store = dao ?: return
        val all = (cached(KEY_REJECTED, rejectedSerializer).orEmpty() + new).takeLast(MAX_REJECTED)
        store.saveCache(CacheEntity(KEY_REJECTED, json.encodeToString(rejectedSerializer, all), System.currentTimeMillis()))
    }

    /** The student read the notice about refused results. */
    suspend fun dismissRejected() {
        dao?.removeCache(KEY_REJECTED)
    }

    /** The unsynced level results, for the offline map. */
    private fun List<PendingEventEntity>.toPendingLevels(): List<PendingLevel> =
        filter { it.type == SyncEvent.LEVEL_COMPLETE && it.courseId != null && it.levelId != null }
            .map { PendingLevel(it.courseId!!, it.levelId!!, it.stars) }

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

    /**
     * Called on login/register before anything is shown. If the stored data belongs to another account it is wiped
     * first (and awaited), so nobody sees or syncs someone else's results. The same account keeps its queue.
     */
    suspend fun onAccountLogin(userId: String) {
        val store = dao ?: return
        val owner = store.cache(KEY_OWNER)?.json
        // Another account's cached copies go; its queue stays in Room under its own id, hidden and unsent.
        if (belongsToAnotherAccount(owner, userId)) clearCopies(store)
        store.saveCache(CacheEntity(KEY_OWNER, userId, System.currentTimeMillis()))
        store.adoptUnowned(userId)
    }

    /** True when an account is recorded for the Room data (logged in since owners were recorded). */
    suspend fun hasOwner(): Boolean = currentOwner() != null

    /** A session from before owners were recorded: record it now, so results played offline can be queued. */
    suspend fun recordOwnerIfMissing(userId: String) {
        if (dao != null && !hasOwner()) onAccountLogin(userId)
    }

    /**
     * Logout: the cached copies and the bundle go, and the account is forgotten. Its queue is NOT deleted: the rows
     * keep their owner and are sent when this account logs in again, so logging out offline loses nothing.
     */
    suspend fun onLogout() {
        dao?.let { clearCopies(it) }
        clear()
    }

    /** Account deleted: its queue is thrown away (on purpose: the account no longer exists), and every copy too. */
    suspend fun wipeAccount() {
        val store = dao
        if (store != null) {
            currentOwner()?.let { store.clearQueue(it) }
            clearCopies(store)
        }
        clear()
    }

    /** The jenjang changed: the course list and the bundle belonged to the old one. */
    suspend fun forgetCourses() {
        dao?.removeCache(KEY_COURSES)
        dao?.clearBundle()
        clear()
    }

    /** Cached courses/progress, the owner record, refused-result notices and the bundle. Never the queue. */
    private suspend fun clearCopies(store: LocalDao) {
        store.clearCache()
        store.clearBundle()
        latestProgress = null
    }

    private suspend fun <T> cached(key: String, serializer: KSerializer<T>): T? =
        dao?.cache(key)?.let { runCatching { json.decodeFromString(serializer, it.json) }.getOrNull() }

    private suspend fun saveCourses(list: List<Course>) = coursesLock.withLock { writeCourses(list) }

    /** Call while holding [coursesLock]. */
    private suspend fun writeCourses(list: List<Course>) {
        dao?.saveCache(CacheEntity(KEY_COURSES, json.encodeToString(coursesSerializer, list), System.currentTimeMillis()))
    }

    private suspend fun saveProgress(p: UserProgress) {
        latestProgress = p
        dao?.saveCache(CacheEntity(KEY_PROGRESS, json.encodeToString(UserProgress.serializer(), p), System.currentTimeMillis()))
    }

    /** Changes the stored progress (e.g. the token count from a Judge answer). Nothing stored: nothing to change. */
    private suspend fun updateProgress(change: (UserProgress) -> UserProgress) {
        val current = cached(KEY_PROGRESS, UserProgress.serializer()) ?: return
        saveProgress(change(current))
    }

    /**
     * Sends a chapter exam to be graded (needs a connection: the answer key is server-only).
     * [answers] holds one chosen option index per question, null when skipped.
     * Passing can open the next chapter, so the whole course list is refreshed afterwards (best effort).
     */
    suspend fun submitExam(courseId: Int, levelId: Int, answers: List<Int?>, minutesSpent: Int, questions: List<StepContent.Quiz> = emptyList()): ExamResult {
        if (!Connectivity.online.value) throw offline() // the answers stay on screen; no point waiting for a timeout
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
        // Online, the server's list (it carries this student's stars); known offline, the bundle without waiting.
        val cases = try {
            if (!Connectivity.online.value) throw offline()
            ApiClient.get<JudgeCourse>("/courses/$courseId/judge").cases
        } catch (e: ApiException) {
            if (!e.isOffline) throw e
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
        // Known offline: answer at once, so a verdict-only play is queued without waiting for a timeout.
        if (!Connectivity.online.value) throw offline()
        val result = ApiClient.postSlow<JudgeAnswerRequest, JudgeAnswerResponse>("/judge/$caseId/answer", body)
        updateProgress { it.copy(tokensLeft = result.tokensLeft, tokensMax = result.tokensMax) }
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
    suspend fun markNoTokens() = updateProgress { it.copy(tokensLeft = 0) }

    /** A play's answer: its course replaces the stored one (or is added), and its progress is stored. */
    private suspend fun applyUpdate(course: Course, progress: UserProgress) {
        coursesLock.withLock {
            val list = cached(KEY_COURSES, coursesSerializer).orEmpty()
            writeCourses(if (list.none { it.id == course.id }) list + course else list.map { if (it.id == course.id) course else it })
        }
        saveProgress(progress)
        StudyLog.onProgress(progress)
    }

    /** Best stars of a level on the current map, 0 if unknown. */
    fun knownBestStars(courseId: Int, levelId: Int): Int =
        courses.value.firstOrNull { it.id == courseId }?.levels?.firstOrNull { it.id == levelId }?.stars ?: 0

    /**
     * The coins the server paid in an answer: the wallet takes its balance and the coin animation plays.
     * Also marks today as studied. Call after [progress] holds the progress after the play.
     */
    fun serverCoins(earned: Int?, multiplier: Double?, balance: Int?): CoinReward? {
        StudyLog.markStudiedToday()
        return CoinWallet.onServerCoins(earned, multiplier, balance, CoinRules.weeklyStreak(currentStreak()))
    }

    /** Offline: previews the coins for a queued star result until `/sync` sends the real balance. */
    fun previewCoins(previousBest: Int, newBest: Int): CoinReward? {
        StudyLog.markStudiedToday()
        return CoinWallet.preview(previousBest, newBest, currentStreak())
    }

    /** Room emits a write a moment later, so the progress just written wins over [progress]. */
    private fun currentStreak(): Int = (latestProgress ?: progress.value)?.streakCount ?: 0

    /**
     * Forgets what is in memory (login, token expiry). The Room data (bundle, last copies and the sync queue) stays,
     * so the same account sees its map at once and results played offline survive logging in again;
     * [onAccountLogin] clears the copies when a different account logs in, [onLogout] on logout (the queue stays),
     * and [wipeAccount] everything of a deleted account.
     */
    fun clear() {
        bundle = null
        contentChecked = false
        latestProgress = null
        _lastExamResult.value = null
        lastExamQuestions = emptyList()
        lastExamCoins = null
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
