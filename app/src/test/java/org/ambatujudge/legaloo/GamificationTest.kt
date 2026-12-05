package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.BorderCatalog
import org.ambatujudge.legaloo.data.BorderTier
import org.ambatujudge.legaloo.data.CoinRules
import org.ambatujudge.legaloo.data.DragScenes
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.data.LessonDto
import org.ambatujudge.legaloo.data.StoreBorderDto
import org.ambatujudge.legaloo.data.BorderStyle
import org.ambatujudge.legaloo.data.CoinWallet
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.data.SyncResponse
import org.ambatujudge.legaloo.data.remote.ApiClient
import kotlinx.serialization.builtins.ListSerializer
import org.ambatujudge.legaloo.data.Stars
import org.ambatujudge.legaloo.data.UnitKind
import org.ambatujudge.legaloo.notifications.ReminderScheduler
import org.ambatujudge.legaloo.notifications.ReminderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class GamificationTest {
    private val monday = LocalDate.of(2026, 11, 30)

    @Test fun weeklyStreakStartsOnMondayAndStopsAtFive() {
        assertEquals(1, CoinRules.weeklyStreak(12, monday))              // long streak, but the week just began
        assertEquals(3, CoinRules.weeklyStreak(12, monday.plusDays(2)))  // Wednesday
        assertEquals(5, CoinRules.weeklyStreak(12, monday.plusDays(6)))  // Sunday: capped at 5
        assertEquals(2, CoinRules.weeklyStreak(2, monday.plusDays(4)))   // short streak stays short
        assertEquals(0, CoinRules.weeklyStreak(0, monday.plusDays(4)))
    }

    @Test fun multiplierFromDayThreeAndFive() {
        assertEquals(1.0, CoinRules.multiplier(2), 0.0)
        assertEquals(1.5, CoinRules.multiplier(3), 0.0)
        assertEquals(1.5, CoinRules.multiplier(4), 0.0)
        assertEquals(2.0, CoinRules.multiplier(5), 0.0)
    }

    @Test fun onlyNewStarsPay() {
        assertEquals(30, CoinRules.coinsFor(previousBest = 0, newBest = 3, weeklyStreak = 1))
        assertEquals(10, CoinRules.coinsFor(previousBest = 2, newBest = 3, weeklyStreak = 0))
        assertEquals(0, CoinRules.coinsFor(previousBest = 3, newBest = 3, weeklyStreak = 5))
        assertEquals(0, CoinRules.coinsFor(previousBest = 3, newBest = 1, weeklyStreak = 5))
        assertEquals(15, CoinRules.coinsFor(previousBest = 0, newBest = 1, weeklyStreak = 3))
        assertEquals(60, CoinRules.coinsFor(previousBest = 0, newBest = 3, weeklyStreak = 5))
    }

    @Test fun multiplierLabel() {
        assertEquals("×1,5", CoinRules.multiplierLabel(1.5))
        assertEquals("×2", CoinRules.multiplierLabel(2.0))
    }

    @Test fun storeHasThreeSimpleTwoGradientOnePattern() {
        assertEquals(3, BorderCatalog.all.count { it.tier == BorderTier.SIMPLE })
        assertEquals(2, BorderCatalog.all.count { it.tier == BorderTier.GRADIENT })
        assertEquals(1, BorderCatalog.all.count { it.tier == BorderTier.PATTERN })
        assertEquals(100, BorderCatalog.all.minOf { it.price })
        assertEquals(500, BorderCatalog.all.single { it.tier == BorderTier.PATTERN }.price)
        // More complex costs more.
        assertTrue(BorderCatalog.all.filter { it.tier == BorderTier.SIMPLE }.maxOf { it.price } < BorderCatalog.all.filter { it.tier == BorderTier.GRADIENT }.minOf { it.price })
    }

    @Test fun nextReminderSkipsUnchosenDaysAndPastTimes() {
        val zone = ZoneId.of("Asia/Jakarta")
        val weekdays = ReminderSettings(enabled = true, hour = 19, minute = 0, days = setOf(0, 1, 2, 3, 4))
        val mondayMorning = ZonedDateTime.of(2026, 11, 30, 8, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2026, 11, 30, 19, 0, 0, 0, zone), ReminderScheduler.nextTrigger(weekdays, mondayMorning))
        val fridayNight = ZonedDateTime.of(2026, 12, 4, 20, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2026, 12, 7, 19, 0, 0, 0, zone), ReminderScheduler.nextTrigger(weekdays, fridayNight)) // next Monday
        val exactlyAtTime = ZonedDateTime.of(2026, 11, 30, 19, 0, 0, 0, zone)
        assertEquals(ZonedDateTime.of(2026, 12, 1, 19, 0, 0, 0, zone), ReminderScheduler.nextTrigger(weekdays, exactlyAtTime))
        assertNull(ReminderScheduler.nextTrigger(weekdays.copy(days = emptySet()), mondayMorning))
    }

    /** `GET /courses/101/levels/5/lesson` as the backend sends SD bab 1's practice level. */
    private val practiceLesson = """{"courseId":101,"levelId":5,"type":"PRACTICE","title":"Ayo Praktik Aturan!","unitKind":"PRACTICE","steps":[
        {"position":1,"kind":"READ","modeLabel":"MODE PRAKTIK","title":"Aturan ada di mana-mana","mascotMessage":"Ayo!",
         "content":{"paragraphs":["Di rumah ada aturan."],"keyPoints":["Buang sampah pada tempatnya"]}},
        {"position":2,"kind":"DRAG","modeLabel":"MODE MAIN","title":null,"mascotMessage":"Kelas bersih",
         "content":{"question":"Bungkusnya dibuang ke mana?","scene":"CLASSROOM","item":{"id":"trash","label":"bungkus jajan","startX":0.5,"startY":0.97},
           "zones":[{"id":"jendela","label":"Jendela","x":0.37,"y":0.06,"w":0.26,"h":0.34,"reaction":"MESSY"},
                    {"id":"sampah","label":"Tempat sampah","x":0.74,"y":0.5,"w":0.24,"h":0.4,"correct":true,"reaction":"DROP_IN"}]}},
        {"position":3,"kind":"DRAG","modeLabel":"MODE MAIN","mascotMessage":null,
         "content":{"question":"Kembalikan buku","scene":"CLASSROOM","item":{"id":"book","label":"buku","startX":0.5,"startY":0.97},
           "zones":[{"id":"rak","label":"Rak buku","x":0.02,"y":0.18,"w":0.25,"h":0.6,"correct":true,"reaction":"DROP_IN"},
                    {"id":"kolong","label":"Kolong meja","x":0.35,"y":0.62,"w":0.3,"h":0.2,"reaction":"MESSY"}]}},
        {"position":4,"kind":"DRAG","modeLabel":"MODE MAIN","mascotMessage":"Di jalan",
         "content":{"question":"Bantu Rina","scene":"CROSSING_STREET","item":{"id":"rina","label":"Rina","startX":0.2,"startY":0.36},
           "zones":[{"id":"zebra","label":"Zebra cross","x":0.4,"y":0.38,"w":0.2,"h":0.42,"correct":true,"reaction":"SAFE_CROSS"},
                    {"id":"kiri","label":"Kiri","x":0.0,"y":0.38,"w":0.39,"h":0.42,"reaction":"CAR_HONK"}]}}]}"""

    @Test fun serverPracticeLevelIsPlayable() {
        val lesson = ApiClient.json.decodeFromString(LessonDto.serializer(), practiceLesson).toLesson()
        assertEquals(UnitKind.PRACTICE, lesson.unitKind)
        assertEquals(4, lesson.steps.size) // READ + 3 DRAG, none skipped as undrawable
        val drags = lesson.steps.mapNotNull { it.content as? StepContent.Drag }
        assertEquals(listOf("trash", "book", "rina"), drags.map { it.item.id })
        assertEquals(DragScenes.CLASSROOM, drags[0].scene)
        assertEquals(DragScenes.DROP_IN, drags[0].zones.single { it.correct }.reaction)
        assertEquals(3, Stars.forLevel(LevelType.PRACTICE, UnitKind.PRACTICE, attempts = 1, correctCount = 3))
        assertEquals(2, Stars.forLevel(LevelType.PRACTICE, UnitKind.PRACTICE, attempts = 1, correctCount = 2))
        assertTrue(UnitKind.PRACTICE.givesStars)
    }

    @Test fun storeBordersFromServer() {
        val list = ApiClient.json.decodeFromString(
            ListSerializer(StoreBorderDto.serializer()),
            """[{"id":"solid_blue","name":"Biru Baru","price":120,"tier":"SIMPLE","style":{"type":"solid","color":"#1F4FA3"},"owned":true},
                {"id":"gradient_sunset","name":"Senja","price":350,"tier":"GRADIENT","style":{"type":"gradient","colors":["#FAB826","#F0629B"]}},
                {"id":"pattern_stars","name":"Malam","price":500,"tier":"PATTERN","style":{"type":"stars","base":"#1B2A4E","accent":"#3A5BA8","star":"#FAB826"}},
                {"id":"solid_red","name":"Merah","price":150,"tier":"SIMPLE","style":{"type":"hologram"}},
                {"id":"unknown_new","name":"Baru","price":900,"tier":"FANCY","style":{"type":"hologram"}}]""",
        ).mapNotNull { it.toAvatarBorder() }
        assertEquals(listOf("solid_blue", "gradient_sunset", "pattern_stars", "solid_red"), list.map { it.id }) // undrawable new one dropped
        assertEquals("Biru Baru", list[0].name)                         // name and price from the server
        assertEquals(120, list[0].price)
        assertEquals(BorderStyle.Solid(0xFF1F4FA3), list[0].style)
        assertEquals(BorderStyle.Gradient(listOf(0xFFFAB826, 0xFFF0629B)), list[1].style)
        assertEquals(BorderStyle.StarPattern(0xFF1B2A4E, 0xFF3A5BA8, 0xFFFAB826), list[2].style)
        assertEquals(BorderCatalog.byId("solid_red")!!.style, list[3].style) // unknown style type: drawn by id
    }

    @Test fun serverCoinsSetTheBalance() {
        val reward = CoinWallet.onServerCoins(earned = 60, multiplier = 2.0, balance = 160, weeklyStreak = 5, animate = false)!!
        assertEquals(60, reward.coins)
        assertEquals(100, reward.balanceBefore)
        assertEquals(160, reward.balanceAfter)
        assertEquals(160, CoinWallet.state.value.coins)
        assertEquals(5, CoinWallet.state.value.weeklyStreak)
        // A retry already applied: 0 coins, balance kept, no animation.
        assertNull(CoinWallet.onServerCoins(earned = 0, multiplier = 2.0, balance = 160, weeklyStreak = 5))
        // A server without coin fields changes nothing.
        assertNull(CoinWallet.onServerCoins(earned = null, multiplier = null, balance = null, weeklyStreak = 5))
        assertEquals(160, CoinWallet.state.value.coins)
    }

    @Test fun responsesCarryCoins() {
        val sync = ApiClient.json.decodeFromString(
            SyncResponse.serializer(),
            """{"results":[{"clientId":"a","status":"APPLIED","stars":2,"coinsEarned":40,"coinMultiplier":2.0,"detail":null},
                {"clientId":"b","status":"DUPLICATE","stars":null,"coinsEarned":0,"coinMultiplier":null,"detail":null}],
               "courses":[],"progress":{"userName":"Budi","streakCount":3,"minutesStudied":0,"dailyGoalMinutes":10,"week":[],"currentCourseId":101,"currentUnitNumber":6},
               "coinsBalance":200}""",
        )
        assertEquals(200, sync.coinsBalance)
        assertEquals(40, sync.results[0].coinsEarned)
        assertNull(sync.results[1].coinMultiplier)
    }
}
