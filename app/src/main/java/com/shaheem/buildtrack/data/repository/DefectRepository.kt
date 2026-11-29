package com.shaheem.buildtrack.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.*
import com.shaheem.buildtrack.data.remote.EvidenceClient
import com.shaheem.buildtrack.data.remote.EvidenceException
import com.shaheem.buildtrack.data.local.*
import com.shaheem.buildtrack.data.sync.SyncScheduler
import com.shaheem.buildtrack.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

class DefectRepository(val context: Context, val uid: String, val db: BuildTrackDatabase,
    private val auth: FirebaseAuth? = null, private val cloud: FirebaseFirestore? = null,
    private val evidence: EvidenceClient? = null) {
    val defects = db.defects().observeAuthorized()
    val projects = db.projects().observeProjects()
    val profile = db.cache().profile(uid)
    private val mutationLock = Mutex()
    private val syncLock = Mutex()
    private fun checkSession() { check(auth?.currentUser?.uid == uid) { "Please sign in again." } }
    private fun firestore() = cloud ?: error("Firebase is not configured.")
    private suspend fun project(id: String): ProjectEntity {
        checkSession()
        return db.projects().get(id)?.takeIf { it.authorized } ?: error("Project access is unavailable. Connect and refresh memberships.")
    }
    suspend fun currentRole(force: Boolean = false): UserRole {
        checkSession()
        return Workflow.role(auth!!.currentUser!!.getIdToken(force).await().claims)
    }
    private suspend fun validPhoto(path: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(path)
        file.isFile && file.length() in 1..EvidenceLimits.MAX_BYTES && file.canonicalPath.startsWith(File(context.filesDir, "photos/$uid").canonicalPath + File.separator)
    }
    suspend fun saveDefect(title: String, description: String, projectId: String, category: DefectCategory,
        priority: DefectPriority, building: String, floor: String, room: String, image: String,
        lat: Double?, lng: Double?, id: String? = null): String = mutationLock.withLock {
        val project = project(projectId)
        require(project.projectStatus == "ACTIVE") { "This project is not accepting new defects." }
        Validation.defect(title, description, projectId, building, floor, room, lat, lng, validPhoto(image))?.let { error(it) }
        val defectId = id ?: UUID.randomUUID().toString()
        db.withTransaction {
            val old = db.defects().get(defectId)
            require(old == null || old.ownerUserId == uid && old.status == DefectStatus.PENDING.name && !old.isDeleted) { "Only your pending defects can be edited." }
            // An unsent offline draft can be edited. Keep its photograph; replacing evidence that
            // may already have a reservation requires finishing the existing synchronization first.
            require(old == null || old.syncStatus == SyncStatus.SYNCED.name ||
                old.remoteId == null && old.imageRemoteUrl.isBlank() &&
                old.metadataSyncStatus != SyncStatus.SYNCED.name && old.imageLocalPath == image) {
                "Synchronize the existing photograph before replacing it. Offline draft text can still be edited."
            }
            require(old == null || old.projectId == projectId) { "An existing defect cannot change project." }
            val now = System.currentTimeMillis()
            db.defects().put(DefectEntity(localId = defectId, remoteId = old?.remoteId, ownerUserId = uid,
                ownerName = auth!!.currentUser!!.displayName.orEmpty(), projectId = projectId, projectName = project.projectName,
                title = title.trim(), description = description.trim(), category = category.name, priority = priority.name,
                building = building.trim(), floor = floor.trim(), room = room.trim(), latitude = lat!!, longitude = lng!!,
                imageLocalPath = image, imageRemoteUrl = old?.imageRemoteUrl.orEmpty(),
                createdAt = old?.createdAt ?: now, updatedAt = now, revision = (old?.revision ?: 0) + 1, actionUserId = uid, operationId = UUID.randomUUID().toString()))
            db.defects().putPhotos(listOf(DefectPhotoEntity("$defectId-before", defectId, image)))
        }
        SyncScheduler.enqueue(context, uid)
        defectId
    }
    suspend fun deleteDefect(id: String) = mutationLock.withLock {
        checkSession()
        db.withTransaction {
            val old = db.defects().get(id) ?: error("Defect not found.")
            project(old.projectId)
            require(old.ownerUserId == uid && old.status == DefectStatus.PENDING.name && !old.isDeleted) { "Only your pending defects can be deleted." }
            // User-approved soft deletion only: retain this row, its photos and the queued tombstone.
            // The worker rechecks current server ownership/status before committing any deletion.
            db.defects().put(old.copy(isDeleted = true, revision = old.revision + 1, updatedAt = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING.name, metadataSyncStatus = SyncStatus.PENDING.name, evidenceStatus = "NOT_REQUIRED", pendingAction = "OWNER", actionUserId = uid, operationId = UUID.randomUUID().toString()))
        }
        SyncScheduler.enqueue(context, uid)
    }
    // Evidence is a separate outbox action: an assignee may repair another engineer's defect.
    suspend fun uploadRepairEvidence(defectId: String, repairPhotoPath: String, comment: String) = mutationLock.withLock {
        require(comment.trim().length in 5..1000) { "Enter repair notes of 5–1000 characters." }
        require(validPhoto(repairPhotoPath)) { "A locally saved photograph up to 5 MB is required." }
        db.withTransaction {
            val old = db.defects().get(defectId) ?: error("Defect not found.")
            require(old.syncStatus == SyncStatus.SYNCED.name) { "A pending report or photograph must synchronize first." }
            project(old.projectId)
            val member = db.projects().member(old.projectId,uid)
            require(member?.active == true) { "Project membership is not cached. Connect to refresh it." }
            val role = UserRole.valueOf(member.role)
            require(!old.isDeleted && old.remoteId != null && old.status == DefectStatus.IN_PROGRESS.name && Workflow.canRepair(role, uid, old.assignedTo)) { "Only the assigned project staff member can submit this repair." }
            db.defects().put(old.copy(repairLocalPath = repairPhotoPath, revision = old.revision + 1,
                metadataSyncStatus = SyncStatus.PENDING.name, evidenceStatus = "PENDING", pendingAction = "REPAIR", actionUserId = uid, actionNote = comment.trim(), updatedAt = System.currentTimeMillis(), syncStatus = SyncStatus.PENDING.name, syncError = "", operationId = UUID.randomUUID().toString()))
            val queued = db.defects().get(defectId)!!
            db.defects().putPhotos(listOf(DefectPhotoEntity("after_${queued.operationId}.jpg", defectId, repairPhotoPath, photoType = PhotoType.AFTER.name)))
        }
        SyncScheduler.enqueue(context, uid)
    }
    suspend fun assignDefect(defectId: String, assignedToUid: String, assignedToName: String, deadline: Long, managerNote: String, priority: DefectPriority? = null) {
        require(deadline > System.currentTimeMillis()) { "Choose a future deadline." }
        require(managerNote.trim().length in 5..1000) { "Enter assignment instructions of 5–1000 characters." }
        require(currentRole(true) == UserRole.HEAD_OFFICE_MANAGER) { "Manager access required." }
        transition(defectId, DefectStatus.ASSIGNED, managerNote) { tx, old ->
            val member = tx.get(firestore().collection("projects").document(old.projectId).collection("members").document(assignedToUid))
            require(member.exists() && member.getBoolean("active") == true && member.getString("role") in listOf("SITE_ENGINEER", "SITE_SUPERVISOR")) { "Choose an active project engineer or supervisor." }
            mapOf("assignedTo" to assignedToUid, "assignedToName" to member.getString("fullName").orEmpty(), "deadline" to deadline,
                "managerNote" to managerNote.trim(), "assignedAt" to FieldValue.serverTimestamp(), "priority" to (priority?.name ?: old.priority),
                "repairImagePath" to "", "repairDescription" to "", "repairSubmittedBy" to "", "repairSubmittedAt" to 0L)
        }
    }
    suspend fun adjustDeadline(id: String, deadline: Long, reason: String) {
        require(currentRole(true) == UserRole.HEAD_OFFICE_MANAGER) { "Manager access required." }
        require(deadline > System.currentTimeMillis() && reason.trim().length in 5..1000) { "Choose a future deadline and enter a reason of 5–1000 characters." }
        val existing = resolve(id)
        require(existing.status in listOf("ASSIGNED", "IN_PROGRESS", "READY_FOR_INSPECTION")) { "Only open assigned tasks have editable deadlines." }
        transition(id, DefectStatus.valueOf(existing.status), reason, managerAdjustment = true) { _, _ -> mapOf("deadline" to deadline, "managerNote" to reason.trim()) }
    }
    suspend fun startRepair(id: String) = transition(id, DefectStatus.IN_PROGRESS, "Repair started.")
    suspend fun updateRepairProgress(id: String, note: String) {
        require(note.trim().length in 5..1000) { "Enter progress notes of 5–1000 characters." }
        transition(id,DefectStatus.IN_PROGRESS,note,progressUpdate = true)
    }
    suspend fun supervisorVerify(defectId: String, approve: Boolean, comment: String) {
        require(currentRole(true) == UserRole.SITE_SUPERVISOR) { "Only a supervisor can verify repairs." }
        require(comment.trim().length in 5..1000) { "Enter inspection notes of 5–1000 characters." }
        val current = resolve(defectId)
        require(current.repairRemoteUrl.isNotBlank()) { "Wait for repair evidence to upload before inspection." }
        // A committed repair path can precede its bytes. Require cloud confirmation before inspection.
        withContext(Dispatchers.IO) {
            val inspection = File(context.cacheDir, "inspection-${UUID.randomUUID()}.jpg")
            try { (evidence ?: error("Evidence service unavailable.")).download(defectId, current.repairRemoteUrl, inspection) }
            finally { inspection.delete() }
        }
        transition(defectId, if (approve) DefectStatus.RESOLVED else DefectStatus.IN_PROGRESS, comment)
    }
    suspend fun updateStatusByManager(defectId: String, status: DefectStatus, note: String) {
        require(currentRole(true) == UserRole.HEAD_OFFICE_MANAGER && status == DefectStatus.REJECTED) { "Managers can reject pending or assigned defects; supervisors verify repairs." }
        require(note.trim().length in 5..1000) { "Enter a rejection reason of 5–1000 characters." }
        transition(defectId, status, note)
    }
    private suspend fun transition(id: String, target: DefectStatus, note: String, managerAdjustment: Boolean = false, progressUpdate: Boolean = false,
        extras: (Transaction, DefectEntity) -> Map<String, Any> = { _, _ -> emptyMap() }) = mutationLock.withLock {
        val role = currentRole(true)
        val ref = firestore().collection("defects").document(id)
        val eventId = UUID.randomUUID().toString()
        firestore().runTransaction { tx ->
            val old = tx.get(ref).toDefect() ?: error("Defect no longer exists.")
            val member = tx.get(firestore().collection("projects").document(old.projectId).collection("members").document(uid))
            require(member.getBoolean("active") == true && member.getString("role") == role.name) { "Project authorization required." }
            val adjustment = managerAdjustment && role == UserRole.HEAD_OFFICE_MANAGER && old.status == target.name && old.status in listOf("ASSIGNED", "IN_PROGRESS", "READY_FOR_INSPECTION")
            val reassign = role == UserRole.HEAD_OFFICE_MANAGER && old.status in listOf("IN_PROGRESS", "READY_FOR_INSPECTION") && target == DefectStatus.ASSIGNED
            val progress = progressUpdate && old.status == "IN_PROGRESS" && target == DefectStatus.IN_PROGRESS && old.assignedTo == uid
            require(!old.isDeleted && (adjustment || reassign || progress || Workflow.canTransition(role, DefectStatus.valueOf(old.status), target, old.assignedTo == uid, old.repairRemoteUrl.isNotBlank()))) { "This transition is not permitted." }
            val inspection = old.status == "READY_FOR_INSPECTION" && target in listOf(DefectStatus.RESOLVED, DefectStatus.IN_PROGRESS)
            if (inspection) require(Workflow.canInspect(role, uid, old.repairSubmittedBy)) { "A different project supervisor must inspect this repair." }
            val extra = extras(tx, old) // All reads must precede transaction writes.
            val review = if (inspection) mapOf("lastInspectionNote" to note.trim(), "verifiedBy" to if (target == DefectStatus.RESOLVED) uid else "", "verifiedAt" to if (target == DefectStatus.RESOLVED) FieldValue.serverTimestamp() else 0L) else emptyMap()
            tx.update(ref, extra + review + mapOf("status" to target.name, "updatedAt" to FieldValue.serverTimestamp(), "lastMutation" to eventId))
            tx.set(ref.collection("history").document(eventId), historyData(old.status, target.name, note))
        }.await()
        merge(ref.get(Source.SERVER).await())
        loadHistory(id)
    }
    private fun historyData(previous: String, next: String, note: String) = mapOf(
        "previousStatus" to previous, "newStatus" to next, "updatedBy" to uid,
        "updatedByName" to auth?.currentUser?.displayName.orEmpty(), "updatedAt" to FieldValue.serverTimestamp(), "comment" to note.trim())
    suspend fun cacheProfile(roleOverride: UserRole? = null) {
        checkSession()
        val user = auth!!.currentUser!!
        db.cache().putUser(UserEntity(uid, user.displayName ?: "Site Engineer", user.email.orEmpty(), (roleOverride ?: currentRole()).name, System.currentTimeMillis()))
    }
    suspend fun refreshProfile() {
        checkSession()
        val doc = firestore().collection("users").document(uid).get().await()
        if (doc.exists()) db.cache().putUser(UserEntity(uid, doc.getString("fullName").orEmpty(), auth!!.currentUser!!.email.orEmpty(), currentRole().name, System.currentTimeMillis()))
        else cacheProfile()
    }
    suspend fun updateProfile(name: String) {
        checkSession()
        require(name.trim().length in 2..80) { "Use 2–80 characters for your name." }
        val user = auth!!.currentUser!!
        firestore().collection("users").document(uid).set(mapOf("uid" to uid, "fullName" to name.trim(), "email" to user.email.orEmpty(), "role" to UserRole.SITE_ENGINEER.name), SetOptions.merge()).await()
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
        cacheProfile()
    }
    fun listen(scope: CoroutineScope, onError: (String) -> Unit): ListenerRegistration? {
        val cloud = cloud ?: return null
        val children = mutableMapOf<String, List<ListenerRegistration>>()
        var closed = false
        val root = cloud.collection("projects").whereArrayContains("memberUids", uid).addSnapshotListener { snapshot, error ->
            if (error != null) { onError("Project refresh failed. Previously authorized offline data remains available."); return@addSnapshotListener }
            if (snapshot == null || closed || auth?.currentUser?.uid != uid) return@addSnapshotListener
            scope.launch {
                try {
                    val list = snapshot.documents.map { doc -> ProjectEntity(doc.id, doc.getString("projectName")!!,
                        doc.getString("projectDescription").orEmpty(), doc.getString("siteAddress").orEmpty(), doc.getDouble("latitude")!!,
                        doc.getDouble("longitude")!!, createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0, updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: 0,
                        authorized = true, buildings = doc.getString("buildings").orEmpty(), projectStatus = doc.getString("status") ?: "ACTIVE",
                        startDate = doc.getLong("startDate") ?: 0, expectedCompletionDate = doc.getLong("expectedCompletionDate") ?: 0, createdBy = doc.getString("createdBy").orEmpty()) }
                    if (closed) return@launch
                    db.withTransaction {
                        db.projects().putProjects(list)
                        if (!snapshot.metadata.isFromCache) db.projects().revokeAbsent(list.map { it.projectId })
                    }
                    children.keys.toList().filter { id -> list.none { it.projectId == id } }.forEach { children.remove(it)?.forEach(ListenerRegistration::remove) }
                    list.forEach { p ->
                        if (children.containsKey(p.projectId)) return@forEach
                        val defectsListener = cloud.collection("defects").whereEqualTo("projectId", p.projectId).whereEqualTo("isDeleted", false).addSnapshotListener { defects, failure ->
                            if (failure != null) onError("Defect refresh failed for ${p.projectName}.")
                            else if (defects != null && !closed) scope.launch {
                                try {
                                    defects.documents.forEach { merge(it) }
                                    if (!defects.metadata.isFromCache) db.defects().pruneProject(p.projectId, defects.documents.map { it.id })
                                } catch (e: CancellationException) { throw e } catch (_: Exception) { onError("Could not refresh saved defects.") }
                            }
                        }
                        val membersListener = cloud.collection("projects").document(p.projectId).collection("members").addSnapshotListener { members, failure ->
                            if (failure != null) onError("Could not retrieve project personnel.")
                            else if (members != null && !closed) scope.launch {
                                db.withTransaction {
                                    db.projects().clearMembers(p.projectId)
                                    db.projects().putMembers(members.documents.map { ProjectMemberEntity(p.projectId, it.id, it.getString("fullName").orEmpty(), it.getString("role") ?: UserRole.SITE_ENGINEER.name, it.storedTime("assignedAt"), it.getBoolean("active") == true) })
                                }
                            }
                        }
                        children[p.projectId] = listOf(defectsListener, membersListener)
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { onError("Project data is invalid or unavailable. Contact your administrator.") }
            }
        }
        return ListenerRegistration { closed = true; root.remove(); children.values.flatten().forEach(ListenerRegistration::remove); children.clear() }
    }
    suspend fun merge(doc: DocumentSnapshot) {
        checkSession()
        val remote = doc.toDefect() ?: return
        db.withTransaction {
            val old = db.defects().get(doc.id)
            if (old == null || old.syncStatus == SyncStatus.SYNCED.name) db.defects().put(remote.copy(revision = old?.revision ?: 1,
                imageLocalPath = old?.takeIf { it.imageRemoteUrl == remote.imageRemoteUrl }?.imageLocalPath.orEmpty(),
                repairLocalPath = old?.takeIf { it.repairRemoteUrl == remote.repairRemoteUrl }?.repairLocalPath.orEmpty(),
                evidenceStatus = old?.takeIf { it.imageRemoteUrl == remote.imageRemoteUrl && it.repairRemoteUrl == remote.repairRemoteUrl }?.evidenceStatus ?: "REMOTE"))
            else db.defects().put(old.copy(status = remote.status, assignedTo = remote.assignedTo, assignedToName = remote.assignedToName, assignedAt = remote.assignedAt, deadline = remote.deadline, managerNote = remote.managerNote, repairSubmittedBy = remote.repairSubmittedBy, repairSubmittedAt = remote.repairSubmittedAt, lastInspectionNote = remote.lastInspectionNote))
        }
    }
    suspend fun resolve(id: String): DefectEntity {
        checkSession()
        val local = db.defects().get(id)
        if (local != null && !local.isDeleted) { project(local.projectId); return local }
        val doc = firestore().collection("defects").document(id).get(Source.SERVER).await()
        val remote = doc.toDefect()
        require(remote != null && !remote.isDeleted) { "Defect is deleted, unavailable or not permitted." }
        project(remote.projectId); merge(doc); return remote
    }
    suspend fun loadHistory(id: String) {
        val defect = db.defects().get(id) ?: return
        project(defect.projectId)
        if (defect.remoteId == null) return
        val result = firestore().collection("defects").document(id).collection("history").get().await()
        db.defects().putHistory(result.documents.map { DefectStatusHistoryEntity(it.id, id,
            it.getString("previousStatus").orEmpty(), it.getString("newStatus").orEmpty(), it.getString("updatedBy").orEmpty(),
            it.getString("updatedByName").orEmpty(), it.getTimestamp("updatedAt")?.toDate()?.time ?: 0, it.getString("comment").orEmpty()) })
        val evidence = firestore().collection("defects").document(id).collection("evidence").get().await()
        db.defects().putPhotos(evidence.documents.map { DefectPhotoEntity(it.id,id,db.defects().getPhoto(it.id)?.localPath.orEmpty(),it.getString("imagePath").orEmpty(),PhotoType.AFTER.name,it.getTimestamp("createdAt")?.toDate()?.time ?: 0) })
    }
    suspend fun photo(defect: DefectEntity, isRepairPhoto: Boolean = false): File? = withContext(Dispatchers.IO) {
        project(defect.projectId)
        val local = if (isRepairPhoto) defect.repairLocalPath else defect.imageLocalPath
        if (local.isNotBlank() && File(local).isFile) return@withContext File(local)
        val path = if (isRepairPhoto) defect.repairRemoteUrl else defect.imageRemoteUrl
        if (path.isBlank()) return@withContext null
        val cacheKey = java.security.MessageDigest.getInstance("SHA-256").digest(path.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = File(context.filesDir, "photos/$uid/${defect.localId}-$cacheKey.jpg")
        if (!file.exists()) {
            (evidence ?: error("Evidence service unavailable.")).download(defect.localId, path, file)
        }
        file
    }
    suspend fun acceptServerVersion(id: String) = mutationLock.withLock {
        val local = db.defects().get(id) ?: return@withLock
        project(local.projectId)
        require(local.syncStatus == SyncStatus.SYNCED.name) { "Pending reports and photographs are retained. Resolve authorization or retry synchronization first." }
        val remote = firestore().collection("defects").document(id).get(Source.SERVER).await().toDefect()
            ?: error("No server version exists. Keep the local report and retry upload.")
        db.withTransaction {
            require(db.defects().get(id)?.revision == local.revision) { "A newer local change exists. Try again." }
            db.defects().put(remote.copy(revision = local.revision + 1))
        }
    }
    /** Recover an old "synced" original-photo row without replacing its private source file. */
    suspend fun retryOriginalEvidence(id: String) {
        mutationLock.withLock {
            val old = db.defects().get(id) ?: error("Report not found.")
            project(old.projectId)
            require(old.ownerUserId == uid && !old.isDeleted) { "Only the original reporter can retry this photograph." }
            require(validPhoto(old.imageLocalPath)) { "The saved photograph is missing or exceeds 5 MB. The report is retained." }
            if (old.syncStatus == SyncStatus.SYNCED.name && old.evidenceStatus != "UPLOADED") {
                val prefix = "projects/${old.projectId}/defects/${old.localId}/$uid/before_"
                val linkedOperation = old.imageRemoteUrl.takeIf { it.startsWith(prefix) && it.endsWith(".jpg") }
                    ?.removePrefix(prefix)?.removeSuffix(".jpg")
                val operation = (linkedOperation ?: old.operationId).takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,120}")) }
                    ?: UUID.randomUUID().toString()
                db.defects().put(old.copy(revision = old.revision + 1, operationId = operation,
                    pendingAction = "OWNER", actionUserId = uid, syncStatus = SyncStatus.PENDING.name,
                    metadataSyncStatus = if (old.imageRemoteUrl.isBlank()) SyncStatus.PENDING.name else old.metadataSyncStatus,
                    evidenceStatus = "PENDING", syncError = ""))
            }
        }
        SyncScheduler.enqueue(context, uid, id)
    }
    suspend fun synchronize(onlyDefectId: String? = null): Boolean = syncLock.withLock { mutationLock.withLock {
        checkSession()
        var success = true
        for (local in db.defects().pending(uid).filter { onlyDefectId == null || it.localId == onlyDefectId }) {
            var metadataCommitted = local.metadataSyncStatus == SyncStatus.SYNCED.name
            try {
                project(local.projectId)
                db.defects().state(local.localId, local.revision, SyncStatus.SYNCING.name)
                val ref = firestore().collection("defects").document(local.localId)
                val mutation = local.operationId.ifBlank {
                    UUID.nameUUIDFromBytes("$uid:${local.localId}:${local.revision}".toByteArray()).toString()
                }
                val prior = ref.get(Source.SERVER).await()
                var beforePath = local.imageRemoteUrl
                var afterPath = local.repairRemoteUrl
                // The canonical path satisfies unchanged Firestore rules. Metadata is committed first.
                val repair = local.pendingAction == "REPAIR"
                val path = "projects/${local.projectId}/defects/${local.localId}/$uid/${if (repair) "after" else "before"}_$mutation.jpg"
                val committed = (!local.isDeleted && prior.getString(if (repair) "repairImagePath" else "imagePath") == path) ||
                    (local.isDeleted && (prior.getString("lastMutation") == mutation || prior.getBoolean("isDeleted") == true))
                if (!committed) {
                    if (!local.isDeleted) {
                        if (repair) afterPath = path else beforePath = path
                    }
                    checkSession()
                    val role = currentRole()
                    firestore().runTransaction { tx ->
                        val existing = tx.get(ref)
                        if (existing.getString("lastMutation") == mutation) return@runTransaction
                        if (local.pendingAction == "REPAIR") {
                            val old = existing.toDefect() ?: error("Defect unavailable.")
                            require(!old.isDeleted && old.projectId == local.projectId && Workflow.canTransition(role, DefectStatus.valueOf(old.status), DefectStatus.READY_FOR_INSPECTION, old.assignedTo == uid, true)) { "Repair has changed. Refresh before submitting evidence." }
                            tx.update(ref, mapOf("repairImagePath" to afterPath, "repairDescription" to local.actionNote, "repairSubmittedBy" to uid,
                                "repairSubmittedAt" to FieldValue.serverTimestamp(), "repairEvidencePaths" to FieldValue.arrayUnion(afterPath),
                                "status" to DefectStatus.READY_FOR_INSPECTION.name, "updatedAt" to FieldValue.serverTimestamp(), "lastMutation" to mutation))
                            tx.set(ref.collection("evidence").document("after_$mutation.jpg"), mapOf("uploaderUid" to uid, "imagePath" to afterPath, "description" to local.actionNote, "createdAt" to FieldValue.serverTimestamp(), "operationId" to mutation))
                            tx.set(ref.collection("history").document(mutation), historyData(old.status, DefectStatus.READY_FOR_INSPECTION.name, local.actionNote))
                        } else {
                            require(!existing.exists() || existing.getString("ownerUserId") == uid && existing.getString("status") == DefectStatus.PENDING.name) { "Only your pending defects can be synchronized." }
                            require(!existing.exists() || existing.getBoolean("isDeleted") != true || local.isDeleted) { "Defect was deleted remotely." }
                            if (local.isDeleted) {
                                if (existing.exists()) tx.update(ref, mapOf("isDeleted" to true, "updatedAt" to FieldValue.serverTimestamp(), "lastMutation" to mutation))
                            } else {
                                val content = mapOf("title" to local.title, "description" to local.description, "category" to local.category, "priority" to local.priority,
                                    "building" to local.building, "floor" to local.floor, "room" to local.room, "latitude" to local.latitude,
                                    "longitude" to local.longitude, "imagePath" to beforePath, "updatedAt" to FieldValue.serverTimestamp(), "lastMutation" to mutation)
                                if (existing.exists()) tx.update(ref, content)
                                else {
                                    tx.set(ref, content + mapOf("defectId" to local.localId, "ownerUserId" to uid, "ownerName" to local.ownerName,
                                        "projectId" to local.projectId, "projectName" to local.projectName, "status" to DefectStatus.PENDING.name,
                                        "assignedTo" to "", "assignedToName" to "", "deadline" to 0L, "managerNote" to "", "repairImagePath" to "", "isDeleted" to false, "createdAt" to FieldValue.serverTimestamp()))
                                    tx.set(ref.collection("history").document(mutation), historyData("", DefectStatus.PENDING.name, "Defect submitted."))
                                }
                            }
                        }
                    }.await()
                } else {
                    beforePath = prior.getString("imagePath").orEmpty(); afterPath = prior.getString("repairImagePath").orEmpty()
                }
                metadataCommitted = true
                db.defects().evidenceState(local.localId, local.revision, SyncStatus.SYNCED.name, if (local.isDeleted) "NOT_REQUIRED" else "UPLOADING")
                if (!local.isDeleted) {
                    val source = if (repair) local.repairLocalPath else local.imageLocalPath
                    require(validPhoto(source)) { "Photograph unavailable. The local report has been retained." }
                    val committedPath = if (repair) afterPath else beforePath
                    require(committedPath == path) { "Remote evidence changed. Local photograph retained for review." }
                    (evidence ?: error("Evidence service unavailable.")).upload(local.localId, mutation,
                        if (repair) "after" else "before", path, File(source))
                    checkSession()
                }
                db.defects().acknowledge(local.localId, local.revision, beforePath, afterPath, if (local.isDeleted) "NOT_REQUIRED" else "UPLOADED")
                if (!local.isDeleted) merge(ref.get(Source.SERVER).await())
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                success = false
                val detail = when (e) {
                    is EvidenceException -> e.message.orEmpty()
                    is FirebaseFirestoreException -> "Firestore ${e.code.name}. Check connection, project access and deployed rules."
                    else -> "Check connection, project access, local photo size and evidence service setup."
                }
                android.util.Log.w("BuildTrackSync", "phase=${if (metadataCommitted) "evidence" else "metadata"} code=${when (e) {
                    is EvidenceException -> e.problem.name
                    is FirebaseFirestoreException -> e.code.name
                    else -> "UNAVAILABLE"
                }} status=${(e as? EvidenceException)?.httpStatus ?: 0}")
                db.defects().evidenceState(local.localId, local.revision,
                    if (metadataCommitted) SyncStatus.SYNCED.name else SyncStatus.FAILED.name,
                    if (metadataCommitted) "FAILED" else "WAITING_FOR_METADATA")
                db.defects().state(local.localId, local.revision, SyncStatus.FAILED.name,
                    if (metadataCommitted) "Metadata synced; photograph pending. $detail" else "Metadata sync failed. $detail Local report and photograph retained.")
            }
        }
        success
    } }
}
private fun DocumentSnapshot.toDefect(): DefectEntity? = runCatching {
    if (!exists()) return null
    DefectEntity(localId = id, remoteId = id, ownerUserId = getString("ownerUserId")!!, ownerName = getString("ownerName").orEmpty(),
        projectId = getString("projectId")!!, projectName = getString("projectName").orEmpty(), title = getString("title")!!,
        description = getString("description")!!, category = DefectCategory.valueOf(getString("category")!!).name,
        priority = DefectPriority.valueOf(getString("priority")!!).name, building = getString("building").orEmpty(),
        floor = getString("floor").orEmpty(), room = getString("room").orEmpty(), latitude = getDouble("latitude")!!, longitude = getDouble("longitude")!!,
        imageRemoteUrl = getString("imagePath").orEmpty(), repairRemoteUrl = getString("repairImagePath").orEmpty(),
        status = DefectStatus.valueOf(getString("status")!!).name, assignedTo = getString("assignedTo").orEmpty(), assignedToName = getString("assignedToName").orEmpty(),
        deadline = getLong("deadline") ?: 0, managerNote = getString("managerNote").orEmpty(), createdAt = getTimestamp("createdAt")?.toDate()?.time ?: 0,
        updatedAt = getTimestamp("updatedAt")?.toDate()?.time ?: 0, syncStatus = SyncStatus.SYNCED.name, metadataSyncStatus = SyncStatus.SYNCED.name, evidenceStatus = "REMOTE", isDeleted = getBoolean("isDeleted") ?: false,
        lastMutation = getString("lastMutation").orEmpty(), assignedAt = storedTime("assignedAt"),
        repairDescription = getString("repairDescription").orEmpty(), repairSubmittedAt = storedTime("repairSubmittedAt"),
        repairSubmittedBy = getString("repairSubmittedBy").orEmpty(), verifiedBy = getString("verifiedBy").orEmpty(), verifiedAt = storedTime("verifiedAt"),
        lastInspectionNote = getString("lastInspectionNote").orEmpty())
}.getOrNull()

private fun DocumentSnapshot.storedTime(field: String): Long = when (val value = get(field)) { is com.google.firebase.Timestamp -> value.toDate().time; is Number -> value.toLong(); else -> 0L }

