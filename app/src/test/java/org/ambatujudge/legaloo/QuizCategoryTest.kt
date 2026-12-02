package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.ui.screens.quizCategoryLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuizCategoryTest {
    @Test fun categoryBadgeLabels() {
        assertEquals("Dasar", quizCategoryLabel("BASIC"))
        assertEquals("Ilustrasi", quizCategoryLabel("ILLUSTRATION"))
        assertEquals("Analisis", quizCategoryLabel("ANALYSIS"))
        assertNull(quizCategoryLabel(null))
        assertNull(quizCategoryLabel("UNKNOWN"))
    }
}
