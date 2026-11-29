package com.shaheem.buildtrack

import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.shaheem.buildtrack.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import java.util.concurrent.atomic.AtomicReference

/** Explicitly labelled fixture. Run create offline, restart the process, then verify offline/online. */
class OfflineDeviceTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val permission = GrantPermissionRule.grant(android.Manifest.permission.CAMERA)
    @Test fun offlineRoundTrip(): Unit = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("allowLiveEvidence") == "true")
        val app = ApplicationProvider.getApplicationContext<BuildTrackApp>()
        val user = app.auth!!.currentUser ?: error("Sign in normally first")
        val repo = app.repository(user.uid)
        val journal = app.getSharedPreferences("offline-evidence-fixture", 0)
        val key = "id-${user.uid}"
        val phase = args.getString("phase") ?: "verifyOffline"
        val id = if (phase == "create") {
            assertFalse("Device must be offline", app.internet.online.value)
            require(journal.getString(key, null) == null) { "Fixture already exists; verify it instead" }
            val project = repo.projects.first().first { it.authorized && it.projectStatus == "ACTIVE" }
            val newId = UUID.randomUUID().toString()
            val captured = AtomicReference<String>()
            compose.setContent { com.shaheem.buildtrack.ui.theme.BuildTrackTheme {
                com.shaheem.buildtrack.ui.CameraPanel(user.uid, false, onPhoto = { captured.set(it) }, onClose = {})
            } }
            compose.waitUntil(30_000) { compose.onAllNodes(hasText("Capture Defect Photo") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Capture Defect Photo").performClick()
            compose.waitUntil(20_000) { captured.get() != null }
            val source = File(captured.get())
            repo.saveDefect("[Offline test] Persistent photo sync", "Explicit offline synchronization fixture, not a construction defect.",
                project.projectId, DefectCategory.OTHER, DefectPriority.LOW, "Test block", "Test floor", "Test room",
                source.absolutePath, project.latitude, project.longitude, newId)
            // Exercise a permitted offline text edit; photograph stays attached and unchanged.
            repo.saveDefect("[Offline test] Persistent photo sync", "Offline text edit retained with the original captured photograph.",
                project.projectId, DefectCategory.OTHER, DefectPriority.LOW, "Test block", "Test floor", "Test room",
                source.absolutePath, project.latitude, project.longitude, newId)
            val hash = MessageDigest.getInstance("SHA-256").digest(source.readBytes()).joinToString("") { "%02x".format(it) }
            assertTrue(journal.edit().putString(key, newId).putString("hash-$newId", hash).commit())
            val deletedId = UUID.randomUUID().toString()
            repo.saveDefect("[Offline test] Retained tombstone", "Dedicated soft deletion fixture; its row and photo must remain saved.",
                project.projectId, DefectCategory.OTHER, DefectPriority.LOW, "Test block", "Test floor", "Test room",
                source.absolutePath, project.latitude, project.longitude, deletedId)
            repo.deleteDefect(deletedId)
            assertTrue(repo.db.defects().get(deletedId)!!.isDeleted)
            assertTrue(source.isFile)
            assertTrue(journal.edit().putString("deleted-$newId", deletedId).commit())
            newId
        } else journal.getString(key, null) ?: error("Create the offline fixture first")
        var report = repo.db.defects().get(id)!!
        require(report.title.startsWith("[Offline test]") && !report.isDeleted)
        if (phase == "online") {
            withTimeout(30_000) { app.internet.online.first { it } }
            // Do not call synchronize(): this must prove automatic WorkManager processing.
            withTimeout(180_000) { while (repo.db.defects().get(id)?.evidenceStatus != "UPLOADED") delay(1000) }
            report = repo.db.defects().get(id)!!
            assertEquals("Fully Synced", synchronizationLabel(report.syncStatus, report.metadataSyncStatus, report.evidenceStatus))
            val target = File(app.cacheDir, "offline-test-check.jpg")
            try {
                com.shaheem.buildtrack.data.remote.EvidenceClient(BuildConfig.EVIDENCE_FUNCTION_URL, user.uid, app.auth!!)
                    .download(id, report.imageRemoteUrl, target)
                assertArrayEquals(File(report.imageLocalPath).readBytes(), target.readBytes())
            } finally { target.delete() }
        } else {
            assertFalse(app.internet.online.value)
            assertEquals(SyncStatus.PENDING.name, report.syncStatus)
            assertTrue(report.imageRemoteUrl.isBlank())
        }
        val source = File(report.imageLocalPath)
        assertTrue(repo.db.defects().get(journal.getString("deleted-$id", null)!!)!!.isDeleted)
        val hash = MessageDigest.getInstance("SHA-256").digest(source.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(journal.getString("hash-$id", null), hash)
        android.util.Log.i("BuildTrackLiveTest", "offline_phase=$phase PASS source_unchanged=PASS")
    }
}
