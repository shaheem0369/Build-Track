package com.shaheem.buildtrack

import com.shaheem.buildtrack.data.local.DefectEntity
import com.shaheem.buildtrack.domain.DefectCategory
import com.shaheem.buildtrack.domain.DefectPriority
import com.shaheem.buildtrack.domain.DefectStatus
import com.shaheem.buildtrack.domain.SyncStatus
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class DefectFilterTest {

    private lateinit var defects: List<DefectEntity>

    private fun createDefect(
        id: String,
        project: String,
        title: String,
        description: String,
        category: DefectCategory,
        priority: DefectPriority,
        building: String,
        room: String,
        status: DefectStatus,
        createdAt: Long
    ) = DefectEntity(
        localId = id,
        remoteId = id,
        ownerUserId = "eng-1",
        ownerName = "Eng. Silva",
        projectId = project,
        projectName = project,
        title = title,
        description = description,
        category = category.name,
        priority = priority.name,
        building = building,
        floor = "Floor 2",
        room = room,
        latitude = 6.9271,
        longitude = 79.8612,
        status = status.name,
        createdAt = createdAt,
        updatedAt = createdAt,
        syncStatus = SyncStatus.SYNCED.name
    )

    @Before
    fun setup() {
        defects = listOf(
            createDefect("1", "PRJ-COLOMBO-01", "Shear crack in column C4", "Structural diagonal shear crack", DefectCategory.STRUCTURAL, DefectPriority.CRITICAL, "Tower A", "Basement", DefectStatus.PENDING, 1000L),
            createDefect("2", "PRJ-COLOMBO-01", "Severe plumbing pipe leak", "Pressurized waterline connector failure", DefectCategory.PLUMBING, DefectPriority.HIGH, "Tower A", "Room 204", DefectStatus.ASSIGNED, 2000L),
            createDefect("3", "PRJ-CINNAMON-02", "Uneven plastering finish", "Hollow sounding plaster over masonry wall", DefectCategory.PLASTERING, DefectPriority.LOW, "Block B", "Corridor", DefectStatus.IN_PROGRESS, 3000L),
            createDefect("4", "PRJ-CINNAMON-02", "Basement waterproofing seepage", "Water ingress through retaining wall joint", DefectCategory.WATERPROOFING, DefectPriority.CRITICAL, "Block B", "Pump Room", DefectStatus.READY_FOR_INSPECTION, 4000L),
            createDefect("5", "PRJ-KANDY-03", "Exposed electrical conduits", "Unterminated wiring near passenger lift", DefectCategory.ELECTRICAL, DefectPriority.HIGH, "Terminal C", "Lift Lobby", DefectStatus.RESOLVED, 5000L)
        )
    }

    @Test
    fun filtersByConstructionProject() {
        val colomboOnly = defects.filter { it.projectId == "PRJ-COLOMBO-01" }
        assertEquals(2, colomboOnly.size)
        assertTrue(colomboOnly.all { it.projectId == "PRJ-COLOMBO-01" })
    }

    @Test
    fun filtersByCategory() {
        val structural = defects.filter { DefectCategory.valueOf(it.category) == DefectCategory.STRUCTURAL }
        assertEquals(1, structural.size)
        assertEquals("1", structural.first().localId)
    }

    @Test
    fun filtersByPriority() {
        val critical = defects.filter { DefectPriority.valueOf(it.priority) == DefectPriority.CRITICAL }
        assertEquals(2, critical.size)
        assertTrue(critical.all { it.priority == DefectPriority.CRITICAL.name })
    }

    @Test
    fun filtersByStatus() {
        val readyForInspection = defects.filter { DefectStatus.valueOf(it.status) == DefectStatus.READY_FOR_INSPECTION }
        assertEquals(1, readyForInspection.size)
        assertEquals("4", readyForInspection.first().localId)
    }

    @Test
    fun searchesByBuildingAndRoom() {
        val search = "Basement"
        val results = defects.filter {
            it.title.contains(search, true) || it.building.contains(search, true) || it.room.contains(search, true)
        }
        assertEquals(2, results.size) // One in room Basement, one in title/desc Basement
    }

    @Test
    fun sortsByDateNewestFirst() {
        val sorted = defects.sortedByDescending { it.createdAt }
        assertEquals("5", sorted.first().localId)
        assertEquals("1", sorted.last().localId)
    }

    @Test
    fun sortsByDateOldestFirst() {
        val sorted = defects.sortedBy { it.createdAt }
        assertEquals("1", sorted.first().localId)
        assertEquals("5", sorted.last().localId)
    }
}
