package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.CompleteRequest
import org.ambatujudge.legaloo.data.CompleteResponse
import org.ambatujudge.legaloo.data.ContentBundle
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.Lesson
import org.ambatujudge.legaloo.data.LessonStep
import org.ambatujudge.legaloo.data.LevelNode
import org.ambatujudge.legaloo.data.LevelState
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.data.PendingLevel
import org.ambatujudge.legaloo.data.QuizOption
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.data.SyncEvent
import org.ambatujudge.legaloo.data.SyncRequest
import org.ambatujudge.legaloo.data.SyncResponse
import org.ambatujudge.legaloo.data.SyncResult
import org.ambatujudge.legaloo.data.UnitKind
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.data.answeredIds
import org.ambatujudge.legaloo.data.mergeOffline
import org.ambatujudge.legaloo.data.playedAtNow
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.viewmodel.LessonUiState
import org.ambatujudge.legaloo.viewmodel.lessonResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset

class OfflineTest {
    private val json = ApiClient.json

    private fun level(id: Int, state: LevelState, kind: UnitKind, stars: Int = 0) =
        LevelNode(id, if (kind == UnitKind.QUIZ || kind == UnitKind.EXAM) LevelType.PRACTICE else LevelType.LESSON, state, stars = stars, unitKind = kind)

    /** SD bab 3: units 1–2 done, unit 3 active. Bab 4 locked. */
    private val bab3 = Course(
        103, 3, "Tertib Berlalu Lintas", 0.4f, "BAB 3", true,
        listOf(
            level(1, LevelState.COMPLETED, UnitKind.INTRO), level(2, LevelState.COMPLETED, UnitKind.ILLUSTRATED),
            level(3, LevelState.ACTIVE, UnitKind.QUIZ), level(4, LevelState.LOCKED, UnitKind.ADVANCED), level(5, LevelState.LOCKED, UnitKind.EXAM),
        ),
        maxStars = 6,
    )
    private val bab4 = Course(
        104, 4, "Stop Perundungan", 0f, "BAB 4", false,
        listOf(level(1, LevelState.LOCKED, UnitKind.INTRO), level(2, LevelState.LOCKED, UnitKind.ILLUSTRATED)),
    )

    // ---- Lock state ----

    @Test fun pendingLevelCompletesAndOpensTheNext() {
        val merged = mergeOffline(listOf(bab3, bab4), listOf(PendingLevel(103, 3, 3)))
        val levels = merged[0].levels
        assertEquals(LevelState.COMPLETED, levels[2].state)
        assertEquals(3, levels[2].stars)
        assertEquals(LevelState.ACTIVE, levels[3].state)
        assertEquals(LevelState.LOCKED, levels[4].state)
        assertEquals(0.6f, merged[0].progress)
        assertEquals(3, merged[0].stars)
        assertEquals(bab4, merged[1]) // untouched
    }

    @Test fun levelsPlayedInOrderOfflineChainOpen() {
        val merged = mergeOffline(listOf(bab3), listOf(PendingLevel(103, 3, 2), PendingLevel(103, 4, 0)))[0].levels
        assertEquals(listOf(LevelState.COMPLETED, LevelState.COMPLETED, LevelState.COMPLETED, LevelState.COMPLETED, LevelState.ACTIVE), merged.map { it.state })
    }

    @Test fun pendingOnALockedLevelIsIgnored() {
        // Level 5 can't be reached without level 4; bab 4 can't open without a passed exam (exams are online only).
        val merged = mergeOffline(listOf(bab3, bab4), listOf(PendingLevel(103, 5, 3), PendingLevel(104, 1, 0)))
        assertEquals(LevelState.LOCKED, merged[0].levels[4].state)
        assertEquals(LevelState.ACTIVE, merged[0].levels[2].state)
        assertEquals(LevelState.LOCKED, merged[1].levels[0].state)
    }

    @Test fun replayKeepsBestStars() {
        val done = bab3.copy(levels = bab3.levels.mapIndexed { i, l -> if (i == 2) l.copy(state = LevelState.COMPLETED, stars = 3) else l })
        assertEquals(3, mergeOffline(listOf(done), listOf(PendingLevel(103, 3, 1)))[0].levels[2].stars)
        assertEquals(listOf(bab3), mergeOffline(listOf(bab3), emptyList()))
    }

    // ---- Queue ----

    @Test fun levelEventMatchesTheSyncContract() {
        val request = CompleteRequest(minutesSpent = 75, clientId = "c1", correctCount = 2)
        val event = SyncEvent.levelComplete(103, 3, request, "2026-12-02T09:15:00+07:00")
        assertEquals(
            """{"type":"LEVEL_COMPLETE","clientId":"c1","playedAt":"2026-12-02T09:15:00+07:00","courseId":103,"levelId":3,"correctCount":2,"minutesSpent":60}""",
            json.encodeToString(SyncEvent.serializer(), event),
        )
        val material = SyncEvent.levelComplete(103, 1, CompleteRequest(minutesSpent = 3, clientId = "c2"), "t")
        assertNull(material.attempts)
        assertNull(material.correctCount)
    }

    @Test fun judgeEventAndBatch() {
        val event = SyncEvent.judgeVerdict("j1", 4, 1, "2026-12-02T09:20:00+07:00")
        val body = json.encodeToString(SyncRequest.serializer(), SyncRequest(listOf(event)))
        assertEquals("""{"events":[{"type":"JUDGE_VERDICT","clientId":"j1","playedAt":"2026-12-02T09:20:00+07:00","caseId":4,"verdict":1}]}""", body)
    }

    @Test fun everyAnsweredEventLeavesTheQueue() {
        val results = listOf(
            SyncResult("a", "APPLIED", 3), SyncResult("b", "DUPLICATE"), SyncResult("c", "REJECTED", detail = "Selesaikan level sebelumnya dulu ya!"),
            SyncResult("d", "SOMETHING_NEW"),
        )
        assertEquals(listOf("a", "b", "c"), answeredIds(results))
    }

    @Test fun parsesSyncResponse() {
        val r = json.decodeFromString<SyncResponse>(
            """{"results":[{"clientId":"a","status":"APPLIED","stars":3,"detail":null}],
            "courses":[{"id":103,"number":3,"title":"t","progress":0.6,"unitLabel":"BAB 3","isCurrent":true,"levels":[]}],
            "progress":{"userName":"Budi","streakCount":7,"minutesStudied":10,"dailyGoalMinutes":10,"week":[],"currentCourseId":103,"currentUnitNumber":4}}""",
        )
        assertEquals(3, r.results.single().stars)
        assertEquals(4, r.progress.currentUnitNumber)
    }

    @Test fun playedAtHasAnOffset() {
        val t = OffsetDateTime.of(2026, 12, 2, 9, 15, 0, 123_000_000, ZoneOffset.ofHours(7))
        assertEquals("2026-12-02T09:15:00+07:00", playedAtNow(t))
        assertTrue(Regex("""\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d([+-]\d\d:\d\d|Z)""").matches(playedAtNow()))
    }

    // ---- Bundle ----

    private val bundleJson = """{"version":"3f2a9c","courses":[{"id":103,"number":3,"title":"Tertib Berlalu Lintas","unitNumber":2,"unitLabel":"BAB 3",
        "educationLevel":"SD","objectives":["o"],"legalBasis":["UU 22/2009"],
        "levels":[
          {"id":2,"type":"LESSON","title":"Ilustrasi","unitKind":"ILLUSTRATED","steps":[
            {"position":1,"kind":"IMAGE","modeLabel":"ILUSTRASI","title":"t","mascotMessage":"m",
             "content":{"imageUrl":"https://res.cloudinary.com/x/sd/bab3/u2.png","caption":"c","alt":"a"}}]},
          {"id":3,"type":"PRACTICE","title":"Kuis","unitKind":"QUIZ","steps":[
            {"position":1,"kind":"QUIZ","modeLabel":"KUIS","title":null,"mascotMessage":"",
             "content":{"question":"q","imageUrl":"https://res.cloudinary.com/x/sd/bab3/q3.png","options":[{"text":"a","correct":true},{"text":"b","correct":false}]}},
            {"position":2,"kind":"FUTURE_GAME","modeLabel":"MODE MAIN","mascotMessage":"","content":{}}]},
          {"id":5,"type":"PRACTICE","title":"Ujian","unitKind":"EXAM","steps":[
            {"position":1,"kind":"QUIZ","modeLabel":"KUIS","title":null,"mascotMessage":"","content":{"question":"q","imageUrl":null,"options":[{"text":"a"},{"text":"b"}]}}]}],
        "judgeCases":[{"id":9,"position":1,"title":"Kasus","scenario":"s","options":[{"text":"a","correct":false},{"text":"b","correct":true}],"explanation":"e","keyPointCount":3}]}]}"""

    @Test fun bundleGivesLessonsJudgeCasesAndPictures() {
        val bundle = json.decodeFromString<ContentBundle>(bundleJson)
        assertEquals("3f2a9c", bundle.version)
        val quiz = bundle.level(103, 3)!!.toLessonDtoForTest(103)
        assertEquals(UnitKind.QUIZ, quiz.unitKind)
        assertEquals(1, quiz.steps.size) // the unknown kind is skipped
        assertTrue(bundle.level(103, 2)!!.toLessonDtoForTest(103).steps.single().content is StepContent.Image)
        assertEquals(UnitKind.EXAM, bundle.level(103, 5)!!.unitKind)
        assertNull(bundle.level(103, 9))
        assertEquals(1, bundle.judgeCases(103).single().correctIndex)
        assertTrue(bundle.judgeCases(101).isEmpty())
        assertEquals(listOf("https://res.cloudinary.com/x/sd/bab3/u2.png", "https://res.cloudinary.com/x/sd/bab3/q3.png"), bundle.imageUrls())
    }

    private fun org.ambatujudge.legaloo.data.BundleLevel.toLessonDtoForTest(courseId: Int): Lesson =
        org.ambatujudge.legaloo.data.LessonDto(courseId, id, type, title, steps, unitKind, null).toLesson()

    // ---- Result screen offline ----

    private val quizLesson = Lesson(103, 3, LevelType.PRACTICE, "Kuis", listOf(LessonStep("KUIS", null, "", StepContent.Quiz("q", listOf(QuizOption("a", true))))), unitKind = UnitKind.QUIZ)

    @Test fun queuedResultUsesTheAppsStarRules() {
        val s = LessonUiState(lesson = quizLesson, firstTry = mapOf(0 to true, 1 to true, 2 to false))
        val queued = lessonResult(s, response = null, knownBest = 3)
        assertTrue(queued.queued)
        assertEquals(2, queued.stars)
        assertEquals(3, queued.bestStars)
        val material = lessonResult(s.copy(lesson = quizLesson.copy(unitKind = UnitKind.INTRO)), null, 0)
        assertFalse(material.showsStars)
        assertTrue(material.queued)
    }

    @Test fun onlineResultUsesTheServer() {
        val s = LessonUiState(lesson = quizLesson, firstTry = mapOf(0 to true))
        val response = CompleteResponse(
            course = bab3, progress = UserProgress("Budi", 7, 6, 10, emptyList(), 103, 4), stars = 3, bestStars = 3,
        )
        val online = lessonResult(s, response, knownBest = 0)
        assertFalse(online.queued)
        assertEquals(3, online.stars)
    }

    // ---- Crash on launch (2026-12-02): /content sent "mascotMessage": null ----

    @Test fun bundleWithNullTextFieldsParses() {
        val body = """{"version":"v1","courses":[{"id":201,"number":1,"title":"Norma dan Hukum","unitLabel":"BAB 1","levels":[
            {"id":1,"type":"LESSON","title":"Intro","unitKind":"INTRO","steps":[
              {"position":1,"kind":"READ","modeLabel":"MATERI","title":"Ciri-Ciri Hukum","mascotMessage":null,"content":{"paragraphs":["p"],"keyPoints":null}}]},
            {"id":2,"type":"LESSON","title":"Ilustrasi","unitKind":"FUTURE_UNIT","steps":[
              {"position":1,"kind":"IMAGE","modeLabel":null,"title":null,"mascotMessage":null,"content":{"imageUrl":"https://x/a.png","caption":null,"alt":null}},
              {"position":2,"kind":"QUIZ","modeLabel":"KUIS","title":null,"mascotMessage":null,
               "content":{"question":"q","category":null,"options":[{"text":"a","correct":null},{"text":"b","correct":true}],"feedbackCorrect":null,"feedbackWrong":null}}]}],
            "judgeCases":[]}]}"""
        val bundle = json.decodeFromString<ContentBundle>(body)
        val read = bundle.level(201, 1)!!.toLessonDtoForTest(201).steps.single()
        assertEquals("", read.mascotMessage)
        assertTrue((read.content as StepContent.Read).keyPoints.isEmpty())
        assertNull(bundle.level(201, 2)!!.unitKind) // unknown unit kind: no stars rule, not a crash
        val steps = bundle.level(201, 2)!!.toLessonDtoForTest(201).steps
        assertEquals("", steps[0].modeLabel)
        assertEquals("", (steps[0].content as StepContent.Image).caption)
        val quiz = steps[1].content as StepContent.Quiz
        assertEquals(listOf(false, true), quiz.options.map { it.correct })
        assertEquals("", quiz.feedbackCorrect)
    }
}
