package com.shaheem.buildtrack.domain

/** The UI and repository share this policy; Firestore rules independently enforce it. */
object Workflow {
    fun role(claims: Map<String, Any>): UserRole = UserRole.entries.firstOrNull { it.name == claims["role"] } ?: UserRole.SITE_ENGINEER
    fun canRepair(role: UserRole, uid: String, assignee: String): Boolean = uid.isNotBlank() && uid == assignee && role in listOf(UserRole.SITE_ENGINEER, UserRole.SITE_SUPERVISOR)
    fun canTransition(role: UserRole, from: DefectStatus, to: DefectStatus, assigned: Boolean, hasEvidence: Boolean): Boolean = when {
        role == UserRole.HEAD_OFFICE_MANAGER && from in listOf(DefectStatus.PENDING, DefectStatus.ASSIGNED) && to == DefectStatus.ASSIGNED -> true
        role == UserRole.HEAD_OFFICE_MANAGER && from in listOf(DefectStatus.PENDING, DefectStatus.ASSIGNED) && to == DefectStatus.REJECTED -> true
        assigned && from == DefectStatus.ASSIGNED && to == DefectStatus.IN_PROGRESS -> true
        assigned && from == DefectStatus.IN_PROGRESS && to == DefectStatus.READY_FOR_INSPECTION && hasEvidence -> true
        role == UserRole.SITE_SUPERVISOR && from == DefectStatus.READY_FOR_INSPECTION && to in listOf(DefectStatus.RESOLVED, DefectStatus.IN_PROGRESS) -> true
        else -> false
    }
    fun canInspect(role: UserRole, uid: String, submittedBy: String): Boolean = role == UserRole.SITE_SUPERVISOR && uid.isNotBlank() && submittedBy.isNotBlank() && uid != submittedBy
}
