package com.shaheem.buildtrack

import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.shaheem.buildtrack.data.remote.EvidenceClient
import com.shaheem.buildtrack.data.remote.EvidenceEvent
import com.shaheem.buildtrack.data.remote.EvidenceException
import com.shaheem.buildtrack.domain.EvidenceLimits
import com.shaheem.buildtrack.domain.SyncStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.tasks.await
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** Explicit opt-in only. Uses persisted Firebase Auth inside the app; never exports its token. */
class LiveEvidenceTest {
    @Test fun restoreApprovedMallMembership(): Unit = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("restoreApprovedMembership") == "true")
        val app = ApplicationProvider.getApplicationContext<BuildTrackApp>()
        val user = app.auth!!.currentUser ?: error("Sign in normally as Manager")
        require(app.repository(user.uid).currentRole(true) == com.shaheem.buildtrack.domain.UserRole.HEAD_OFFICE_MANAGER)
        val projectId = args.getString("projectId")!!
        val staffUid = args.getString("staffUid")!!
        val cloud = com.google.firebase.firestore.FirebaseFirestore.getInstance(app.firebaseApp!!)
        val directory = cloud.collection("staffDirectory").document(staffUid).get(com.google.firebase.firestore.Source.SERVER).await()
        require(directory.exists() && directory.getBoolean("active") == true && directory.getString("role") == "SITE_ENGINEER")
        val staff = com.shaheem.buildtrack.domain.StaffDirectoryEntry(staffUid, directory.getString("fullName").orEmpty(),
            directory.getString("email").orEmpty(), com.shaheem.buildtrack.domain.UserRole.SITE_ENGINEER)
        com.shaheem.buildtrack.data.repository.ProjectRepository(app, app.auth!!, cloud).setMembership(projectId, staff, true,
            "User-approved correction: restore existing Vijay Site Engineer membership for Mall evidence synchronization.")
        val member = cloud.collection("projects").document(projectId).collection("members").document(staffUid)
            .get(com.google.firebase.firestore.Source.SERVER).await()
        assertEquals(true, member.getBoolean("active"))
        assertEquals("SITE_ENGINEER", member.getString("role"))
        android.util.Log.i("BuildTrackLiveTest", "approved_membership_restored=PASS")
    }
    @Test fun diagnoseExistingOriginal(): Unit = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("allowLiveEvidence") == "true")
        val app = ApplicationProvider.getApplicationContext<BuildTrackApp>()
        val user = app.auth!!.currentUser ?: error("Sign in normally first")
        val repo = app.repository(user.uid)
        val report = repo.db.defects().get(args.getString("defectId")!!) ?: error("Report not cached in this account")
        require(report.ownerUserId == user.uid && !report.isDeleted)
        val cloud = com.google.firebase.firestore.FirebaseFirestore.getInstance(app.firebaseApp!!)
        val remote = cloud.collection("defects").document(report.localId).get(com.google.firebase.firestore.Source.SERVER).await()
        val project = cloud.collection("projects").document(report.projectId).get(com.google.firebase.firestore.Source.SERVER).await()
        val member = cloud.collection("projects").document(report.projectId).collection("members").document(user.uid).get(com.google.firebase.firestore.Source.SERVER).await()
        val role = repo.currentRole(true).name
        // A completed server merge clears the transient outbox operation. Recover its immutable
        // identity from the canonical committed reference, never mint a new retry operation.
        val prefix = "projects/${report.projectId}/defects/${report.localId}/${user.uid}/before_"
        val path = report.imageRemoteUrl.ifBlank { "$prefix${report.operationId}.jpg" }
        require(path.startsWith(prefix) && path.endsWith(".jpg"))
        val operation = path.removePrefix(prefix).removeSuffix(".jpg")
        require(operation.matches(Regex("[A-Za-z0-9_-]{1,120}")))
        val checks = mapOf("defectExists" to remote.exists(), "notDeleted" to (remote.getBoolean("isDeleted") == false),
            "ownerMatches" to (remote.getString("ownerUserId") == user.uid), "pathMatches" to (remote.getString("imagePath") == path),
            "memberListed" to ((project.get("memberUids") as? List<*>)?.contains(user.uid) == true),
            "memberActive" to (member.getBoolean("active") == true), "roleMatches" to (member.getString("role") == role))
        android.util.Log.i("BuildTrackLiveTest", "existing_authorization=$checks")
        check(checks.values.all { it }) { "Authorization mismatch: $checks" }
        val http = okhttp3.OkHttpClient()
        val token = user.getIdToken(false).await().token!!
        for (document in listOf("defects/${report.localId}", "projects/${report.projectId}", "projects/${report.projectId}/members/${user.uid}")) {
            val request = okhttp3.Request.Builder().url("https://firestore.googleapis.com/v1/projects/fixmytown-d6b91/databases/(default)/documents/$document")
                .header("Authorization", "Bearer $token").build()
            http.newCall(request).execute().use { response ->
                android.util.Log.i("BuildTrackLiveTest", "firestore_rest=${document.substringBefore('/')} status=${response.code}")
            }
        }
        val file = File(report.imageLocalPath)
        val hash = digest(file)
        val client = EvidenceClient(BuildConfig.EVIDENCE_FUNCTION_URL, user.uid, app.auth!!) {
            android.util.Log.i("BuildTrackLiveTest", "existing_stage=${it.stage} status=${it.httpStatus ?: 0} result=${it.result}")
        }
        client.upload(report.localId, operation, "before", path, file)
        check(repo.synchronize(report.localId))
        val destination = File(app.cacheDir, "existing-evidence-check.jpg")
        try { client.download(report.localId, path, destination); assertArrayEquals(hash, digest(destination)) }
        finally { destination.delete() }
        assertArrayEquals(hash, digest(file))
        android.util.Log.i("BuildTrackLiveTest", "existing_original_sync_download=PASS source_unchanged=PASS")
    }
    private fun digest(file: File): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> val buffer = ByteArray(8192); while (true) {
            val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n)
        } }
        return digest.digest()
    }

    private suspend fun fixture(app: BuildTrackApp, uid: String, repo: com.shaheem.buildtrack.data.repository.DefectRepository): com.shaheem.buildtrack.data.local.DefectEntity {
        InstrumentationRegistry.getArguments().getString("fixtureId")?.let { id ->
            val existing = repo.db.defects().get(id) ?: error("Selected test fixture is not cached")
            require(existing.ownerUserId == uid && !existing.isDeleted &&
                (existing.title.startsWith("[Offline test]") || existing.title.startsWith("[Evidence test]")))
            return existing
        }
        require(repo.currentRole(true) in listOf(com.shaheem.buildtrack.domain.UserRole.SITE_ENGINEER, com.shaheem.buildtrack.domain.UserRole.SITE_SUPERVISOR)) {
            "Sign in normally as a Site Engineer or Site Supervisor for the upload fixture. Manager upload is intentionally denied."
        }
        val preferences = app.getSharedPreferences("live-evidence-fixture", android.content.Context.MODE_PRIVATE)
        val fixtureId = preferences.getString("id-$uid", null) ?: UUID.randomUUID().toString().also {
            check(preferences.edit().putString("id-$uid", it).commit())
        }
        repo.db.defects().get(fixtureId)?.let {
            require(it.title.startsWith("[Evidence test]") && it.ownerUserId == uid && !it.isDeleted)
            return it
        }
        val project = withTimeout(60_000) { repo.projects.first { list -> list.any { it.authorized && it.projectStatus == "ACTIVE" } } }
            .first { it.authorized && it.projectStatus == "ACTIVE" }
        val source = File(app.filesDir, "photos/$uid/live-fixture-$fixtureId.jpg")
        if (!source.exists()) {
            source.parentFile!!.mkdirs()
            val bitmap = android.graphics.Bitmap.createBitmap(640, 480, android.graphics.Bitmap.Config.ARGB_8888)
            try {
                val canvas = android.graphics.Canvas(bitmap)
                canvas.drawColor(android.graphics.Color.LTGRAY)
                val paint = android.graphics.Paint().apply { color = android.graphics.Color.DKGRAY; textSize = 30f }
                canvas.drawText("BUILDTRACK EVIDENCE TEST", 50f, 240f, paint)
                source.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)) }
            } finally { bitmap.recycle() }
        }
        repo.saveDefect("[Evidence test] Supabase synchronization", "Dedicated integration fixture. This is not a real construction defect.",
            project.projectId, com.shaheem.buildtrack.domain.DefectCategory.OTHER, com.shaheem.buildtrack.domain.DefectPriority.LOW,
            "Integration test", "Test", "Test", source.absolutePath, project.latitude, project.longitude, fixtureId)
        return repo.db.defects().get(fixtureId)!!
    }

    @Test fun authenticatedFixtureUploadDownloadUnauthorizedAccessAndRetry(): Unit = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("Enable only for an authorized live test", args.getString("allowLiveEvidence") == "true")
        require(BuildConfig.DEBUG && BuildConfig.FIREBASE_EMULATOR_HOST.isBlank()) { "A production-Firebase debug build is required." }
        val app = ApplicationProvider.getApplicationContext<BuildTrackApp>()
        val auth = app.auth ?: error("Firebase is not configured.")
        val uid = auth.currentUser?.uid ?: error("Sign in normally on the existing device before this test.")
        val repo = app.repository(uid)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val listener = repo.listen(scope) { }
        val before = try { fixture(app, uid, repo) } catch (e: Exception) { listener?.remove(); scope.cancel(); throw e }
        val original = File(before.imageLocalPath)
        require(original.isFile && original.length() in 1..EvidenceLimits.MAX_BYTES) {
            "Fixture photo is missing or over 5 MB. No saved evidence was changed."
        }
        val originalHash = digest(original)
        val downloaded = File(app.cacheDir, "live-evidence-${UUID.randomUUID()}.jpg")
        try {
            withTimeout(60_000) { repo.projects.first { list -> list.any { it.projectId == before.projectId && it.authorized } } }
            repo.retryOriginalEvidence(before.localId)
            check(repo.synchronize(before.localId)) { "Fixture sync failed. Read its safe metadata/photo error in the app; local photo retained." }
            val synced = repo.db.defects().get(before.localId)!!
            assertEquals("Fixture must retain its identity", before.localId, synced.localId)
            assertEquals("Original local image path must not change", before.imageLocalPath, synced.imageLocalPath)
            assertEquals(SyncStatus.SYNCED.name, synced.syncStatus)
            assertEquals("UPLOADED", synced.evidenceStatus)
            val events = mutableListOf<EvidenceEvent>()
            val client = EvidenceClient(BuildConfig.EVIDENCE_FUNCTION_URL, uid, auth) { events += it }
            client.download(synced.localId, synced.imageRemoteUrl, downloaded)
            assertArrayEquals("Real signed download must match the retained original", originalHash, digest(downloaded))
            android.util.Log.i("BuildTrackLiveTest", "authenticated_download=PASS original_retained=PASS")

            val filename = synced.imageRemoteUrl.substringAfterLast('/')
            require(filename.startsWith("before_") && filename.endsWith(".jpg"))
            val operation = filename.removePrefix("before_").removeSuffix(".jpg")
            events.clear()
            client.upload(synced.localId, operation, "before", synced.imageRemoteUrl, original)
            check(events.none { it.stage == "put" }) { "Confirmed retry unexpectedly attempted another PUT." }
            android.util.Log.i("BuildTrackLiveTest", "confirmed_retry_without_put=PASS")

            val unauthorizedPath = synced.imageRemoteUrl.substringBeforeLast('/') + "/before_${UUID.randomUUID()}.jpg"
            try {
                client.download(synced.localId, unauthorizedPath, downloaded)
                error("An unlinked object path was incorrectly authorized.")
            } catch (e: EvidenceException) {
                check(e.httpStatus == 403) { "Expected HTTP 403 for an unlinked evidence path." }
            }
            android.util.Log.i("BuildTrackLiveTest", "unauthorized_path=403_PASS")
            val http = okhttp3.OkHttpClient.Builder().followRedirects(false).build()
            val invalidOperation = UUID.randomUUID().toString()
            val manifest = org.json.JSONObject().put("version", 2).put("action", "prepare")
                .put("defectId", synced.localId).put("operationId", invalidOperation).put("kind", "before")
                .put("size", original.length()).put("sha256", originalHash.joinToString("") { "%02x".format(it) })
            val firebaseToken = auth.currentUser!!.getIdToken(false).await().token ?: error("No authenticated session.")
            val denied = okhttp3.Request.Builder().url(BuildConfig.EVIDENCE_FUNCTION_URL)
                .header("Authorization", "Bearer $firebaseToken")
                .post(manifest.toString().toRequestBody("application/json".toMediaType())).build()
            withContext(Dispatchers.IO) {
                http.newCall(denied).execute().use { check(it.code == 403) { "An uncommitted upload operation was incorrectly authorized." } }
                val publicUrl = "https://bddwlcznllmcskisgjrz.supabase.co/storage/v1/object/public/defect-evidence/${synced.imageRemoteUrl}"
                http.newCall(okhttp3.Request.Builder().url(publicUrl).build()).execute().use {
                    check(!it.isSuccessful) { "Private evidence was publicly readable without authorization." }
                }
            }
            android.util.Log.i("BuildTrackLiveTest", "unauthorized_upload=403_PASS public_read=DENIED_PASS")
        } catch (e: CancellationException) { throw e }
        catch (e: EvidenceException) {
            throw AssertionError("Live evidence step failed: ${e.stage} HTTP ${e.httpStatus ?: 0} ${e.problem.name}. Local source retained.")
        } finally {
            listener?.remove(); scope.cancel(); downloaded.delete()
            assertTrue("Existing local photograph must remain", original.isFile)
            assertArrayEquals("Existing local photograph must remain unchanged", originalHash, digest(original))
        }
    }

    @Test fun authorizedManagerOrSupervisorCanViewEvidence(): Unit = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("allowLiveEvidence") == "true")
        val id = args.getString("defectId") ?: error("A test defect ID is required.")
        val app = ApplicationProvider.getApplicationContext<BuildTrackApp>()
        val auth = app.auth ?: error("Firebase unavailable.")
        val user = auth.currentUser ?: error("Sign in normally before this test.")
        val role = user.getIdToken(false).await().claims["role"] as? String
        require(role in listOf("HEAD_OFFICE_MANAGER", "SITE_SUPERVISOR")) { "A manager or supervisor session is required." }
        val doc = com.google.firebase.firestore.FirebaseFirestore.getInstance(app.firebaseApp!!)
            .collection("defects").document(id).get(com.google.firebase.firestore.Source.SERVER).await()
        val path = doc.getString("imagePath") ?: error("No committed photograph path.")
        val file = File(app.cacheDir, "viewer-${UUID.randomUUID()}.jpg")
        try {
            EvidenceClient(BuildConfig.EVIDENCE_FUNCTION_URL, user.uid, auth).download(id, path, file)
            check(file.isFile && file.length() in 1..EvidenceLimits.MAX_BYTES)
            args.getString("expectedHash")?.let { expected ->
                check(digest(file).joinToString("") { "%02x".format(it) } == expected) { "Viewer bytes differ from the original." }
            }
            android.util.Log.i("BuildTrackLiveTest", "authorized_staff_download=PASS")
        } catch (e: EvidenceException) {
            throw AssertionError("Staff download failed: ${e.stage} HTTP ${e.httpStatus ?: 0} ${e.problem.name}")
        } finally { file.delete() }
    }
}
