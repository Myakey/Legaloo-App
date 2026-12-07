package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.SyncStatus
import org.ambatujudge.legaloo.data.syncStatusOf
import org.ambatujudge.legaloo.ui.components.syncStatusLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncStatusTest {
    @Test fun offlineWinsOverEverything() {
        assertEquals(SyncStatus.Offline(0), syncStatusOf(online = false, pending = 0, syncing = false))
        assertEquals(SyncStatus.Offline(3), syncStatusOf(online = false, pending = 3, syncing = true))
    }

    @Test fun onlineWithEmptyQueueIsSyncedEvenWhileASyncRuns() {
        assertEquals(SyncStatus.Synced, syncStatusOf(online = true, pending = 0, syncing = false))
        // Home starts a sync on every visit; with nothing queued the chip must not flicker.
        assertEquals(SyncStatus.Synced, syncStatusOf(online = true, pending = 0, syncing = true))
    }

    @Test fun onlineWithQueueIsSyncingOrPending() {
        assertEquals(SyncStatus.Syncing(2), syncStatusOf(online = true, pending = 2, syncing = true))
        assertEquals(SyncStatus.Pending(2), syncStatusOf(online = true, pending = 2, syncing = false))
    }

    @Test fun labels() {
        assertEquals("Tersinkron", syncStatusLabel(SyncStatus.Synced))
        assertEquals("Menyinkronkan 2 hasil…", syncStatusLabel(SyncStatus.Syncing(2)))
        assertEquals("2 menunggu sinkron", syncStatusLabel(SyncStatus.Pending(2)))
        assertEquals("Offline", syncStatusLabel(SyncStatus.Offline(0)))
        assertEquals("Offline · 4 belum terkirim", syncStatusLabel(SyncStatus.Offline(4)))
    }
}
