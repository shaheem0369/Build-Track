package com.shaheem.buildtrack.domain

data class ProjectInput(val name: String, val description: String, val address: String, val buildings: String,
    val latitude: Double?, val longitude: Double?, val startDate: Long, val expectedCompletionDate: Long, val status: String = "ACTIVE") {
    fun error(): String? = when {
        name.trim().length !in 3..200 -> "Enter a project name of 3–200 characters."
        description.trim().length !in 10..2000 -> "Enter a project description of 10–2000 characters."
        address.trim().length !in 3..300 -> "Enter a site address of 3–300 characters."
        buildings.trim().length !in 1..300 -> "Enter building or block information."
        latitude == null || longitude == null || !latitude.isFinite() || !longitude.isFinite() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0 -> "Enter valid site coordinates."
        startDate <= 0 || expectedCompletionDate < startDate -> "Choose a start date and a completion date on or after it."
        status !in listOf("ACTIVE", "ON_HOLD", "COMPLETED", "ARCHIVED") -> "Choose a valid project status."
        else -> null
    }
}
data class StaffDirectoryEntry(val uid: String, val fullName: String, val email: String, val role: UserRole)
enum class DeadlineState { WITHIN_DEADLINE, APPROACHING, OVERDUE, CLOSED, NOT_SET }
object Deadlines {
    fun state(deadline: Long, status: String, now: Long): DeadlineState = when {
        status in listOf("RESOLVED", "REJECTED") -> DeadlineState.CLOSED
        deadline <= 0 -> DeadlineState.NOT_SET
        now > deadline -> DeadlineState.OVERDUE
        deadline - now <= 86_400_000 -> DeadlineState.APPROACHING
        else -> DeadlineState.WITHIN_DEADLINE
    }
    fun remaining(deadline: Long, now: Long): String {
        val minutes = kotlin.math.abs(deadline - now) / 60_000
        return "${minutes / 1440}d ${(minutes % 1440) / 60}h ${minutes % 60}m ${if (now > deadline) "overdue" else "remaining"}"
    }
}
