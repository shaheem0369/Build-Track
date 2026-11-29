package com.shaheem.buildtrack.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*
import com.shaheem.buildtrack.data.local.ProjectEntity
import com.shaheem.buildtrack.domain.*
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

/** Online administrative actions use atomic, rule-validated writes; no Admin SDK credentials in Android. */
class ProjectRepository(private val context: Context, private val auth: FirebaseAuth, private val cloud: FirebaseFirestore) {
    private suspend fun manager(): String {
        val user = auth.currentUser ?: error("Sign in first.")
        val network = context.getSystemService(ConnectivityManager::class.java)
        require(network.getNetworkCapabilities(network.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) { "Project administration requires an internet connection." }
        // Re-read the trusted claim before online administration; the dashboard/profile label is not authority.
        require(Workflow.role(user.getIdToken(true).await().claims) == UserRole.HEAD_OFFICE_MANAGER) { "Head Office Manager access is required. Sign out and sign in after your administrator assigns the role." }
        return user.uid
    }
    suspend fun lookupStaff(email: String): List<StaffDirectoryEntry> {
        manager()
        require(Validation.login(email, "unused") == null) { "Enter the staff member's registered email." }
        return cloud.collection("staffDirectory").whereEqualTo("emailKey", email.trim().lowercase(Locale.ROOT)).whereEqualTo("active", true).limit(10).get(Source.SERVER).await().documents.map {
            StaffDirectoryEntry(it.id, it.getString("fullName").orEmpty(), it.getString("email").orEmpty(), UserRole.valueOf(it.getString("role")!!))
        }.filter { it.role in listOf(UserRole.SITE_ENGINEER, UserRole.SITE_SUPERVISOR) }
    }
    suspend fun save(input: ProjectInput, existing: ProjectEntity? = null, reason: String): String {
        val uid = manager()
        input.error()?.let { error(it) }
        require(reason.trim().length in 5..1000) { "Enter a reason of 5–1000 characters for the project record." }
        val id = existing?.projectId ?: UUID.randomUUID().toString()
        val operation = UUID.randomUUID().toString()
        val managerName = auth.currentUser?.takeIf { it.uid == uid }?.displayName.orEmpty()
        require(managerName.length <= 80) { "Update your profile name to 80 characters or fewer." }
        val ref = cloud.collection("projects").document(id)
        cloud.runTransaction { tx ->
            val old = tx.get(ref)
            require(existing == null && !old.exists() || existing != null && old.exists()) { "Project changed. Refresh and try again." }
            val fields = mapOf("projectName" to input.name.trim(), "projectDescription" to input.description.trim(), "siteAddress" to input.address.trim(),
                "buildings" to input.buildings.trim(), "latitude" to input.latitude!!, "longitude" to input.longitude!!, "startDate" to input.startDate,
                "expectedCompletionDate" to input.expectedCompletionDate, "status" to input.status, "updatedAt" to FieldValue.serverTimestamp(),
                "lastMutation" to operation, "membershipTarget" to "", "membershipAction" to "NONE")
            if (existing == null) {
                tx.set(ref, fields + mapOf("memberUids" to listOf(uid), "createdBy" to uid, "createdAt" to FieldValue.serverTimestamp()))
                tx.set(ref.collection("members").document(uid), mapOf("fullName" to managerName, "role" to UserRole.HEAD_OFFICE_MANAGER.name,
                    "active" to true, "assignedAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()))
            } else tx.update(ref, fields)
            tx.set(ref.collection("activity").document(operation), activity(uid, if (existing == null) "CREATE" else "UPDATE", "", reason))
        }.await()
        return id
    }
    suspend fun setMembership(projectId: String, staff: StaffDirectoryEntry, active: Boolean, reason: String) {
        val uid = manager()
        require(staff.role in listOf(UserRole.SITE_ENGINEER, UserRole.SITE_SUPERVISOR)) { "Only registered engineers and supervisors may be assigned here." }
        require(reason.trim().length in 5..1000) { "Enter an assignment or removal reason of 5–1000 characters." }
        val ref = cloud.collection("projects").document(projectId)
        val member = ref.collection("members").document(staff.uid)
        val operation = UUID.randomUUID().toString()
        cloud.runTransaction { tx ->
            val project = tx.get(ref)
            val oldMember = tx.get(member)
            require(project.exists()) { "Project not found." }
            @Suppress("UNCHECKED_CAST") val oldIds = project.get("memberUids") as? List<String> ?: emptyList()
            val ids = if (active) (oldIds + staff.uid).distinct() else oldIds - staff.uid
            tx.update(ref, mapOf("memberUids" to ids, "membershipTarget" to staff.uid, "membershipAction" to if (active) "ADD" else "REMOVE", "lastMutation" to operation, "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(member, mapOf("fullName" to staff.fullName, "role" to staff.role.name, "active" to active,
                "assignedAt" to if (active) FieldValue.serverTimestamp() else oldMember.get("assignedAt") ?: FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(ref.collection("activity").document(operation), activity(uid, if (active) "ADD_MEMBER" else "REMOVE_MEMBER", staff.uid, reason))
        }.await()
    }
    suspend fun archive(id: String, reason: String) {
        val uid = manager()
        require(reason.trim().length in 5..1000) { "Enter an archive reason of 5–1000 characters." }
        val ref = cloud.collection("projects").document(id)
        val operation = UUID.randomUUID().toString()
        cloud.runTransaction { tx ->
            require(tx.get(ref).exists()) { "Project not found." }
            tx.update(ref, mapOf("status" to "ARCHIVED", "membershipAction" to "NONE", "membershipTarget" to "", "lastMutation" to operation, "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(ref.collection("activity").document(operation), activity(uid,"UPDATE","",reason))
        }.await()
    }
    suspend fun activity(id: String): List<String> {
        val result = cloud.collection("projects").document(id).collection("activity").orderBy("updatedAt",Query.Direction.DESCENDING).limit(20).get().await()
        return result.documents.map { "${it.getTimestamp("updatedAt")?.toDate()?.let { time -> java.text.DateFormat.getDateTimeInstance().format(time) }.orEmpty()} • ${it.getString("type")}\n${it.getString("note")}" }
    }
    private fun activity(uid: String, type: String, subject: String, note: String): Map<String, Any> = mapOf(
        "type" to type, "actorUid" to uid, "subjectUid" to subject, "note" to note.trim(), "updatedAt" to FieldValue.serverTimestamp())
}
