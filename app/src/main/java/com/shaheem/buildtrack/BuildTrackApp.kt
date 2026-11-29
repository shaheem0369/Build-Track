package com.shaheem.buildtrack

import android.app.Application
import androidx.room.Room
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.shaheem.buildtrack.data.remote.EvidenceClient
import com.shaheem.buildtrack.data.local.BuildTrackDatabase
import com.shaheem.buildtrack.data.repository.DefectRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.security.MessageDigest

class BuildTrackApp : Application() {
    val internet by lazy { com.shaheem.buildtrack.data.sync.InternetMonitor(this) }
    val firebaseApp: FirebaseApp? get() = FirebaseApp.getApps(this).firstOrNull { it.name == "buildtrack-emulator" }
        ?: FirebaseApp.getApps(this).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            internet.online.collect { connected ->
                android.util.Log.i("BuildTrackNetwork", "validated_internet=$connected")
                if (connected) auth?.currentUser?.uid?.let {
                    com.shaheem.buildtrack.data.sync.SyncScheduler.reconnected(this@BuildTrackApp, it)
                }
            }
        }
        if (BuildConfig.DEBUG && BuildConfig.FIREBASE_EMULATOR_HOST.isNotBlank()) {
            val app = FirebaseApp.initializeApp(this, com.google.firebase.FirebaseOptions.Builder()
                .setProjectId("demo-buildtrack").setApplicationId("1:123456789:android:0123456789abcdef")
                .setApiKey("emulator-only-not-a-production-key").setStorageBucket("demo-buildtrack.appspot.com").build(), "buildtrack-emulator")
            FirebaseAuth.getInstance(app).useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 9099)
            FirebaseFirestore.getInstance(app).useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 8080)
        }
    }
    val configured: Boolean get() = FirebaseApp.getApps(this).isNotEmpty()
    val auth: FirebaseAuth? get() = firebaseApp?.let { FirebaseAuth.getInstance(it) }
    private val repositories = mutableMapOf<String, DefectRepository>()
    private val appScope = CoroutineScope(Dispatchers.IO)

    @Synchronized
    fun repository(uid: String): DefectRepository = repositories.getOrPut(uid) {
        val accountKey = MessageDigest.getInstance("SHA-256")
            .digest(uid.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val db = Room.databaseBuilder(this, BuildTrackDatabase::class.java, "buildtrack-$accountKey.db")
            .addMigrations(BuildTrackDatabase.MIGRATION_1_2, BuildTrackDatabase.MIGRATION_2_3, BuildTrackDatabase.MIGRATION_3_4)
            .build()
        val firestore = firebaseApp?.let { FirebaseFirestore.getInstance(it) }
        // Emulator JWTs must never be sent to the production evidence service.
        val evidence = auth?.takeIf { BuildConfig.FIREBASE_EMULATOR_HOST.isBlank() }
            ?.let { EvidenceClient(BuildConfig.EVIDENCE_FUNCTION_URL, uid, it) { event ->
                android.util.Log.i("BuildTrackEvidence", "stage=${event.stage} status=${event.httpStatus ?: 0} result=${event.result}")
            } }
        val repo = DefectRepository(this, uid, db, auth, firestore, evidence)
        repo
    }
}
