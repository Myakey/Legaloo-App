package org.ambatujudge.legaloo.data

import kotlinx.serialization.Serializable

@Serializable enum class LevelState { COMPLETED, ACTIVE, LOCKED }
@Serializable enum class LevelType { LESSON, PRACTICE }

/** The account's education level (jenjang). Chosen at registration and fixed after that. */
@Serializable
enum class EducationLevel(val label: String) {
    SD("Sekolah Dasar"),
    SMP("Sekolah Menengah Pertama"),
    SMA("Sekolah Menengah Atas"),
}

/**
 * What a level is within a chapter's 5 units. Material units (1, 2, 4) give no stars,
 * unit 3 is a quiz with the PRACTICE rule, and unit 5 is the exam graded by the server.
 */
@Serializable
enum class UnitKind {
    INTRO, ILLUSTRATED, QUIZ, ADVANCED, EXAM,

    /** Drag-and-drop practice (games only), stars by the PRACTICE rule. Added before the exam of SD bab 1. */
    PRACTICE;

    /** Only the quiz, the practice level and the exam give stars. */
    val givesStars: Boolean get() = this == QUIZ || this == PRACTICE || this == EXAM
}

@Serializable
data class LevelNode(
    val id: Int,
    val type: LevelType,
    val state: LevelState,
    val title: String = "",
    /** Best result, 1..3 once completed, 0 before. Always 0 for material units. */
    val stars: Int = 0,
    /** Null for old content without units. */
    val unitKind: UnitKind? = null,
    /** EXAM only: the recorded score (the first attempt), null before any attempt. */
    val examScore: Int? = null,
)

@Serializable
data class Course(
    val id: Int,
    val number: Int,
    val title: String,
    val progress: Float,
    val unitLabel: String,
    val isCurrent: Boolean,
    val levels: List<LevelNode>,
    /** Sum of the levels' best stars; [maxStars] is 3 x levels that give stars (6 per chapter). */
    val stars: Int = 0,
    val maxStars: Int = 0,
    /** "SD", "SMP" or "SMA"; null for old content. Kept as text so an unknown value can't break parsing. */
    val educationLevel: String? = null,
    val objectives: List<String> = emptyList(),
    val legalBasis: List<String> = emptyList(),
    /** Every level is completed and the course has Judge cases. */
    val judgeUnlocked: Boolean = false,
    val judgeStars: Int = 0,
    val judgeMaxStars: Int = 0,
) {
    /**
     * The unit the learner is on: the first level not completed yet (each level is one unit), 1-based.
     * Null when every level is completed or the course has no levels.
     */
    val activeUnit: Int? get() = levels.indexOfFirst { it.state != LevelState.COMPLETED }.takeIf { it >= 0 }?.plus(1)

    /**
     * Header label built from the levels, so it always matches this course and its progress.
     * The server's [unitLabel] is a static admin field that doesn't follow progress, so it isn't shown.
     */
    val progressLabel: String get() {
        val unit = activeUnit
        return when {
            levels.isEmpty() -> "BAB $number"
            unit == null -> "BAB $number · SELESAI"
            else -> "BAB $number · UNIT $unit/${levels.size}"
        }
    }
}

@Serializable
data class StudyDay(val label: String, val completed: Boolean)

@Serializable
data class UserProgress(
    val userName: String,
    val streakCount: Int,
    val minutesStudied: Int,
    val dailyGoalMinutes: Int,
    val week: List<StudyDay>,
    val currentCourseId: Int,
    val currentUnitNumber: Int,
    /** Level stars plus Judge stars (the leaderboard number). */
    val totalStars: Int = 0,
    /** Token Hakim left today (WIB) out of [tokensMax]. */
    val tokensLeft: Int = 0,
    val tokensMax: Int = 0,
)

// ---- Auth ----

@Serializable data class RegisterRequest(val name: String, val email: String, val password: String, val educationLevel: EducationLevel)
@Serializable data class LoginRequest(val email: String, val password: String)
/** `DELETE /me` body: the account's password, checked again before deleting. */
@Serializable data class DeleteAccountRequest(val password: String)
/** [educationLevel] is null for accounts made before jenjang existed; they must pick one first. */
@Serializable data class User(val id: String, val name: String, val email: String, val educationLevel: EducationLevel? = null)
@Serializable data class AuthResponse(val token: String, val user: User)
@Serializable data class EducationLevelRequest(val educationLevel: EducationLevel)

/** `GET /me`. */
@Serializable data class MeResponse(
    val id: String,
    val name: String,
    val email: String,
    val educationLevel: EducationLevel? = null,
    val dailyGoalMinutes: Int = 0,
    val role: String = "",
)

// ---- Level completion ----

/**
 * Raw result of one play; the server computes the stars. LESSON sends [attempts], PRACTICE sends [correctCount].
 * [clientId] makes a resend (after a timeout or a retry) count only once.
 */
@Serializable data class CompleteRequest(
    val minutesSpent: Int,
    val clientId: String,
    val attempts: Int? = null,
    val correctCount: Int? = null,
    val hintsUsed: Int = 0,
)

/** [stars] is this play's result (result screen); [bestStars] is the kept best (level map). */
@Serializable data class CompleteResponse(
    val course: Course,
    val progress: UserProgress,
    val stars: Int = 0,
    val bestStars: Int = 0,
    // Coins paid for this result (server-computed); null from a server without coins.
    val coinsEarned: Int? = null,
    val coinMultiplier: Double? = null,
    val coinsBalance: Int? = null,
)

// ---- Lesson ----

/**
 * A lesson with its steps already parsed by `kind`. Steps of an unknown kind are dropped.
 * [exam] is set for EXAM levels, whose quiz options come without `correct` (the key stays on the server).
 */
data class Lesson(
    val courseId: Int,
    val levelId: Int,
    val type: LevelType,
    val title: String,
    val steps: List<LessonStep>,
    val unitKind: UnitKind? = null,
    val exam: ExamInfo? = null,
)

/** Exam state of an EXAM level. [recordedScore] is the first attempt and never changes. */
@Serializable data class ExamInfo(
    val recordedScore: Int? = null,
    val attemptCount: Int = 0,
    val passed: Boolean = false,
    val passingScore: Int = 70,
    val questionCount: Int = 0,
)

data class LessonStep(val modeLabel: String, val title: String?, val mascotMessage: String, val content: StepContent)

sealed interface StepContent {
    @Serializable data class Read(val paragraphs: List<String> = emptyList(), val keyPoints: List<String> = emptyList()) : StepContent

    /** An illustration (`IMAGE`), loaded from [imageUrl]. [alt] is the description for screen readers. */
    @Serializable data class Image(val imageUrl: String, val caption: String = "", val alt: String = "") : StepContent

    /** A worked case (`CASE`): the story, the analysis points, then the solution. */
    @Serializable data class Case(val story: String, val analysis: List<String> = emptyList(), val solution: String = "") : StepContent
    @Serializable data class Examples(val examples: List<Example> = emptyList()) : StepContent
    @Serializable data class Quiz(
        val question: String,
        val options: List<QuizOption>,
        val feedbackCorrect: String = "",
        val feedbackWrong: String = "",
        /** BASIC, ILLUSTRATION or ANALYSIS. */
        val category: String? = null,
        val imageUrl: String? = null,
        /** Why the right answer is right. Not sent for exam questions before they are graded. */
        val explanation: String? = null,
    ) : StepContent

    /**
     * Interactive question: drag [item] onto one of [zones]. The zone's [DragZone.reaction] picks the animation
     * that plays after the drop. [scene] picks the background drawn by the app (e.g. "CROSSING_STREET").
     * All coordinates are fractions (0..1) of the scene; item start is its feet (bottom-center).
     */
    @Serializable data class Drag(
        val question: String,
        val scene: String = "",
        val item: DragItem,
        val zones: List<DragZone>,
        val feedbackCorrect: String = "",
        val feedbackWrong: String = "",
    ) : StepContent

    /**
     * Spot the difference (`SPOT`, MODE MAIN). The app draws [scene] twice: the first picture follows the rules
     * everywhere, the second draws every listed [differences] spot in its rule-breaking version.
     * Correct when every difference is found with at most [maxMistakes] wrong taps.
     */
    @Serializable data class Spot(
        val instruction: String = "",
        val scene: String,
        val differences: List<SpotDifference>,
        val maxMistakes: Int = 3,
        val feedbackCorrect: String = "",
        val feedbackWrong: String = "",
    ) : StepContent
}

/** [spot] is a key the app draws itself (e.g. `RIDER_HELMET`); see `SpotQuizStep.kt`. */
@Serializable data class SpotDifference(val spot: String, val label: String, val explanation: String = "")

@Serializable data class DragItem(val id: String, val label: String = "", val startX: Float, val startY: Float)
@Serializable data class DragZone(
    val id: String,
    val label: String = "",
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val correct: Boolean = false,
    val reaction: String = "",
) {
    fun contains(px: Float, py: Float) = px in x..(x + w) && py in y..(y + h)
}

@Serializable data class Example(val label: String, val tone: String, val caption: String, val illustration: String? = null)
/** [correct] is missing for exam questions, so it defaults to false. */
@Serializable data class QuizOption(val text: String, val correct: Boolean = false)

// ---- Chapter exam (unit 5) ----

/** One answer per question, in order: the chosen option index, or null when skipped. */
@Serializable data class ExamSubmitRequest(val answers: List<Int?>, val minutesSpent: Int = 0)

/**
 * The graded exam. [score] is this attempt; [recordedScore] is the first attempt (it never changes).
 * [examPassed] is true once any attempt reached [passingScore], which opens the next chapter.
 * [stars] come from the first passing attempt and stay fixed; [bestStars] is what the level map shows.
 */
@Serializable data class ExamResult(
    val score: Int,
    val correctCount: Int,
    val total: Int,
    val passingScore: Int = 70,
    val attemptNumber: Int = 1,
    val isFirstAttempt: Boolean = false,
    val recordedScore: Int,
    val passed: Boolean,
    val examPassed: Boolean,
    val nextCourseUnlocked: Boolean = false,
    val stars: Int = 0,
    val bestStars: Int = 0,
    val review: List<ExamReviewItem> = emptyList(),
    val course: Course,
    val progress: UserProgress,
    val coinsEarned: Int? = null,
    val coinMultiplier: Double? = null,
    val coinsBalance: Int? = null,
)

@Serializable data class ExamReviewItem(
    val position: Int,
    val selectedIndex: Int? = null,
    val correctIndex: Int,
    val correct: Boolean,
    val explanation: String? = null,
)

// ---- Judge Mode ("Jadi Hakim") ----

/** The cases of one chapter. They open once every level of the chapter is completed ([Course.judgeUnlocked]). */
@Serializable data class JudgeCourse(val courseId: Int, val cases: List<JudgeCase> = emptyList())

/**
 * A short scenario with 4 possible verdicts. The verdict is graded in the app ([JudgeOption.correct]);
 * the reasoning is graded by the server against [keyPointCount] hidden key points.
 */
@Serializable data class JudgeCase(
    val id: Int,
    val position: Int = 0,
    val title: String,
    val scenario: String,
    val options: List<JudgeOption>,
    /** Why the right verdict is right; shown after the verdict is checked. */
    val explanation: String = "",
    val keyPointCount: Int = 0,
    /** Best stars so far, 0–3 (a verdict-only play gives at most 1). */
    val bestStars: Int = 0,
) {
    val correctIndex: Int get() = options.indexOfFirst { it.correct }
}

@Serializable data class JudgeOption(val text: String, val correct: Boolean = false)

/** FULL grades the reasoning too and costs 1 Token Hakim. VERDICT_ONLY is free and gives at most 1 star. */
@Serializable enum class JudgeMode { FULL, VERDICT_ONLY }

@Serializable data class JudgeAnswerRequest(val verdict: Int, val mode: JudgeMode = JudgeMode.FULL, val reasoning: String? = null)

/**
 * [graded] is false when the reasoning wasn't graded (verdict-only, or the AI is down: then [note] says so and no
 * token is spent). [points] lists the key points with whether the answer covered them; empty without AI grading.
 */
@Serializable data class JudgeAnswerResponse(
    val stars: Int,
    val bestStars: Int = 0,
    val verdictCorrect: Boolean,
    val graded: Boolean = false,
    val pointsCovered: Int = 0,
    val points: List<KeyPointResult> = emptyList(),
    val feedback: String = "",
    val note: String? = null,
    val tokensLeft: Int = 0,
    val tokensMax: Int = 0,
    val coinsEarned: Int? = null,
    val coinMultiplier: Double? = null,
    val coinsBalance: Int? = null,
)

@Serializable data class KeyPointResult(val text: String, val covered: Boolean)

// ---- Leaderboard ----

/** One global, all-time board by total stars. Names are "Budi S." (first name + initial), never email or photo. */
@Serializable data class Leaderboard(val entries: List<LeaderboardEntry> = emptyList(), val me: LeaderboardMe)

@Serializable data class LeaderboardEntry(val rank: Int, val displayName: String, val totalStars: Int, val isMe: Boolean = false)

/** [rank] is null until the user has a first star. */
@Serializable data class LeaderboardMe(val rank: Int? = null, val displayName: String, val totalStars: Int = 0) {
    /** Ranked, but not in the top list: shown below it. */
    fun isOutside(entries: List<LeaderboardEntry>): Boolean = rank != null && entries.none { it.isMe }
}

/** The last board the app got, kept for offline viewing. [savedAt] is epoch millis. */
data class CachedLeaderboard(val board: Leaderboard, val savedAt: Long)
