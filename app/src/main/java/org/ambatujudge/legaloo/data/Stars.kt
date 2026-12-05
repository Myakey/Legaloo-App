package org.ambatujudge.legaloo.data

/**
 * The star rules from the backend, mirrored so the result screen works before the server answers.
 * The server recomputes them and its number is the one stored.
 */
object Stars {
    /** LESSON: 3 stars right on the 1st try, 2 on the 2nd, 1 after more tries. */
    fun forLesson(attempts: Int, hintsUsed: Int = 0): Int =
        capForHints(when { attempts <= 1 -> 3; attempts == 2 -> 2; else -> 1 }, hintsUsed)

    /** PRACTICE (3 challenges): 3/3 → 3 stars, 2/3 → 2, 0–1 → 1. */
    fun forPractice(correctCount: Int, hintsUsed: Int = 0): Int =
        capForHints(when { correctCount >= 3 -> 3; correctCount == 2 -> 2; else -> 1 }, hintsUsed)

    /**
     * A non-exam level's stars from one play. With a [unitKind], material units (INTRO, ILLUSTRATED, ADVANCED)
     * give 0 and the quiz unit uses the PRACTICE rule. Old content without a unit falls back to its [type].
     * The exam is graded by the server; see [forExam].
     */
    fun forLevel(type: LevelType, unitKind: UnitKind?, attempts: Int, correctCount: Int, hintsUsed: Int = 0): Int = when (unitKind) {
        UnitKind.INTRO, UnitKind.ILLUSTRATED, UnitKind.ADVANCED -> 0
        UnitKind.QUIZ, UnitKind.PRACTICE -> forPractice(correctCount, hintsUsed)
        UnitKind.EXAM -> 0
        null -> if (type == LevelType.PRACTICE) forPractice(correctCount, hintsUsed) else forLesson(attempts, hintsUsed)
    }

    /** EXAM, from the first passing attempt's score: ≥ 90 → 3, ≥ 80 → 2, ≥ 70 → 1, not passed (or none) → 0. */
    fun forExam(firstPassingScore: Int?): Int = when {
        firstPassingScore == null -> 0
        firstPassingScore >= 90 -> 3
        firstPassingScore >= 80 -> 2
        firstPassingScore >= 70 -> 1
        else -> 0
    }

    /** Judge case played without reasoning (offline or no tokens): right verdict → 1 star, wrong → 0. */
    fun forJudgeVerdictOnly(verdictCorrect: Boolean): Int = if (verdictCorrect) 1 else 0

    /** Using any hint caps a level at 2 stars. */
    private fun capForHints(stars: Int, hintsUsed: Int) = if (hintsUsed > 0) minOf(stars, 2) else stars
}

/**
 * Scenes and reactions the app can draw for `DRAG` steps. A step using an unknown scene or reaction is skipped.
 * To add one: draw it in `DragQuizStep.kt`, add its key here, release the app, then allow it in the backend.
 */
object DragScenes {
    const val CROSSING_STREET = "CROSSING_STREET"
    const val SAFE_CROSS = "SAFE_CROSS"
    const val CAR_HONK = "CAR_HONK"

    /** A classroom with a bookshelf, a window, a desk and a bin. The item is drawn from its id: "trash", "book", else a kid. */
    const val CLASSROOM = "CLASSROOM"
    /** Right zone: the item drops into it (bin, shelf) with sparkles. */
    const val DROP_IN = "DROP_IN"
    /** Wrong zone in the classroom: the screen flashes and the item comes back. */
    const val MESSY = "MESSY"

    val scenes: Set<String> = setOf(CROSSING_STREET, CLASSROOM)
    val reactions: Set<String> = setOf(SAFE_CROSS, CAR_HONK, DROP_IN, MESSY)

    /** Known scene, at least two zones, exactly one correct, and every reaction known (or none). */
    fun canDraw(drag: StepContent.Drag): Boolean =
        drag.scene in scenes &&
            drag.zones.size >= 2 &&
            drag.zones.count { it.correct } == 1 &&
            drag.zones.all { it.reaction.isBlank() || it.reaction in reactions }
}

/** Scenes and spots the app can draw for `SPOT` steps. A step using anything else is skipped. */
object SpotScenes {
    const val STREET = "STREET"

    val spots: Map<String, Set<String>> = mapOf(
        STREET to setOf("PEDESTRIAN_LIGHT", "ZEBRA_CROSS", "RIDER_HELMET", "PASSENGER_HELMET", "UNDERAGE_RIDER", "PHONE_CROSSING"),
    )

    fun canDraw(spot: StepContent.Spot): Boolean {
        val known = spots[spot.scene] ?: return false
        return spot.differences.isNotEmpty() && spot.differences.all { it.spot in known }
    }
}
