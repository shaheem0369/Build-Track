package com.shaheem.buildtrack

import com.shaheem.buildtrack.data.local.DefectEntity
import com.shaheem.buildtrack.domain.DefectCategory
import com.shaheem.buildtrack.domain.DefectPriority
import com.shaheem.buildtrack.domain.DefectStatus
import com.shaheem.buildtrack.domain.SyncStatus
import org.junit.Assert.*
import org.junit.Test

class SyncStateTransitionTest {

    private fun baseDefect(id: String = "defect-101") = DefectEntity(
        localId = id,
        remoteId = null,
        ownerUserId = "eng-perera",
        projectId = "PRJ-COLOMBO-01",
        title = "Concrete honeycomb in beam B12",
        description = "Gravel pockets visible following formwork stripping.",
        category = DefectCategory.CONCRETE_CRACK.name,
        priority = DefectPriority.HIGH.name,
        building = "Tower A",
        floor = "Floor 4",
        room = "Grid 4-C",
        latitude = 6.9271,
        longitude = 79.8612,
        status = DefectStatus.PENDING.name,
        createdAt = 1000L,
        updatedAt = 1000L,
        syncStatus = SyncStatus.PENDING.name,
        revision = 1L
    )

    @Test
    fun newDefectStartsInPendingSync() {
        val d = baseDefect()
        assertEquals(SyncStatus.PENDING.name, d.syncStatus)
        assertNull(d.remoteId)
        assertEquals(1L, d.revision)
    }

    @Test
    fun transitionsFromPendingToSyncing() {
        val d = baseDefect()
        val syncing = d.copy(syncStatus = SyncStatus.SYNCING.name)
        assertEquals(SyncStatus.SYNCING.name, syncing.syncStatus)
        assertEquals(d.revision, syncing.revision)
    }

    @Test
    fun transitionsFromSyncingToSyncedOnServerAcknowledge() {
        val syncing = baseDefect().copy(syncStatus = SyncStatus.SYNCING.name)
        val remoteStoragePath = "defects/eng-perera/defect-101/before_1.jpg"
        val synced = syncing.copy(
            remoteId = syncing.localId,
            imageRemoteUrl = remoteStoragePath,
            syncStatus = SyncStatus.SYNCED.name,
            syncError = ""
        )
        assertEquals(SyncStatus.SYNCED.name, synced.syncStatus)
        assertEquals("defect-101", synced.remoteId)
        assertEquals(remoteStoragePath, synced.imageRemoteUrl)
    }

    @Test
    fun transitionsFromSyncingToFailedOnNetworkError() {
        val syncing = baseDefect().copy(syncStatus = SyncStatus.SYNCING.name)
        val errorMsg = "Network timeout uploading defect photo."
        val failed = syncing.copy(syncStatus = SyncStatus.FAILED.name, syncError = errorMsg)
        assertEquals(SyncStatus.FAILED.name, failed.syncStatus)
        assertEquals(errorMsg, failed.syncError)
    }

    @Test
    fun localEditIncrementsRevisionAndForcesPendingSync() {
        val synced = baseDefect().copy(
            remoteId = "defect-101",
            syncStatus = SyncStatus.SYNCED.name,
            revision = 1L
        )
        val edited = synced.copy(
            title = "Severe honeycomb and rebar exposure in beam B12",
            revision = synced.revision + 1L,
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = 2000L
        )
        assertEquals(2L, edited.revision)
        assertEquals(SyncStatus.PENDING.name, edited.syncStatus)
    }

    @Test
    fun compareAndSetRevisionPreventsStaleAcknowledgment() {
        val original = baseDefect() // revision = 1
        val syncPassRevision = original.revision

        // User makes another local edit while upload was executing
        val concurrentEdit = original.copy(
            description = "Updated with ultrasonic testing findings",
            revision = original.revision + 1L, // revision = 2
            syncStatus = SyncStatus.PENDING.name
        )

        val canAcknowledge = concurrentEdit.revision == syncPassRevision
        assertFalse("Stale upload acknowledgment must not mark newer revision as synced", canAcknowledge)
        assertEquals(SyncStatus.PENDING.name, concurrentEdit.syncStatus)
    }

    @Test
    fun softDeleteMarksTombstone() {
        val synced = baseDefect().copy(remoteId = "defect-101", syncStatus = SyncStatus.SYNCED.name)
        val deleted = synced.copy(isDeleted = true, revision = synced.revision + 1, syncStatus = SyncStatus.PENDING.name)
        assertTrue(deleted.isDeleted)
        assertEquals(SyncStatus.PENDING.name, deleted.syncStatus)
    }
}
