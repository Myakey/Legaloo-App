package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.LevelNode
import org.ambatujudge.legaloo.data.LevelState
import org.ambatujudge.legaloo.data.LevelState.ACTIVE
import org.ambatujudge.legaloo.data.LevelState.COMPLETED
import org.ambatujudge.legaloo.data.LevelState.LOCKED
import org.ambatujudge.legaloo.data.LevelType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CourseLabelTest {
    // The server's unitLabel says something else on purpose: the app must not show it.
    private fun course(number: Int, vararg states: LevelState) = Course(
        id = number, number = number, title = "Bab $number", progress = 0f, unitLabel = "KURSUS 2, UNIT 1", isCurrent = false,
        levels = states.mapIndexed { i, s -> LevelNode(i + 1, LevelType.LESSON, s) },
    )

    @Test fun unitIsTheFirstUnfinishedLevel() {
        assertEquals("BAB 1 · UNIT 1/5", course(1, ACTIVE, LOCKED, LOCKED, LOCKED, LOCKED).progressLabel)
        assertEquals("BAB 2 · UNIT 3/5", course(2, COMPLETED, COMPLETED, ACTIVE, LOCKED, LOCKED).progressLabel)
        assertEquals(3, course(2, COMPLETED, COMPLETED, ACTIVE, LOCKED, LOCKED).activeUnit)
    }

    @Test fun finishedCourseSaysSoInsteadOfAnOldUnit() {
        val done = course(1, COMPLETED, COMPLETED, COMPLETED, COMPLETED, COMPLETED)
        assertNull(done.activeUnit)
        assertEquals("BAB 1 · SELESAI", done.progressLabel)
    }

    @Test fun courseWithoutLevels() {
        assertEquals("BAB 4", course(4).progressLabel)
    }
}
