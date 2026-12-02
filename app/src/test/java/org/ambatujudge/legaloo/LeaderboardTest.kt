package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.Leaderboard
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.viewmodel.LeaderboardUiState
import org.ambatujudge.legaloo.viewmodel.lastUpdatedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class LeaderboardTest {
    private val json = ApiClient.json

    @Test fun parsesBoardWithMeInside() {
        val body = """{"entries":[{"rank":1,"displayName":"Siti R.","totalStars":42,"isMe":false},
            {"rank":5,"displayName":"Budi S.","totalStars":13,"isMe":true}],"me":{"rank":5,"displayName":"Budi S.","totalStars":13}}"""
        val b = json.decodeFromString<Leaderboard>(body)
        assertEquals(2, b.entries.size)
        assertTrue(b.entries[1].isMe)
        assertFalse(b.me.isOutside(b.entries))
    }

    @Test fun meOutsideTopAndUnranked() {
        val outside = json.decodeFromString<Leaderboard>(
            """{"entries":[{"rank":1,"displayName":"Siti R.","totalStars":42}],"me":{"rank":31,"displayName":"Budi S.","totalStars":2}}""",
        )
        assertFalse(outside.entries[0].isMe) // default
        assertTrue(outside.me.isOutside(outside.entries))
        val unranked = json.decodeFromString<Leaderboard>("""{"entries":[],"me":{"rank":null,"displayName":"Budi S.","totalStars":0}}""")
        assertNull(unranked.me.rank)
        assertFalse(unranked.me.isOutside(unranked.entries))
    }

    @Test fun cachedJsonRoundTrips() {
        val b = json.decodeFromString<Leaderboard>("""{"entries":[{"rank":1,"displayName":"Siti R.","totalStars":42}],"me":{"rank":null,"displayName":"Budi S.","totalStars":0}}""")
        assertEquals(b, json.decodeFromString(Leaderboard.serializer(), json.encodeToString(Leaderboard.serializer(), b)))
    }

    @Test fun lastUpdatedTexts() {
        val now = 1_800_000_000_000L
        assertEquals("Terakhir diperbarui baru saja", lastUpdatedText(now - 20_000, now))
        assertEquals("Terakhir diperbarui 5 menit lalu", lastUpdatedText(now - 5 * 60_000, now))
        assertEquals("Terakhir diperbarui 3 jam lalu", lastUpdatedText(now - 3 * 3_600_000, now))
        val old = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
            assertTrue(lastUpdatedText(now - 3 * 86_400_000L, now, Locale.forLanguageTag("id-ID")).startsWith("Terakhir diperbarui 12 Jan 2027"))
        } finally {
            TimeZone.setDefault(old)
        }
    }

    @Test fun staleOnlyWhenAFailedRefreshKeptACopy() {
        assertFalse(LeaderboardUiState().isStale)
        assertFalse(LeaderboardUiState(error = "offline").isStale)
        val board = Leaderboard(emptyList(), json.decodeFromString("""{"rank":null,"displayName":"B","totalStars":0}"""))
        assertTrue(LeaderboardUiState(board = board, error = "offline").isStale)
    }
}
