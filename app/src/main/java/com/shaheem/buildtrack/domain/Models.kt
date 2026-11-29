package com.shaheem.buildtrack.domain

import java.util.UUID

enum class UserRole(val label: String, val description: String) {
    SITE_ENGINEER("Site Engineer", "Reports site defects and captures field evidence"),
    HEAD_OFFICE_MANAGER("Head Office Manager", "Reviews reports, assigns personnel, sets deadlines"),
    SITE_SUPERVISOR("Site Supervisor", "Verifies corrective repairs and closes inspected defects")
}

enum class DefectStatus(val label: String) {
    PENDING("Pending"),
    ASSIGNED("Assigned"),
    IN_PROGRESS("In Progress"),
    READY_FOR_INSPECTION("Ready for Inspection"),
    RESOLVED("Resolved"),
    REJECTED("Rejected")
}

enum class DefectPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical")
}

enum class DefectCategory(val label: String) {
    STRUCTURAL("Structural Defect"),
    CONCRETE_CRACK("Concrete Crack"),
    PLUMBING("Plumbing Defect"),
    ELECTRICAL("Electrical Defect"),
    PAINTING("Painting Defect"),
    PLASTERING("Plastering Defect"),
    WATERPROOFING("Waterproofing Defect"),
    FLOORING_TILING("Flooring and Tiling"),
    DOORS_WINDOWS("Door and Window Defect"),
    SAFETY_HAZARD("Safety Hazard"),
    INCOMPLETE_WORK("Incomplete Work"),
    OTHER("Other Defect")
}

enum class PhotoType(val label: String) {
    BEFORE("Before Repair"),
    AFTER("After Repair")
}

enum class SyncStatus(val label: String) {
    PENDING_SYNC("Pending Sync"),
    SYNCING("Syncing"),
    SYNCED("Synced"),
    SYNC_FAILED("Sync Failed");
    companion object {
        val PENDING = PENDING_SYNC
        val FAILED = SYNC_FAILED
    }
}

object Validation {
    fun login(email: String, password: String): String? = when {
        !email.trim().matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) -> "Enter a valid email address."
        password.isBlank() -> "Enter your password."
        else -> null
    }

    fun registration(name: String, email: String, password: String, confirm: String): String? = when {
        name.trim().length !in 2..80 -> "Your name must contain 2–80 characters."
        login(email, password) != null -> login(email, password)
        password.length < 8 || password.none { it.isDigit() } || password.none { it.isLetter() } ->
            "Use at least 8 characters with a letter and a number."
        password != confirm -> "Passwords do not match."
        else -> null
    }

    fun defect(
        title: String,
        description: String,
        projectId: String,
        building: String,
        floor: String,
        room: String,
        lat: Double?,
        lng: Double?,
        photoExists: Boolean
    ): String? = when {
        title.trim().length !in 5..100 -> "Enter a defect title of 5–100 characters."
        description.trim().length !in 15..2000 -> "Describe the defect in 15–2000 characters."
        projectId.isBlank() -> "Select an authorized construction project."
        building.trim().length !in 1..50 -> "Specify the building or block (e.g. Tower A)."
        floor.trim().length !in 1..30 -> "Specify the floor (e.g. Floor 2 or Basement)."
        room.trim().length !in 1..50 -> "Specify the room or area (e.g. Room 204 or Stairwell)."
        lat == null || lng == null || !lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0 ->
            "Provide valid construction site GPS coordinates."
        !photoExists -> "Capture at least one defect photograph as evidence."
        else -> null
    }
}

object DefectQr {
    fun encode(id: String) = "buildtrack://defect/$id"
    fun decode(value: String): String? {
        val id = value.removePrefix("buildtrack://defect/").removePrefix("fixmytown://report/")
        if ((value != encode(id) && value != "fixmytown://report/$id") ||
            !id.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))) {
            return null
        }
        return runCatching { UUID.fromString(id).toString() }.getOrNull()
    }
}

