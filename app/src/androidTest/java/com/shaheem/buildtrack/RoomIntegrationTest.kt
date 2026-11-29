package com.shaheem.buildtrack

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shaheem.buildtrack.data.local.*
import com.shaheem.buildtrack.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomIntegrationTest {
    private lateinit var db: BuildTrackDatabase

    private fun defect(id: String = "def-1", uid: String = "eng-silva") = DefectEntity(
        localId = id,
        ownerUserId = uid,
        ownerName = "Eng. Silva",
        projectId = "PRJ-COLOMBO-01",
        projectName = "Lotus Tower",
        title = "Beam deflection observed",
        description = "Deflection exceeds allowable tolerance on transfer slab.",
        category = DefectCategory.STRUCTURAL.name,
        priority = DefectPriority.HIGH.name,
        building = "Tower A",
        floor = "Floor 5",
        room = "Core B",
        latitude = 6.9271,
        longitude = 79.8612,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            BuildTrackDatabase::class.java
        ).build()
    }

    @After
    fun close() {
        db.close()
    }

    @Test
    fun createReadUpdateDeleteAndFilter() = runBlocking {
        val dao = db.defects()
        dao.put(defect())
        dao.put(defect("def-2", "eng-other"))

        assertEquals(2, dao.observeAll().first().size)
        assertEquals(1, dao.pending("eng-silva").size)

        dao.put(dao.get("def-1")!!.copy(title = "Updated Defect Title", revision = 2))
        assertEquals("Updated Defect Title", dao.get("def-1")!!.title)

        dao.put(dao.get("def-1")!!.copy(isDeleted = true, revision = 3))
        assertEquals(1, dao.observeAll().first().size)
        assertTrue(dao.pending("eng-silva").single().isDeleted)
    }

    @Test
    fun uploadAcknowledgementProtectsNewerLocalEdit() = runBlocking {
        val dao = db.defects()
        dao.put(defect())
        dao.state("def-1", 1, SyncStatus.SYNCING.name)
        assertEquals(SyncStatus.SYNCING.name, dao.get("def-1")!!.syncStatus)

        // Local edit happens before acknowledgement arrives
        dao.put(defect().copy(revision = 2, title = "Newer local edit on site"))

        // Stale upload acknowledgment for revision 1
        dao.acknowledge("def-1", 1, "old_remote.jpg")
        assertEquals(SyncStatus.PENDING.name, dao.get("def-1")!!.syncStatus)
        assertEquals("Newer local edit on site", dao.get("def-1")!!.title)
    }

    @Test
    fun authorizedProjectsPersistAndRevocationHidesThem() = runBlocking {
        val dao = db.projects()
        dao.putProjects(
            listOf(ProjectEntity("site-a", "Site A", "Test project", "Test address", 6.9, 79.8, authorized = true),
                ProjectEntity("untrusted", "Old seed", "Not authorized", "Unknown", 0.0, 0.0))
        )
        val list = dao.observeProjects().first()
        assertEquals(1, list.size)
        assertNotNull(dao.get("site-a"))
        dao.revokeAbsent(emptyList())
        assertTrue(dao.observeProjects().first().isEmpty())
        assertNotNull(dao.get("site-a")) // Revocation hides data without destroying pending work.
    }
    @Test fun pendingRepairEvidenceForAnotherOwnerSurvivesReopen() = runBlocking {
        val context=ApplicationProvider.getApplicationContext<android.content.Context>()
        val name="repair-persistence-${System.nanoTime()}.db"
        val photo=java.io.File(context.filesDir,"test-repair-${System.nanoTime()}.jpg").apply { writeBytes(byteArrayOf(1,2,3)) }
        val first=Room.databaseBuilder(context,BuildTrackDatabase::class.java,name).build()
        first.defects().put(defect().copy(ownerUserId="someone-else",actionUserId="assignee",pendingAction="REPAIR",repairLocalPath=photo.absolutePath,actionNote="Completed repair evidence.",operationId="stable-operation",syncStatus=SyncStatus.PENDING.name))
        first.close()
        val reopened=Room.databaseBuilder(context,BuildTrackDatabase::class.java,name).build()
        try {
            val pending=reopened.defects().pending("assignee").single()
            assertEquals("stable-operation",pending.operationId)
            assertEquals("Completed repair evidence.",pending.actionNote)
            assertTrue(java.io.File(pending.repairLocalPath).exists())
            assertTrue(reopened.defects().pending("someone-else").isEmpty())
        } finally { reopened.close();context.deleteDatabase(name);photo.delete() }
    }
    @Test fun serverRefreshRetainsLegacyAndPendingEvidence() = runBlocking {
        val dao = db.defects()
        dao.put(defect("legacy").copy(syncStatus = "SYNCED", metadataSyncStatus = "SYNCED", evidenceStatus = "LEGACY", imageLocalPath = "/private/saved.jpg"))
        dao.put(defect("repair").copy(ownerUserId = "other", actionUserId = "eng-silva", pendingAction = "REPAIR"))
        dao.put(defect("confirmed").copy(syncStatus = "SYNCED", metadataSyncStatus = "SYNCED", evidenceStatus = "UPLOADED", imageRemoteUrl = "confirmed.jpg"))
        dao.pruneProject("PRJ-COLOMBO-01", emptyList())
        dao.pruneSynced(emptyList())
        assertNotNull(dao.get("legacy")); assertNotNull(dao.get("repair")); assertNull(dao.get("confirmed"))
    }
}
