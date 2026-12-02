package org.ambatujudge.legaloo.data

/**
 * Points, counted in the app until the backend stores them: [PER_LEVEL] for every completed level.
 * The +5 bonus for a level with every quiz right needs the backend, so it isn't counted yet.
 * Home and Profil both call this, so they always show the same number.
 */
object Points {
    const val PER_LEVEL = 10

    fun completedLevels(courses: List<Course>): Int =
        courses.sumOf { course -> course.levels.count { it.state == LevelState.COMPLETED } }

    fun total(courses: List<Course>): Int = completedLevels(courses) * PER_LEVEL
}
