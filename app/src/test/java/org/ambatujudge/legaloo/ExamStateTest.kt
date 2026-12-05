package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.ExamResult
import org.ambatujudge.legaloo.data.Lesson
import org.ambatujudge.legaloo.data.LessonStep
import org.ambatujudge.legaloo.data.LevelNode
import org.ambatujudge.legaloo.data.LevelState
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.data.QuizOption
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.data.UnitKind
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.ui.screens.examStatusText
import org.ambatujudge.legaloo.ui.screens.lockedMessage
import org.ambatujudge.legaloo.ui.screens.showsStars
import org.ambatujudge.legaloo.ui.screens.unitName
import org.ambatujudge.legaloo.viewmodel.LessonUiState
import org.ambatujudge.legaloo.viewmodel.examPrimary
import org.ambatujudge.legaloo.viewmodel.stepBack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamStateTest {
    private fun question(n: Int) = LessonStep("UJIAN", null, "", StepContent.Quiz("Soal $n", listOf(QuizOption("a"), QuizOption("b"), QuizOption("c"))))
    private val exam = Lesson(10, 45, LevelType.PRACTICE, "Ujian Bab 1", (1..4).map(::question), unitKind = UnitKind.EXAM)

    @Test fun examModeHasNoCheckOrRetry() {
        val s = LessonUiState(lesson = exam, answers = mapOf(0 to 1))
        assertTrue(s.isExam)
        assertFalse(s.mustRetry)
        assertFalse(s.isChecked)
        assertFalse(LessonUiState(lesson = exam.copy(unitKind = UnitKind.QUIZ)).isExam)
    }

    @Test fun answersAreKeptWhenGoingBack() {
        var s = LessonUiState(lesson = exam).copy(answers = mapOf(0 to 2))
        s = s.examPrimary().copy(answers = s.answers + (1 to 0)) // answer question 2
        assertEquals(1, s.step)
        s = checkNotNull(s.stepBack())
        assertEquals(0, s.step)
        assertEquals(listOf(2, 0, null, null), s.examAnswers)
        // Changing an earlier answer replaces it.
        s = s.copy(answers = s.answers + (0 to 1))
        assertEquals(listOf(1, 0, null, null), s.examAnswers)
        assertNull(s.stepBack()) // on the first question, back closes instead
    }

    @Test fun countsEmptyQuestionsAndAsksBeforeSubmitting() {
        val s = LessonUiState(lesson = exam, step = 3, answers = mapOf(0 to 0, 2 to 1))
        assertEquals(2, s.unansweredCount)
        assertEquals(4, s.questionNumber)
        val next = s.examPrimary()
        assertTrue(next.confirmingSubmit)
        assertEquals(3, next.step)
        assertFalse(LessonUiState(lesson = exam, step = 1).examPrimary().confirmingSubmit)
    }

    @Test fun nonQuestionStepsAreNotCounted() {
        val withIntro = exam.copy(steps = listOf(LessonStep("", null, "", StepContent.Read(listOf("p")))) + exam.steps)
        val s = LessonUiState(lesson = withIntro, step = 1, answers = mapOf(1 to 2))
        assertEquals(listOf(1, 2, 3, 4), s.questionSteps)
        assertEquals(1, s.questionNumber)
        assertEquals(listOf(2, null, null, null), s.examAnswers)
    }

    @Test fun resultStatusText() {
        val base = ExamResult(
            score = 60, correctCount = 6, total = 10, recordedScore = 60, passed = false, examPassed = false,
            course = Course(10, 1, "t", 0f, "BAB 1", true, emptyList()),
            progress = UserProgress("Budi", 0, 0, 10, emptyList(), 10, 5),
        )
        assertEquals("Belum mencapai KKM 70", examStatusText(base))
        assertEquals("Lulus! Bab berikutnya terbuka", examStatusText(base.copy(score = 90, passed = true, examPassed = true, nextCourseUnlocked = true)))
        assertEquals("Lulus!", examStatusText(base.copy(score = 90, passed = true, examPassed = true)))
        assertTrue(examStatusText(base.copy(examPassed = true)).contains("sudah pernah lulus"))
    }

    @Test fun mapLabelsAndStars() {
        val locked = LevelNode(1, LevelType.LESSON, LevelState.LOCKED, unitKind = UnitKind.INTRO)
        assertEquals("Raih minimal 1 bintang di ujian bab sebelumnya", lockedMessage(0, locked))
        assertEquals("Selesaikan level sebelumnya dulu ya!", lockedMessage(2, locked))
        assertEquals("Selesaikan level sebelumnya dulu ya!", lockedMessage(0, locked.copy(unitKind = null)))
        assertEquals("Ujian", unitName(UnitKind.EXAM))
        assertNull(unitName(null))
        assertFalse(LevelNode(1, LevelType.LESSON, LevelState.COMPLETED, unitKind = UnitKind.INTRO).showsStars())
        assertTrue(LevelNode(1, LevelType.PRACTICE, LevelState.COMPLETED, unitKind = UnitKind.QUIZ).showsStars())
        assertTrue(LevelNode(1, LevelType.PRACTICE, LevelState.COMPLETED, unitKind = UnitKind.EXAM).showsStars())
        assertTrue(LevelNode(1, LevelType.LESSON, LevelState.COMPLETED).showsStars())
        assertFalse(LevelNode(1, LevelType.PRACTICE, LevelState.ACTIVE, unitKind = UnitKind.QUIZ).showsStars())
    }
}
