package com.shaheem.buildtrack

import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import com.shaheem.buildtrack.data.repository.DefectRepository
import com.shaheem.buildtrack.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import org.junit.Test
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import java.io.File

/** Real Android Room + Firebase SDKs, against local Firebase emulators only. Never touches production. */
class EmulatorWorkflowTest {
    @Test fun engineerOfflineSaveManagerAssignmentRepairAndSupervisorVerification() = runBlocking {
        assumeTrue(BuildConfig.FIREBASE_EMULATOR_HOST.isNotBlank())
        val app = ApplicationProvider.getApplicationContext<BuildTrackApp>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var listener: com.google.firebase.firestore.ListenerRegistration? = null
        suspend fun signIn(uid: String): DefectRepository {
            listener?.remove()
            app.auth!!.signOut()
            app.auth!!.signInWithEmailAndPassword("$uid@example.test", "EmulatorOnly123!").await()
            val repo = app.repository(uid)
            listener = repo.listen(scope) { }
            withTimeout(20_000) { repo.projects.first { it.any { p -> p.projectId == "device-site" } } }
            return repo
        }
        try {
            val engineer = signIn("engineer")
            val file = File(app.filesDir, "photos/engineer/test-${System.nanoTime()}.jpg").apply { parentFile!!.mkdirs() }
            android.graphics.Bitmap.createBitmap(32,32,android.graphics.Bitmap.Config.ARGB_8888).apply {
                eraseColor(android.graphics.Color.RED)
                file.outputStream().use { compress(android.graphics.Bitmap.CompressFormat.JPEG,90,it) }; recycle()
            }
            // Disable Firestore transport to verify the save itself does not depend on a remote write.
            val cloud = com.google.firebase.firestore.FirebaseFirestore.getInstance(app.firebaseApp!!)
            cloud.disableNetwork().await()
            val id = withTimeout(5_000) { engineer.saveDefect("Concrete crack test", "Test evidence at the structural joint for workflow verification.", "device-site", DefectCategory.CONCRETE_CRACK, DefectPriority.HIGH, "A", "2", "204", file.absolutePath, 6.9,79.8) }
            WorkManager.getInstance(app).cancelAllWorkByTag("sync-engineer").result.get()
            assertEquals(SyncStatus.PENDING.name, engineer.db.defects().get(id)!!.syncStatus)
            cloud.enableNetwork().await()
            assertTrue(engineer.synchronize())
            assertEquals(SyncStatus.SYNCED.name, engineer.db.defects().get(id)!!.syncStatus)
            // Repeated synchronization does not create another record or duplicate history.
            assertTrue(engineer.synchronize())
            val manager = signIn("manager")
            manager.resolve(id)
            manager.assignDefect(id,"repairer","repairer",System.currentTimeMillis()+86400000,"Repair and provide photographic evidence.")
            assertEquals("ASSIGNED",manager.db.defects().get(id)!!.status)
            val repairer = signIn("repairer")
            repairer.resolve(id); repairer.startRepair(id)
            val after = File(app.filesDir,"photos/repairer/after-${System.nanoTime()}.jpg").apply { parentFile!!.mkdirs(); file.copyTo(this) }
            repairer.uploadRepairEvidence(id,after.absolutePath,"Repair complete and ready for inspection.")
            WorkManager.getInstance(app).cancelAllWorkByTag("sync-repairer").result.get()
            assertTrue(repairer.synchronize())
            assertEquals("READY_FOR_INSPECTION",repairer.db.defects().get(id)!!.status)
            val supervisor = signIn("supervisor")
            supervisor.resolve(id); supervisor.supervisorVerify(id,true,"Inspected repair and confirmed satisfactory.")
            assertEquals("RESOLVED",supervisor.db.defects().get(id)!!.status)
            supervisor.loadHistory(id)
            assertEquals(5,supervisor.db.defects().history(id).first().size)
        } finally { listener?.remove(); scope.cancel(); app.auth?.signOut() }
    }
}
