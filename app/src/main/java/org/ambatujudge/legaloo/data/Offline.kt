package org.ambatujudge.legaloo.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// ---- GET /content ----

/** Everything of the user's jenjang needed to play offline. It holds no progress. */
@Serializable
data class ContentBundle(val version: String = "", val courses: List<BundleCourse> = emptyList()) {
    fun level(courseId: Int, levelId: Int): BundleLevel? = courses.firstOrNull { it.id == courseId }?.levels?.firstOrNull { it.id == levelId }

    fun judgeCases(courseId: Int): List<JudgeCase> = courses.firstOrNull { it.id == courseId }?.judgeCases.orEmpty()

    /** Every picture the lessons use (IMAGE steps and illustrated quiz questions), to prefetch into Coil's cache. */
    fun imageUrls(): List<String> = courses.flatMap { c -> c.levels.flatMap { l -> l.steps } }
        .filter { it.kind == "IMAGE" || it.kind == "QUIZ" }
        .mapNotNull { (it.content["imageUrl"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        .distinct()
}

@Serializable
data class BundleCourse(
    val id: Int,
    val number: Int = 0,
    val title: String = "",
    val unitLabel: String = "",
    val levels: List<BundleLevel> = emptyList(),
    val judgeCases: List<JudgeCase> = emptyList(),
)

@Serializable
data class BundleLevel(
    val id: Int,
    val type: LevelType,
    val title: String = "",
    val unitKind: UnitKind? = null,
    val steps: List<LessonStepDto> = emptyList(),
) {
    internal fun toLessonDto(courseId: Int) = LessonDto(courseId, id, type, title, steps, unitKind, exam = null)
}

// ---- POST /sync ----

/**
 * One queued result. `type` is LEVEL_COMPLETE (course/level fields) or JUDGE_VERDICT (case/verdict).
 * Null fields are left out of the JSON.
 */
@Serializable
data class SyncEvent(
    val type: String,
    val clientId: String,
    val playedAt: String,
    val courseId: Int? = null,
    val levelId: Int? = null,
    val attempts: Int? = null,
    val correctCount: Int? = null,
    val hintsUsed: Int? = null,
    val minutesSpent: Int? = null,
    val caseId: Int? = null,
    val verdict: Int? = null,
) {
    companion object {
        const val LEVEL_COMPLETE = "LEVEL_COMPLETE"
        const val JUDGE_VERDICT = "JUDGE_VERDICT"

        fun levelComplete(courseId: Int, levelId: Int, request: CompleteRequest, playedAt: String) = SyncEvent(
            type = LEVEL_COMPLETE, clientId = request.clientId, playedAt = playedAt, courseId = courseId, levelId = levelId,
            attempts = request.attempts, correctCount = request.correctCount,
            hintsUsed = request.hintsUsed.takeIf { it > 0 }, minutesSpent = request.minutesSpent.coerceIn(0, 60),
        )

        fun judgeVerdict(clientId: String, caseId: Int, verdict: Int, playedAt: String) =
            SyncEvent(type = JUDGE_VERDICT, clientId = clientId, playedAt = playedAt, caseId = caseId, verdict = verdict)
    }
}

@Serializable data class SyncRequest(val events: List<SyncEvent>)

@Serializable data class SyncResult(
    val clientId: String,
    val status: String,
    val stars: Int? = null,
    val coinsEarned: Int? = null,
    val coinMultiplier: Double? = null,
    val detail: String? = null,
)

/** [coinsBalance] replaces the coins previewed offline. */
@Serializable data class SyncResponse(
    val results: List<SyncResult> = emptyList(),
    val courses: List<Course>,
    val progress: UserProgress,
    val coinsBalance: Int? = null,
)

/** At most this many events per `POST /sync`. */
const val SYNC_BATCH = 100

/** When it was played, with the device's offset, e.g. `2026-12-02T09:15:00+07:00` (minutes count on that WIB day). */
fun playedAtNow(now: OffsetDateTime = OffsetDateTime.now()): String =
    now.truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

/**
 * Events the server answered for: APPLIED, DUPLICATE (already applied) and REJECTED (will never apply)
 * all leave the queue. Anything it didn't answer for stays and is sent again.
 */
fun answeredIds(results: List<SyncResult>): List<String> =
    results.filter { it.status == "APPLIED" || it.status == "DUPLICATE" || it.status == "REJECTED" }.map { it.clientId }

// ---- Profile changes made offline ----

/** Queue type of a bio/border change. Not part of `/sync`: it is sent with `PATCH /me/profile`. */
const val PROFILE_UPDATE = "PROFILE_UPDATE"
const val PROFILE_FIELD_BIO = "bio"
const val PROFILE_FIELD_BORDER = "border"

/**
 * Queue key of a profile change: one per field and account, so a newer change replaces the older one
 * (last write wins), and sending it twice is harmless (PATCH sets the value, it doesn't add).
 */
fun profileEditId(field: String, owner: String): String = "profile:$field:$owner"

/** The wallet as the server sent it, with the profile changes still waiting in the queue laid over it (in order). */
fun WalletState.withEdits(edits: List<ProfileUpdateRequest>): WalletState = edits.fold(this) { state, edit ->
    val bordered = when {
        edit.clearBorder -> state.copy(equippedBorder = null)
        edit.equippedBorder != null -> state.copy(equippedBorder = edit.equippedBorder)
        else -> state
    }
    if (edit.bio != null) bordered.copy(bio = edit.bio) else bordered
}

// ---- Rejected results ----

/** A queued item the server refused for good. Shown on Home until the student dismisses it. */
@Serializable
data class RejectedResult(val clientId: String, val type: String, val detail: String = "")

/** The REJECTED answers of a `/sync`, with the type of what was sent ([typeOf] looks it up by clientId). */
fun rejectedResults(results: List<SyncResult>, typeOf: (String) -> String?): List<RejectedResult> =
    results.filter { it.status == "REJECTED" }
        .map { RejectedResult(it.clientId, typeOf(it.clientId).orEmpty(), it.detail.orEmpty()) }

/** The notice line, e.g. "Hasil level yang dimainkan offline ditolak server: Level masih terkunci". */
fun rejectedMessage(result: RejectedResult): String {
    val what = when (result.type) {
        SyncEvent.LEVEL_COMPLETE -> "Hasil level yang dimainkan offline"
        SyncEvent.JUDGE_VERDICT -> "Putusan Mode Hakim yang dimainkan offline"
        PROFILE_UPDATE -> "Perubahan profil yang dibuat offline"
        else -> "Data yang dibuat offline"
    }
    return if (result.detail.isBlank()) "$what ditolak server." else "$what ditolak server: ${result.detail}"
}

/**
 * Whether the data stored on the device belongs to a different account than the one logging in ([owner] null =
 * unknown, e.g. stored before owners were recorded: kept). Same account = kept, so its offline queue survives re-login.
 */
fun belongsToAnotherAccount(owner: String?, userId: String): Boolean = owner != null && owner != userId

// ---- Offline lock state ----

/** A level finished offline and not synced yet, with the stars shown for it. */
data class PendingLevel(val courseId: Int, val levelId: Int, val stars: Int)

/**
 * The course map while offline: the cached `GET /courses` plus what was played and not synced.
 * A pending level counts as completed (best stars kept); inside each chapter a level opens once
 * the one before it is completed. Chapters never open offline: that needs a passed exam, which needs a connection.
 */
fun mergeOffline(courses: List<Course>, pending: List<PendingLevel>): List<Course> {
    if (pending.isEmpty()) return courses
    return courses.map { course ->
        val mine = pending.filter { it.courseId == course.id }
        if (mine.isEmpty()) return@map course
        // In order: a pending result counts on a level that was open, or that the previous result just opened.
        val merged = mutableListOf<LevelNode>()
        course.levels.forEachIndexed { i, level ->
            val played = mine.filter { it.levelId == level.id }
            val reachable = level.state != LevelState.LOCKED || (i > 0 && merged[i - 1].state == LevelState.COMPLETED)
            merged += if (played.isNotEmpty() && reachable) level.copy(state = LevelState.COMPLETED, stars = maxOf(level.stars, played.maxOf { it.stars })) else level
        }
        val levels = reopen(merged)
        val completed = levels.count { it.state == LevelState.COMPLETED }
        course.copy(
            levels = levels,
            progress = if (levels.isEmpty()) course.progress else completed / levels.size.toFloat(),
            stars = levels.sumOf { it.stars },
        )
    }
}

/** Recomputes ACTIVE/LOCKED after completions: the first unfinished level after a completed one is ACTIVE. */
private fun reopen(levels: List<LevelNode>): List<LevelNode> {
    var activeGiven = false
    return levels.mapIndexed { i, level ->
        when {
            level.state == LevelState.COMPLETED -> level
            activeGiven -> if (level.state == LevelState.ACTIVE) level.copy(state = LevelState.LOCKED) else level
            level.state == LevelState.ACTIVE -> { activeGiven = true; level }
            i > 0 && levels[i - 1].state == LevelState.COMPLETED -> { activeGiven = true; level.copy(state = LevelState.ACTIVE) }
            else -> level
        }
    }
}
