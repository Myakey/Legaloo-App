package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.LevelNode
import org.ambatujudge.legaloo.data.LevelState
import org.ambatujudge.legaloo.data.LevelState.ACTIVE
import org.ambatujudge.legaloo.data.LevelState.COMPLETED
import org.ambatujudge.legaloo.data.LevelState.LOCKED
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.viewmodel.initialsOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileStatsTest {
    private fun course(id: Int, vararg states: LevelState) = Course(
        id = id, number = id, title = "Kursus $id", progress = 0f, unitLabel = "KURSUS $id", isCurrent = false,
        levels = states.mapIndexed { i, state -> LevelNode(id = i + 1, type = LevelType.LESSON, state = state) },
    )

    @Test fun initialsUseTheFirstTwoWords() {
        assertEquals("BS", initialsOf("Budi Santoso"))
        assertEquals("SR", initialsOf("  siti   rahmawati "))
        assertEquals("AB", initialsOf("Ahmad Budi Santoso"))
        assertEquals("B", initialsOf("Budi"))
        assertEquals("?", initialsOf(""))
        assertEquals("?", initialsOf(null))
    }
}
