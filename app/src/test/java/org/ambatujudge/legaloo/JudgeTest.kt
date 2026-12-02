package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.JudgeAnswerRequest
import org.ambatujudge.legaloo.data.JudgeAnswerResponse
import org.ambatujudge.legaloo.data.JudgeCase
import org.ambatujudge.legaloo.data.JudgeCourse
import org.ambatujudge.legaloo.data.JudgeMode
import org.ambatujudge.legaloo.data.JudgeOption
import org.ambatujudge.legaloo.data.Stars
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.viewmodel.JudgePhase
import org.ambatujudge.legaloo.viewmodel.JudgeUiState
import org.ambatujudge.legaloo.viewmodel.applyError
import org.ambatujudge.legaloo.viewmodel.applyResponse
import org.ambatujudge.legaloo.viewmodel.checkVerdict
import org.ambatujudge.legaloo.viewmodel.chooseVerdict
import org.ambatujudge.legaloo.viewmodel.judgeReasoningError
import org.ambatujudge.legaloo.viewmodel.localVerdictOnly
import org.ambatujudge.legaloo.viewmodel.openCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JudgeTest {
    private val json = ApiClient.json

    private val case = JudgeCase(
        id = 7, title = "Rebutan ayunan", scenario = "Beni tidak mau gantian ayunan.",
        options = listOf(JudgeOption("Beni boleh terus"), JudgeOption("Gantian 5 menit", correct = true), JudgeOption("Ayunan ditutup"), JudgeOption("Beni dihukum")),
        explanation = "Semua anak berhak bermain.", keyPointCount = 2, bestStars = 1,
    )
    private val ready = JudgeUiState(cases = listOf(case), isLoading = false, tokensLeft = 3).openCase(7)

    // ---- Parsing ----

    @Test fun parsesJudgeCourse() {
        val body = """{"courseId":10,"cases":[{"id":7,"position":1,"title":"Rebutan ayunan","scenario":"s",
            "options":[{"text":"a","correct":false},{"text":"b","correct":true},{"text":"c","correct":false},{"text":"d","correct":false}],
            "explanation":"e","keyPointCount":2,"bestStars":1}]}"""
        val c = json.decodeFromString<JudgeCourse>(body).cases.single()
        assertEquals(1, c.correctIndex)
        assertEquals(2, c.keyPointCount)
        assertEquals(1, c.bestStars)
    }

    @Test fun parsesGradedAndUngradedAnswers() {
        val graded = json.decodeFromString<JudgeAnswerResponse>(
            """{"stars":2,"bestStars":2,"verdictCorrect":true,"graded":true,"pointsCovered":1,
            "points":[{"text":"Semua anak berhak bermain","covered":true},{"text":"Gantian adil","covered":false}],
            "feedback":"Bagus!","note":null,"tokensLeft":6,"tokensMax":7}""",
        )
        assertTrue(graded.graded)
        assertEquals(listOf(true, false), graded.points.map { it.covered })
        assertEquals(6, graded.tokensLeft)
        val down = json.decodeFromString<JudgeAnswerResponse>(
            """{"stars":1,"bestStars":2,"verdictCorrect":true,"graded":false,"pointsCovered":0,"points":[],
            "feedback":"","note":"Penilaian alasan sedang tidak tersedia","tokensLeft":7,"tokensMax":7}""",
        )
        assertFalse(down.graded)
        assertEquals("Penilaian alasan sedang tidak tersedia", down.note)
    }

    @Test fun requestEncodesModeAndOmitsMissingReasoning() {
        assertEquals("""{"verdict":2,"mode":"VERDICT_ONLY"}""", json.encodeToString(JudgeAnswerRequest.serializer(), JudgeAnswerRequest(2, JudgeMode.VERDICT_ONLY)))
        val full = json.encodeToString(JudgeAnswerRequest.serializer(), JudgeAnswerRequest(1, JudgeMode.FULL, "Karena adil"))
        assertTrue(full, full.contains(""""reasoning":"Karena adil""""))
    }

    // ---- State ----

    @Test fun verdictIsGradedInTheApp() {
        assertEquals(ready, ready.checkVerdict()) // nothing chosen yet
        val wrong = ready.chooseVerdict(0).checkVerdict()
        assertEquals(JudgePhase.VERDICT_CHECKED, wrong.phase)
        assertFalse(wrong.verdictCorrect)
        val right = ready.chooseVerdict(1).checkVerdict()
        assertTrue(right.verdictCorrect)
        assertTrue(right.canReason)
        assertNull(right.message)
        assertEquals(1, right.chooseVerdict(2).verdict) // locked after PERIKSA
    }

    @Test fun noTokensOrOfflineMeansVerdictOnly() {
        val noTokens = ready.copy(tokensLeft = 0).chooseVerdict(1).checkVerdict()
        assertFalse(noTokens.canReason)
        assertTrue(noTokens.message!!.contains("Token Hakim habis"))

        val checked = ready.chooseVerdict(1).checkVerdict()
        val tokens403 = checked.applyError(ApiException(403, "Token habis", "tokens"), JudgeMode.FULL)
        assertTrue(tokens403.noTokens)
        assertEquals(0, tokens403.tokensLeft)
        assertEquals(JudgePhase.VERDICT_CHECKED, tokens403.phase)

        val offline = checked.applyError(ApiException(0, "offline"), JudgeMode.FULL)
        assertTrue(offline.offline)
        assertFalse(offline.canReason)
        assertTrue(offline.message!!.contains("offline"))
    }

    @Test fun offlineVerdictOnlyIsGradedLocallyAndNotSaved() {
        val right = ready.chooseVerdict(1).checkVerdict().localVerdictOnly()
        assertEquals(JudgePhase.RESULT, right.phase)
        assertEquals(1, right.outcome!!.stars)
        assertFalse(right.outcome!!.saved)
        assertNotNull(right.outcome!!.note)
        assertEquals(0, ready.chooseVerdict(0).checkVerdict().localVerdictOnly().outcome!!.stars)
        assertEquals(listOf(1, 0), listOf(true, false).map(Stars::forJudgeVerdictOnly))
    }

    @Test fun serverResultUpdatesTokensAndBestStars() {
        val response = JudgeAnswerResponse(
            stars = 3, bestStars = 3, verdictCorrect = true, graded = true, pointsCovered = 2, feedback = "Hebat", tokensLeft = 2, tokensMax = 7,
        )
        val s = ready.chooseVerdict(1).checkVerdict().applyResponse(response)
        assertEquals(JudgePhase.RESULT, s.phase)
        assertEquals(2, s.tokensLeft)
        assertEquals(3, s.cases.single().bestStars)
        assertTrue(s.outcome!!.saved)
    }

    @Test fun reasoningRules() {
        assertEquals("Tulis alasanmu dulu, ya.", judgeReasoningError("   "))
        assertNotNull(judgeReasoningError("adil"))
        assertNull(judgeReasoningError("Karena semua anak berhak bermain bergantian."))
        assertNotNull(judgeReasoningError("a".repeat(501)))
    }
}
