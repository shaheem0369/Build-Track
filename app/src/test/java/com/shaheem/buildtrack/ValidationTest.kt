package com.shaheem.buildtrack

import com.shaheem.buildtrack.domain.*
import org.junit.Assert.*
import org.junit.Test

class ValidationTest {

    @Test
    fun validRegistration() {
        assertNull(Validation.registration("Eng. Perera", "engineer@buildtrack.lk", "BuildTrack#2026", "BuildTrack#2026"))
    }

    @Test
    fun rejectsMissingName() {
        assertNotNull(Validation.registration(" ", "engineer@buildtrack.lk", "BuildTrack#2026", "BuildTrack#2026"))
    }

    @Test
    fun rejectsWeakPassword() {
        assertNotNull(Validation.registration("Eng. Perera", "engineer@buildtrack.lk", "weakpass", "weakpass"))
    }

    @Test
    fun rejectsMismatchedPassword() {
        assertNotNull(Validation.registration("Eng. Perera", "engineer@buildtrack.lk", "BuildTrack#2026", "BuildTrack#2025"))
    }

    @Test
    fun validatesEmail() {
        assertNotNull(Validation.login("bad@", "pass1234"))
        assertNull(Validation.login("engineer@buildtrack.lk", "pass1234"))
    }

    @Test
    fun rejectsEmptyPassword() {
        assertNotNull(Validation.login("engineer@buildtrack.lk", ""))
    }

    @Test
    fun validDefectReport() {
        assertNull(
            Validation.defect(
                title = "Shear crack in Column C3",
                description = "Diagonal crack of width 1.5mm observed at connection joint.",
                projectId = "PRJ-COLOMBO-01",
                building = "Tower A",
                floor = "Floor 2",
                room = "Stairwell Core 1",
                lat = 6.9271,
                lng = 79.8612,
                photoExists = true
            )
        )
    }

    @Test
    fun rejectsMissingPhoto() {
        assertNotNull(
            Validation.defect(
                title = "Shear crack in Column C3",
                description = "Diagonal crack of width 1.5mm observed at connection joint.",
                projectId = "PRJ-COLOMBO-01",
                building = "Tower A",
                floor = "Floor 2",
                room = "Stairwell Core 1",
                lat = 6.9271,
                lng = 79.8612,
                photoExists = false
            )
        )
    }

    @Test
    fun rejectsMissingLocationDetails() {
        assertNotNull(
            Validation.defect(
                title = "Shear crack in Column C3",
                description = "Diagonal crack of width 1.5mm observed at connection joint.",
                projectId = "",
                building = "Tower A",
                floor = "Floor 2",
                room = "Stairwell Core 1",
                lat = 6.9271,
                lng = 79.8612,
                photoExists = true
            )
        )
        assertNotNull(
            Validation.defect(
                title = "Shear crack in Column C3",
                description = "Diagonal crack of width 1.5mm observed at connection joint.",
                projectId = "PRJ-COLOMBO-01",
                building = "",
                floor = "Floor 2",
                room = "Stairwell Core 1",
                lat = 6.9271,
                lng = 79.8612,
                photoExists = true
            )
        )
    }

    @Test
    fun rejectsInvalidCoordinates() {
        listOf(Double.NaN, Double.POSITIVE_INFINITY, 91.0, -95.0).forEach { badLat ->
            assertNotNull(
                Validation.defect(
                    title = "Shear crack in Column C3",
                    description = "Diagonal crack of width 1.5mm observed at connection joint.",
                    projectId = "PRJ-COLOMBO-01",
                    building = "Tower A",
                    floor = "Floor 2",
                    room = "Stairwell Core 1",
                    lat = badLat,
                    lng = 79.8612,
                    photoExists = true
                )
            )
        }
    }

    @Test
    fun rejectsShortDescription() {
        assertNotNull(
            Validation.defect(
                title = "Shear crack in Column C3",
                description = "Too short",
                projectId = "PRJ-COLOMBO-01",
                building = "Tower A",
                floor = "Floor 2",
                room = "Stairwell Core 1",
                lat = 6.9271,
                lng = 79.8612,
                photoExists = true
            )
        )
    }

    @Test
    fun qrRoundTrip() {
        val id = "12345678-1234-1234-1234-123456789abc"
        assertEquals(id, DefectQr.decode(DefectQr.encode(id)))
        // Backwards compatibility with previous fixmytown scheme
        assertEquals(id, DefectQr.decode("fixmytown://report/$id"))
    }

    @Test
    fun rejectsMaliciousQr() {
        listOf(
            "https://evil.test",
            "buildtrack://defect/../system",
            "buildtrack://defect/123",
            "buildtrack://defect/12345678-1234-1234-1234-123456789abc?token=secret"
        ).forEach {
            assertNull(DefectQr.decode(it))
        }
    }
}
