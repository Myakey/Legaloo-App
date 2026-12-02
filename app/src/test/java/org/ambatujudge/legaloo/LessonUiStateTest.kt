package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.UnitKind
import org.ambatujudge.legaloo.data.DragItem
import org.ambatujudge.legaloo.data.DragZone
import org.ambatujudge.legaloo.data.Lesson
import org.ambatujudge.legaloo.data.LessonStep
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.data.QuizOption
import org.ambatujudge.legaloo.data.SpotDifference
import org.ambatujudge.legaloo.data.Stars
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.viewmodel.LessonUiState
import org.ambatujudge.legaloo.viewmodel.recordCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonUiStateTest {
    private val drag = StepContent.Drag(
        question = "q",
        item = DragItem("rina", startX = 0.2f, startY = 0.36f),
        zones = listOf(DragZone("kiri", x = 0f, y = 0f, w = 0.5f, h = 1f), DragZone("zebra", x = 0.5f, y = 0f, w = 0.5f, h = 1f, correct = true)),
    )
    private val quiz = StepContent.Quiz("q", listOf(QuizOption("a", false), QuizOption("b", true)))
    private val spot = StepContent.Spot(scene = "STREET", differences = listOf(SpotDifference("RIDER_HELMET", "A"), SpotDifference("ZEBRA_CROSS", "B")))
    private val lesson = Lesson(1, 1, LevelType.PRACTICE, "t", listOf(
        LessonStep("", null, "", StepContent.Read(listOf("p"))),
        LessonStep("", null, "", drag),
        LessonStep("", null, "", quiz),
        LessonStep("", null, "", spot),
    ))
    private val shortLesson = Lesson(1, 1, LevelType.LESSON, "t", listOf(
        LessonStep("", null, "", StepContent.Read(listOf("p"))),
        LessonStep("", null, "", quiz),
    ))

    @Test fun spotIsCorrectOnlyWhenAllFound() {
        val s = LessonUiState(lesson = lesson, step = 3)
        assertTrue(s.isQuestion && s.isInteractive)
        assertTrue(s.copy(answers = mapOf(3 to 2)).selectedIsCorrect)
        assertFalse(s.copy(answers = mapOf(3 to 1)).selectedIsCorrect)
        assertFalse(s.copy(answers = mapOf(3 to 0)).selectedIsCorrect)
    }

    @Test fun dragStepIsAQuestion() {
        val s = LessonUiState(lesson = lesson, step = 1)
        assertTrue(s.isQuestion)
        assertTrue(s.drag != null)
        assertFalse(LessonUiState(lesson = lesson, step = 0).isQuestion)
    }

    @Test fun dragCorrectnessUsesZone() {
        assertTrue(LessonUiState(lesson = lesson, step = 1, answers = mapOf(1 to 1)).selectedIsCorrect)
        assertFalse(LessonUiState(lesson = lesson, step = 1, answers = mapOf(1 to 0)).selectedIsCorrect)
    }

    @Test fun allCorrectCountsDragAndQuiz() {
        assertTrue(LessonUiState(lesson = lesson, answers = mapOf(1 to 1, 2 to 1, 3 to 2)).allCorrect)
        assertFalse(LessonUiState(lesson = lesson, answers = mapOf(1 to 0, 2 to 1, 3 to 2)).allCorrect)
        assertFalse(LessonUiState(lesson = lesson, answers = mapOf(2 to 1, 3 to 2)).allCorrect) // drag not answered
        assertFalse(LessonUiState(lesson = lesson, answers = mapOf(1 to 1, 2 to 1, 3 to 1)).allCorrect) // a spot missed
    }

    @Test fun lessonCountsTriesUntilRight() {
        var s = LessonUiState(lesson = shortLesson, step = 1, answers = mapOf(1 to 0)).recordCheck()
        assertTrue(s.mustRetry)
        assertEquals(1, s.currentAttempt)
        // COBA LAGI clears the answer, then the second try is right.
        s = s.copy(checked = s.checked - 1, answers = mapOf(1 to 1)).recordCheck()
        assertFalse(s.mustRetry)
        assertEquals(2, s.lessonAttempts)
        assertEquals(2, s.localStars)
        // Checking a solved step again doesn't add tries.
        assertEquals(2, s.recordCheck().lessonAttempts)
    }

    @Test fun lessonRightFirstTryIsThreeStars() {
        val s = LessonUiState(lesson = shortLesson, step = 1, answers = mapOf(1 to 1)).recordCheck()
        assertEquals(1, s.lessonAttempts)
        assertEquals(3, s.localStars)
        assertEquals(2, s.copy(hintsUsed = 1).localStars) // a hint caps at 2
    }

    @Test fun practiceCountsFirstTryOnly() {
        var s = LessonUiState(lesson = lesson, step = 1, answers = mapOf(1 to 1)).recordCheck() // drag right
        s = s.copy(step = 2, answers = s.answers + (2 to 0)).recordCheck() // quiz wrong
        assertFalse(s.mustRetry) // practice moves on
        s = s.copy(step = 3, answers = s.answers + (3 to 2)).recordCheck() // spot right
        assertEquals(2, s.correctCount)
        assertEquals(2, s.localStars)
    }

    @Test fun starRules() {
        assertEquals(listOf(3, 2, 1, 1), (1..4).map { Stars.forLesson(it) })
        assertEquals(listOf(1, 1, 2, 3), (0..3).map { Stars.forPractice(it) })
        assertEquals(2, Stars.forPractice(3, hintsUsed = 2))
        assertEquals(1, Stars.forLesson(3, hintsUsed = 1))
    }

    // ---- Stars per unitKind ----

    @Test fun materialUnitsGiveNoStarsAndSendNoAttempts() {
        for (kind in listOf(UnitKind.INTRO, UnitKind.ILLUSTRATED, UnitKind.ADVANCED)) {
            val s = LessonUiState(lesson = shortLesson.copy(unitKind = kind))
            assertTrue(s.isMaterialUnit)
            assertEquals(0, s.localStars)
            val request = s.completeRequest(3, "id")
            assertEquals(null, request.attempts)
            assertEquals(null, request.correctCount)
        }
    }

    @Test fun quizUnitUsesPracticeRule() {
        val s = LessonUiState(lesson = shortLesson.copy(unitKind = UnitKind.QUIZ), firstTry = mapOf(1 to true, 2 to true, 3 to false))
        assertFalse(s.isMaterialUnit)
        assertEquals(2, s.localStars)
        assertEquals(2, s.completeRequest(3, "id").correctCount)
        assertEquals(null, s.completeRequest(3, "id").attempts)
    }

    @Test fun oldContentWithoutUnitKeepsTypeRule() {
        val s = LessonUiState(lesson = shortLesson, attempts = mapOf(1 to 2))
        assertFalse(s.isMaterialUnit)
        assertEquals(2, s.localStars)
        assertEquals(2, s.completeRequest(3, "id").attempts)
    }

    @Test fun unitStarRules() {
        assertEquals(0, Stars.forLevel(LevelType.LESSON, UnitKind.INTRO, attempts = 1, correctCount = 0))
        assertEquals(3, Stars.forLevel(LevelType.PRACTICE, UnitKind.QUIZ, attempts = 1, correctCount = 3))
        assertEquals(2, Stars.forLevel(LevelType.PRACTICE, UnitKind.QUIZ, attempts = 1, correctCount = 3, hintsUsed = 1))
        assertEquals(1, Stars.forLevel(LevelType.PRACTICE, UnitKind.QUIZ, attempts = 1, correctCount = 1))
        assertEquals(3, Stars.forLevel(LevelType.LESSON, null, attempts = 1, correctCount = 0))
    }

    @Test fun examStarsFromFirstPassingScore() {
        assertEquals(0, Stars.forExam(null))
        assertEquals(0, Stars.forExam(60))
        assertEquals(1, Stars.forExam(70))
        assertEquals(2, Stars.forExam(80))
        assertEquals(2, Stars.forExam(89))
        assertEquals(3, Stars.forExam(90))
        assertEquals(3, Stars.forExam(100))
    }

    // ---- Unit 3 with games (Prompt 5) ----

    private val unit3 = Lesson(12, 58, LevelType.PRACTICE, "Kuis Bab 3", listOf(
        LessonStep("KUIS", null, "", quiz),
        LessonStep("MODE MAIN", null, "", spot),
        LessonStep("MODE MAIN", null, "", drag),
    ), unitKind = UnitKind.QUIZ)

    @Test fun unit3MixedChallengesCountFirstTryOnly() {
        var s = LessonUiState(lesson = unit3, answers = mapOf(0 to 1)).recordCheck() // quiz right
        s = s.copy(step = 1).let { it.copy(answers = it.answers + (1 to 1)) }.recordCheck() // spot: found 1 of 2
        assertFalse(s.mustRetry) // no COBA LAGI in unit 3, even for a game
        s = s.copy(step = 2).let { it.copy(answers = it.answers + (2 to 1)) }.recordCheck() // drag onto the zebra cross
        assertEquals(2, s.correctCount)
        assertEquals(2, s.localStars)
        val request = s.completeRequest(4, "id")
        assertEquals(2, request.correctCount)
        assertEquals(null, request.attempts)
    }

    @Test fun unit3SpotHintCountsAndCaps() {
        val s = LessonUiState(lesson = unit3, firstTry = mapOf(0 to true, 1 to true, 2 to true), hintsUsed = 1)
        assertEquals(2, s.localStars) // 3/3 but a hint was used
        assertEquals(1, s.completeRequest(4, "id").hintsUsed)
        assertEquals(3, s.copy(hintsUsed = 0).localStars)
    }

    @Test fun unit3LessonTypedLevelStillNeverRetries() {
        // Even if an admin marks the quiz unit as LESSON, unit 3 follows the PRACTICE rule.
        val s = LessonUiState(lesson = unit3.copy(type = LevelType.LESSON), answers = mapOf(0 to 0)).recordCheck()
        assertTrue(s.usesPracticeRule)
        assertFalse(s.mustRetry)
    }
}
