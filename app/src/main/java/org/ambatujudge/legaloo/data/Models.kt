package org.ambatujudge.legaloo.data

import kotlinx.serialization.Serializable

@Serializable enum class LevelState { COMPLETED, ACTIVE, LOCKED }
@Serializable enum class LevelType { LESSON, PRACTICE }

@Serializable
data class LevelNode(
    val id: Int,
    val type: LevelType,
    val state: LevelState,
    val title: String = "",
    /** Best result, 1..3 once completed, 0 before. */
    val stars: Int = 0,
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
    /** Sum of the levels' best stars; [maxStars] is 3 x levels. */
    val stars: Int = 0,
    val maxStars: Int = 0,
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

@Serializable data class RegisterRequest(val name: String, val email: String, val password: String)
@Serializable data class LoginRequest(val email: String, val password: String)
@Serializable data class User(val id: String, val name: String, val email: String)
@Serializable data class AuthResponse(val token: String, val user: User)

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
@Serializable data class CompleteResponse(val course: Course, val progress: UserProgress, val stars: Int = 0, val bestStars: Int = 0)

// ---- Lesson ----

/** A lesson with its steps already parsed by `kind`. Steps of an unknown kind are dropped. */
data class Lesson(val courseId: Int, val levelId: Int, val type: LevelType, val title: String, val steps: List<LessonStep>)

data class LessonStep(val modeLabel: String, val title: String?, val mascotMessage: String, val content: StepContent)

sealed interface StepContent {
    @Serializable data class Read(val paragraphs: List<String> = emptyList()) : StepContent
    @Serializable data class Examples(val examples: List<Example> = emptyList()) : StepContent
    @Serializable data class Quiz(
        val question: String,
        val options: List<QuizOption>,
        val feedbackCorrect: String = "",
        val feedbackWrong: String = "",
    ) : StepContent

    /**
     * Interactive question: drag [item] onto one of [zones]. The zone's [DragZone.reaction] picks the animation
     * that plays after the drop. [scene] picks the background drawn by the app (e.g. "CROSSING_STREET").
     * All coordinates are fractions (0..1) of the scene; item start is its feet (bottom-center).
     * Not sent by the backend yet; the app supports it ahead of time.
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
@Serializable data class QuizOption(val text: String, val correct: Boolean)
