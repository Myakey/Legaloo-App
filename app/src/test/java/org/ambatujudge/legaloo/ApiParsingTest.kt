package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.CompleteRequest
import org.ambatujudge.legaloo.data.CompleteResponse
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.LessonDto
import org.ambatujudge.legaloo.data.LevelState
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Samples copied from the live backend responses. */
class ApiParsingTest {
    private val json = ApiClient.json

    @Test fun parsesCourses() {
        val body = """[{"id":1,"number":1,"title":"Hak dan Kewajiban","progress":0.4,"unitLabel":"KURSUS 1, UNIT 2","isCurrent":true,
            "levels":[{"id":1,"type":"LESSON","state":"COMPLETED","title":"Apa Itu Hak?"},{"id":5,"type":"PRACTICE","state":"LOCKED","title":"Latihan"}]}]"""
        val course = json.decodeFromString<List<Course>>(body).single()
        assertEquals(0.4f, course.progress)
        assertEquals(LevelState.COMPLETED, course.levels[0].state)
        assertEquals(LevelType.PRACTICE, course.levels[1].type)
    }

    @Test fun parsesProgressIgnoringUnknownKeys() {
        val body = """{"userName":"Budi Santoso","streakCount":7,"minutesStudied":6,"dailyGoalMinutes":10,"extra":1,
            "week":[{"label":"S","completed":true}],"currentCourseId":1,"currentUnitNumber":2}"""
        val p = json.decodeFromString<UserProgress>(body)
        assertEquals(7, p.streakCount)
        assertTrue(p.week[0].completed)
    }

    @Test fun parsesLessonStepsByKind() {
        val body = """{"courseId":4,"levelId":1,"type":"LESSON","title":"Rambu","steps":[
            {"position":2,"kind":"EXAMPLES","modeLabel":"MODE BACA","title":"Menyeberang","mascotMessage":"m",
             "content":{"examples":[{"tone":"GOOD","label":"CONTOH BAIK","caption":"c","illustration":"CROSSING_GREEN"},{"tone":"BAD","label":"B","caption":"d"}]}},
            {"position":1,"kind":"READ","modeLabel":"MODE BACA","title":"Rambu","mascotMessage":"Ayo","content":{"paragraphs":["a","b"]}},
            {"position":4,"kind":"VIDEO","modeLabel":"X","title":null,"mascotMessage":"","content":{}},
            {"position":3,"kind":"QUIZ","modeLabel":"MODE KUIS","title":null,"mascotMessage":"Pilih",
             "content":{"options":[{"text":"x","correct":false},{"text":"y","correct":true}],"question":"q","feedbackWrong":"w","feedbackCorrect":"c"}}]}"""
        val lesson = json.decodeFromString<LessonDto>(body).toLesson()
        assertEquals(3, lesson.steps.size) // unknown kind dropped
        assertEquals(listOf("a", "b"), (lesson.steps[0].content as StepContent.Read).paragraphs)
        val examples = (lesson.steps[1].content as StepContent.Examples).examples
        assertNull(examples[1].illustration)
        val quiz = lesson.steps[2].content as StepContent.Quiz
        assertNull(lesson.steps[2].title)
        assertTrue(quiz.options[1].correct)
    }

    @Test fun parsesDragStep() {
        val body = """{"courseId":3,"levelId":3,"type":"PRACTICE","title":"Kuis","steps":[
            {"position":1,"kind":"DRAG","modeLabel":"MODE KUIS","title":null,"mascotMessage":"Tarik!",
             "content":{"question":"Tarik Rina ke tempat aman!","scene":"CROSSING_STREET",
               "item":{"id":"rina","label":"Rina","startX":0.2,"startY":0.36},
               "zones":[{"id":"kiri","x":0.0,"y":0.38,"w":0.39,"h":0.42,"reaction":"CAR_HONK"},
                        {"id":"zebra","label":"Zebra cross","x":0.4,"y":0.38,"w":0.2,"h":0.42,"correct":true,"reaction":"SAFE_CROSS"}],
               "feedbackCorrect":"Benar","unknownField":1}}]}"""
        val drag = json.decodeFromString<LessonDto>(body).toLesson().steps.single().content as StepContent.Drag
        assertEquals("CROSSING_STREET", drag.scene)
        assertEquals(0.2f, drag.item.startX)
        assertEquals(listOf(false, true), drag.zones.map { it.correct })
        assertTrue(drag.zones[1].contains(0.5f, 0.6f))
        assertTrue(!drag.zones[0].contains(0.5f, 0.6f))
        assertEquals("", drag.feedbackWrong)
    }


    @Test fun parsesBackendSpotStep() {
        val body = """{"courseId":4,"levelId":4,"type":"LESSON","title":"Detektif Jalan Raya","steps":[
            {"position":2,"kind":"SPOT","modeLabel":"MODE MAIN","title":"Temukan Pelanggarannya","mascotMessage":"Ketuk yang melanggar!",
             "content":{"instruction":"Temukan 2 pelanggaran!","scene":"STREET",
               "differences":[{"spot":"RIDER_HELMET","label":"Pengendara motor tanpa helm","explanation":"Wajib helm SNI."},
                              {"spot":"PHONE_CROSSING","label":"Main HP","explanation":"Lihat kiri kanan."}],
               "maxMistakes":3,"feedbackCorrect":"Hebat","feedbackWrong":"Belum"}}]}"""
        val spot = json.decodeFromString<LessonDto>(body).toLesson().steps.single().content as StepContent.Spot
        assertEquals("STREET", spot.scene)
        assertEquals(3, spot.maxMistakes)
        assertEquals(listOf("RIDER_HELMET", "PHONE_CROSSING"), spot.differences.map { it.spot })
        assertEquals("Wajib helm SNI.", spot.differences[0].explanation)
    }

    @Test fun skipsStepsTheAppCannotShowInsteadOfCrashing() {
        val body = """{"courseId":4,"levelId":4,"type":"LESSON","title":"t","steps":[
            {"position":1,"kind":"READ","content":{"paragraphs":["a"]}},
            {"position":2,"kind":"SPOT","content":{"scene":"BEACH","differences":[{"spot":"X","label":"x"}]}},
            {"position":3,"kind":"SPOT","content":{"scene":"STREET","differences":[{"spot":"FLYING_CAR","label":"x"}]}},
            {"position":4,"kind":"QUIZ","content":{"question":"broken, no options"}}]}"""
        val lesson = json.decodeFromString<LessonDto>(body).toLesson()
        assertEquals(1, lesson.steps.size)
        assertTrue(lesson.steps.single().content is StepContent.Read)
    }

    @Test fun parsesStarsAndTokens() {
        val body = """{"course":{"id":1,"number":1,"title":"Hak","progress":0.4,"unitLabel":"K","isCurrent":true,
              "levels":[{"id":1,"type":"LESSON","state":"COMPLETED","title":"a","stars":3}],
              "stars":5,"maxStars":15,"judgeUnlocked":false,"judgeStars":0,"judgeMaxStars":9},
            "progress":{"userName":"Budi","streakCount":7,"minutesStudied":6,"dailyGoalMinutes":10,"week":[],
              "currentCourseId":1,"currentUnitNumber":2,"totalStars":18,"tokensLeft":7,"tokensMax":7},
            "stars":2,"bestStars":3}"""
        val r = json.decodeFromString<CompleteResponse>(body)
        assertEquals(2, r.stars)
        assertEquals(3, r.bestStars)
        assertEquals(3, r.course.levels[0].stars)
        assertEquals(15, r.course.maxStars)
        assertEquals(18, r.progress.totalStars)
        assertEquals(7, r.progress.tokensLeft)
    }

    @Test fun completeRequestSendsOnlyTheFieldsForItsLevelType() {
        val lesson = json.encodeToString(CompleteRequest.serializer(), CompleteRequest(minutesSpent = 4, clientId = "id", attempts = 1))
        assertEquals("""{"minutesSpent":4,"clientId":"id","attempts":1}""", lesson)
        val practice = json.encodeToString(CompleteRequest.serializer(), CompleteRequest(minutesSpent = 4, clientId = "id", correctCount = 2, hintsUsed = 1))
        assertEquals("""{"minutesSpent":4,"clientId":"id","correctCount":2,"hintsUsed":1}""", practice)
    }
}
