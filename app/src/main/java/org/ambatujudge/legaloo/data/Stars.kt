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

    /** Using any hint caps a level at 2 stars. */
    private fun capForHints(stars: Int, hintsUsed: Int) = if (hintsUsed > 0) minOf(stars, 2) else stars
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
