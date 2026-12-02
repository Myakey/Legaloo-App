package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.AuthResponse
import org.ambatujudge.legaloo.data.EducationLevel
import org.ambatujudge.legaloo.data.ExamResult
import org.ambatujudge.legaloo.data.ExamSubmitRequest
import org.ambatujudge.legaloo.data.MeResponse
import org.ambatujudge.legaloo.data.RegisterRequest
import org.ambatujudge.legaloo.data.UnitKind
import org.ambatujudge.legaloo.data.User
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

    // ---- Jenjang and the 5-unit curriculum (samples from materi-seed.json, imagePath served as imageUrl) ----

    @Test fun parsesJenjangCourseWithUnits() {
        val body = """[{"id":10,"number":1,"title":"Aturan di Sekitarku","progress":0.4,"unitLabel":"BAB 1","isCurrent":true,
            "educationLevel":"SD","objectives":["Menjelaskan arti aturan"],"legalBasis":["UUD 1945 Pasal 1 ayat 3"],
            "stars":2,"maxStars":6,"levels":[
            {"id":41,"type":"LESSON","state":"COMPLETED","title":"Apa Itu Aturan?","unitKind":"INTRO"},
            {"id":45,"type":"PRACTICE","state":"COMPLETED","title":"Ujian Bab 1","stars":2,"unitKind":"EXAM","examScore":60}]}]"""
        val course = json.decodeFromString<List<Course>>(body).single()
        assertEquals("SD", course.educationLevel)
        assertEquals(listOf("Menjelaskan arti aturan"), course.objectives)
        assertEquals(UnitKind.INTRO, course.levels[0].unitKind)
        assertEquals(UnitKind.EXAM, course.levels[1].unitKind)
        assertEquals(60, course.levels[1].examScore)
        assertNull(course.levels[0].examScore)
        assertEquals(6, course.maxStars)
    }

    @Test fun oldCourseWithoutUnitsStillParses() {
        val body = """{"id":1,"number":1,"title":"t","progress":0,"unitLabel":"","isCurrent":false,"levels":[{"id":1,"type":"LESSON","state":"ACTIVE"}]}"""
        val course = json.decodeFromString<Course>(body)
        assertNull(course.levels[0].unitKind)
        assertNull(course.educationLevel)
        assertTrue(course.objectives.isEmpty())
    }

    @Test fun parsesUserWithAndWithoutJenjang() {
        val auth = json.decodeFromString<AuthResponse>("""{"token":"t","user":{"id":"u","name":"Budi","email":"b@x.id","educationLevel":"SMP"}}""")
        assertEquals(EducationLevel.SMP, auth.user.educationLevel)
        val old = json.decodeFromString<User>("""{"id":"u","name":"Budi","email":"b@x.id","educationLevel":null}""")
        assertNull(old.educationLevel)
        val me = json.decodeFromString<MeResponse>("""{"id":"u","name":"Budi","email":"b@x.id","educationLevel":"SD","dailyGoalMinutes":10,"role":"user"}""")
        assertEquals(EducationLevel.SD, me.educationLevel)
        assertEquals("Sekolah Dasar", EducationLevel.SD.label)
    }

    @Test fun registerSendsJenjangCode() {
        val body = json.encodeToString(RegisterRequest.serializer(), RegisterRequest("Budi", "b@x.id", "legaloo123", EducationLevel.SMA))
        assertTrue(body, body.contains(""""educationLevel":"SMA""""))
    }

    @Test fun parsesImageCaseAndReadKeyPoints() {
        val body = """{"courseId":10,"levelId":42,"type":"LESSON","title":"Aturan di Sekitar","unitKind":"ILLUSTRATED","steps":[
            {"position":1,"kind":"READ","modeLabel":"MATERI","title":"Apa Itu Aturan?","mascotMessage":"m",
             "content":{"paragraphs":["Aturan adalah petunjuk."],"keyPoints":["Aturan = petunjuk boleh dan tidak boleh"]}},
            {"position":2,"kind":"IMAGE","modeLabel":"ILUSTRASI","title":"Peta Aturan","mascotMessage":"m",
             "content":{"imageUrl":"https://x.supabase.co/storage/v1/object/public/lesson-illustrations/sd/bab1/u2-aturan-sekitar.png",
                        "caption":"Aturan ada di rumah, sekolah, dan jalan.","alt":"Tiga panel"}},
            {"position":3,"kind":"CASE","modeLabel":"CONTOH KASUS","title":"Kasus: Antrean Kantin","mascotMessage":"m",
             "content":{"story":"Beni menyerobot antrean.","analysis":["Beni melanggar aturan antre."],"solution":"Beni kembali ke belakang."}},
            {"position":4,"kind":"IMAGE","modeLabel":"ILUSTRASI","mascotMessage":"m","content":{"imageUrl":"","caption":"kosong"}},
            {"position":5,"kind":"CASE","modeLabel":"CONTOH KASUS","mascotMessage":"m","content":{"analysis":["tanpa cerita"]}}]}"""
        val lesson = json.decodeFromString<LessonDto>(body).toLesson()
        assertEquals(UnitKind.ILLUSTRATED, lesson.unitKind)
        assertEquals(3, lesson.steps.size) // blank image and story-less case are skipped
        assertEquals(listOf("Aturan = petunjuk boleh dan tidak boleh"), (lesson.steps[0].content as StepContent.Read).keyPoints)
        val image = lesson.steps[1].content as StepContent.Image
        assertTrue(image.imageUrl.endsWith("u2-aturan-sekitar.png"))
        assertEquals("Tiga panel", image.alt)
        val case = lesson.steps[2].content as StepContent.Case
        assertEquals("Beni kembali ke belakang.", case.solution)
        assertEquals(1, case.analysis.size)
    }

    @Test fun parsesQuizCategoryImageAndExplanation() {
        val body = """{"courseId":10,"levelId":43,"type":"PRACTICE","title":"Kuis","unitKind":"QUIZ","steps":[
            {"position":1,"kind":"QUIZ","modeLabel":"KUIS","title":null,"mascotMessage":"","content":{
             "question":"Apa tujuan utama dibuatnya aturan?","category":"BASIC","imageUrl":null,
             "options":[{"text":"Supaya orang takut","correct":false},{"text":"Supaya hidup aman, tertib, dan adil","correct":true}],
             "explanation":"Aturan dibuat agar kehidupan bersama aman.","feedbackCorrect":"Benar!","feedbackWrong":"Belum tepat."}}]}"""
        val quiz = json.decodeFromString<LessonDto>(body).toLesson().steps.single().content as StepContent.Quiz
        assertEquals("BASIC", quiz.category)
        assertNull(quiz.imageUrl)
        assertEquals("Aturan dibuat agar kehidupan bersama aman.", quiz.explanation)
        assertTrue(quiz.options[1].correct)
    }

    @Test fun parsesExamLessonWithoutAnswerKey() {
        val body = """{"courseId":10,"levelId":45,"type":"PRACTICE","title":"Ujian Bab 1","unitKind":"EXAM",
            "exam":{"recordedScore":60,"attemptCount":2,"passed":true,"passingScore":70,"questionCount":10},"steps":[
            {"position":1,"kind":"QUIZ","modeLabel":"UJIAN","title":null,"mascotMessage":"","content":{
             "question":"Indonesia adalah negara hukum. Artinya…","category":"BASIC",
             "options":[{"text":"Semua orang harus taat hukum"},{"text":"Hukum hanya berlaku di kota"}]}}]}"""
        val lesson = json.decodeFromString<LessonDto>(body).toLesson()
        assertEquals(UnitKind.EXAM, lesson.unitKind)
        assertEquals(60, lesson.exam?.recordedScore)
        assertEquals(10, lesson.exam?.questionCount)
        val quiz = lesson.steps.single().content as StepContent.Quiz
        assertTrue(quiz.options.none { it.correct })
        assertNull(quiz.explanation)
    }

    @Test fun examRequestKeepsSkippedAnswersAsNull() {
        val body = json.encodeToString(ExamSubmitRequest.serializer(), ExamSubmitRequest(listOf(2, null, 0), minutesSpent = 5))
        assertEquals("""{"answers":[2,null,0],"minutesSpent":5}""", body)
    }

    @Test fun parsesExamResult() {
        val body = """{"score":90,"correctCount":9,"total":10,"passingScore":70,"attemptNumber":2,"isFirstAttempt":false,
            "recordedScore":60,"passed":true,"examPassed":true,"nextCourseUnlocked":true,"stars":3,"bestStars":3,
            "review":[{"position":1,"selectedIndex":null,"correctIndex":0,"correct":false,"explanation":"Semua orang taat hukum."}],
            "course":{"id":10,"number":1,"title":"t","progress":1,"unitLabel":"BAB 1","isCurrent":false,"levels":[]},
            "progress":{"userName":"Budi","streakCount":7,"minutesStudied":6,"dailyGoalMinutes":10,"week":[],"currentCourseId":11,"currentUnitNumber":1}}"""
        val r = json.decodeFromString<ExamResult>(body)
        assertEquals(90, r.score)
        assertEquals(60, r.recordedScore)
        assertTrue(r.examPassed && r.nextCourseUnlocked)
        assertNull(r.review.single().selectedIndex)
        assertEquals(11, r.progress.currentCourseId)
    }

    // ---- DRAG from the backend (Prompt 5) ----

    private fun dragLesson(scene: String, zones: String) = """{"courseId":12,"levelId":58,"type":"PRACTICE","title":"Kuis Bab 3","unitKind":"QUIZ","steps":[
        {"position":1,"kind":"QUIZ","modeLabel":"KUIS","title":null,"mascotMessage":"","content":{"question":"q","options":[{"text":"a","correct":true},{"text":"b"}]}},
        {"position":2,"kind":"DRAG","modeLabel":"MODE MAIN","title":"Seberangkan Rina","mascotMessage":"Tarik Rina!",
         "content":{"question":"Tarik Rina ke tempat aman!","scene":"$scene",
           "item":{"id":"rina","label":"Rina","startX":0.2,"startY":0.36},"zones":$zones,
           "feedbackCorrect":"Hebat!","feedbackWrong":"Awas mobil!"}}]}"""

    private val backendZones = """[{"id":"kiri","label":"","x":0.0,"y":0.38,"w":0.39,"h":0.42,"correct":false,"reaction":"CAR_HONK"},
        {"id":"zebra","label":"Zebra cross","x":0.4,"y":0.38,"w":0.2,"h":0.42,"correct":true,"reaction":"SAFE_CROSS"},
        {"id":"kanan","x":0.61,"y":0.38,"w":0.39,"h":0.42,"reaction":"CAR_HONK"}]"""

    @Test fun parsesBackendDragWithUnlabelledZones() {
        val lesson = json.decodeFromString<LessonDto>(dragLesson("CROSSING_STREET", backendZones)).toLesson()
        assertEquals(2, lesson.steps.size)
        val drag = lesson.steps[1].content as StepContent.Drag
        assertEquals("MODE MAIN", lesson.steps[1].modeLabel)
        assertEquals(listOf("", "Zebra cross", ""), drag.zones.map { it.label })
        assertEquals(listOf("CAR_HONK", "SAFE_CROSS", "CAR_HONK"), drag.zones.map { it.reaction })
        assertEquals(1, drag.zones.count { it.correct })
    }

    @Test fun skipsDragTheAppCannotDraw() {
        fun dragSteps(scene: String, zones: String) =
            json.decodeFromString<LessonDto>(dragLesson(scene, zones)).toLesson().steps.count { it.content is StepContent.Drag }
        assertEquals(0, dragSteps("SCHOOL_GATE", backendZones)) // unknown scene
        assertEquals(0, dragSteps("CROSSING_STREET", backendZones.replace("CAR_HONK", "EXPLOSION"))) // unknown reaction
        assertEquals(0, dragSteps("CROSSING_STREET", backendZones.replace("\"correct\":true", "\"correct\":false"))) // no right zone
        assertEquals(1, dragSteps("CROSSING_STREET", backendZones))
    }
}
