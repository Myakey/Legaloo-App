package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.PROFILE_FIELD_BIO
import org.ambatujudge.legaloo.data.PROFILE_FIELD_BORDER
import org.ambatujudge.legaloo.data.PROFILE_UPDATE
import org.ambatujudge.legaloo.data.ProfileUpdateRequest
import org.ambatujudge.legaloo.data.RejectedResult
import org.ambatujudge.legaloo.data.SyncEvent
import org.ambatujudge.legaloo.data.SyncResult
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.data.WalletState
import org.ambatujudge.legaloo.data.profileEditId
import org.ambatujudge.legaloo.data.rejectedMessage
import org.ambatujudge.legaloo.data.rejectedResults
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.data.withEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineQueueTest {
    @Test fun aProfileFieldHasOneQueueSlotPerAccount() {
        // Same field and account: the newer change replaces the older one (last write wins).
        assertEquals(profileEditId(PROFILE_FIELD_BIO, "budi"), profileEditId(PROFILE_FIELD_BIO, "budi"))
        assertNotEquals(profileEditId(PROFILE_FIELD_BIO, "budi"), profileEditId(PROFILE_FIELD_BORDER, "budi"))
        assertNotEquals(profileEditId(PROFILE_FIELD_BIO, "budi"), profileEditId(PROFILE_FIELD_BIO, "siti"))
    }

    @Test fun queuedProfileChangesShowOverTheServerCopy() {
        val server = WalletState(coins = 120, ownedBorders = listOf("solid_blue"), bio = "lama", fromServer = true)
        assertEquals(server, server.withEdits(emptyList()))

        val shown = server.withEdits(listOf(ProfileUpdateRequest(bio = "baru"), ProfileUpdateRequest(equippedBorder = "solid_blue")))
        assertEquals("baru", shown.bio)
        assertEquals("solid_blue", shown.equippedBorder)
        assertEquals(120, shown.coins) // coins are never changed offline

        assertNull(shown.withEdits(listOf(ProfileUpdateRequest(clearBorder = true))).equippedBorder)
        assertEquals("baru", shown.withEdits(listOf(ProfileUpdateRequest(clearBorder = true))).bio)
    }

    @Test fun rejectedResultsAreKeptForTheNotice() {
        val results = listOf(
            SyncResult(clientId = "a", status = "APPLIED"),
            SyncResult(clientId = "b", status = "REJECTED", detail = "Level masih terkunci"),
            SyncResult(clientId = "c", status = "DUPLICATE"),
        )
        val rejected = rejectedResults(results) { id -> if (id == "b") SyncEvent.LEVEL_COMPLETE else null }
        assertEquals(listOf(RejectedResult("b", SyncEvent.LEVEL_COMPLETE, "Level masih terkunci")), rejected)
        assertEquals("Hasil level yang dimainkan offline ditolak server: Level masih terkunci", rejectedMessage(rejected.single()))
        assertEquals("Perubahan profil yang dibuat offline ditolak server.", rejectedMessage(RejectedResult("x", PROFILE_UPDATE)))
    }

    @Test fun anUnreadableAnswerIsNotOffline() {
        // A parsing bug must show an error, never be queued as if the phone were offline.
        val e = assertThrows(ApiException::class.java) { ApiClient.decode<UserProgress>("{ not json") }
        assertEquals(ApiException.UNREADABLE, e.status)
        assertFalse(e.isOffline)
        assertTrue(ApiException(ApiException.OFFLINE, ApiClient.NETWORK_ERROR).isOffline)
    }
}
