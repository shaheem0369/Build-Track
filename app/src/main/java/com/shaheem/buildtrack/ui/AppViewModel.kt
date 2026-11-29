package com.shaheem.buildtrack.ui

import android.app.Application
import android.util.Log
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.shaheem.buildtrack.BuildTrackApp
import com.shaheem.buildtrack.data.local.DefectEntity
import com.shaheem.buildtrack.data.local.ProjectEntity
import com.shaheem.buildtrack.data.local.UserEntity
import com.shaheem.buildtrack.data.repository.DefectRepository
import com.shaheem.buildtrack.data.sync.SyncScheduler
import com.shaheem.buildtrack.domain.Workflow
import com.shaheem.buildtrack.domain.UserRole
import com.shaheem.buildtrack.domain.Validation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as BuildTrackApp
    val configured = app.configured

    private val _uid = MutableStateFlow(app.auth?.currentUser?.uid)
    val uid = _uid.asStateFlow()

    val defects = MutableStateFlow<List<DefectEntity>>(emptyList())
    val projects = MutableStateFlow<List<ProjectEntity>>(emptyList())
    val profile = MutableStateFlow<UserEntity?>(null)
    val role = MutableStateFlow(UserRole.SITE_ENGINEER)
    val selectedProject = MutableStateFlow("All")
    val taskAssignee = MutableStateFlow("Self")

    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val online = app.internet.online
    val events = MutableSharedFlow<String>(extraBufferCapacity = 8)

    val preferences = app.getSharedPreferences("buildtrack_settings", 0)
    val theme = MutableStateFlow(preferences.getString("theme", "System") ?: "System")

    val repository: DefectRepository? get() = _uid.value?.let { app.repository(it) }
    val projectRepository get() = com.shaheem.buildtrack.data.repository.ProjectRepository(app, app.auth ?: error("Firebase is not configured."), FirebaseFirestore.getInstance(app.firebaseApp!!))

    private var accountJob: Job? = null

    private val authListener = FirebaseAuth.AuthStateListener { auth ->
        switchAccount(auth.currentUser?.uid)
    }

    init {
        app.auth?.addAuthStateListener(authListener)
    }

    fun selectProject(projectId: String) {
        selectedProject.value = projectId
    }

    private fun switchAccount(id: String?) {
        accountJob?.cancel()
        _uid.value = id
        defects.value = emptyList(); projects.value = emptyList(); profile.value = null
        role.value = UserRole.SITE_ENGINEER; selectedProject.value = "All"; taskAssignee.value = "Self"; error.value = null
        if (id == null) return
        accountJob = viewModelScope.launch {
            val repo = app.repository(id)
            launch { repo.defects.collect { defects.value = it } }
            launch { repo.projects.collect { projects.value = it; if (selectedProject.value != "All" && it.none { p -> p.projectId == selectedProject.value }) selectedProject.value = "All" } }
            launch { repo.profile.collect { cached ->
                profile.value = cached
                cached?.role?.let { saved -> UserRole.entries.firstOrNull { it.name == saved }?.let { role.value = it } }
            } }
            launch {
                try { role.value = repo.currentRole(); repo.cacheProfile(role.value); repo.refreshProfile() }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { events.tryEmit("Profile refresh unavailable. Cached project data is available offline.") }
            }
            SyncScheduler.enqueue(app, id)
            val listener = repo.listen(this) { events.tryEmit(it) }
            try { kotlinx.coroutines.awaitCancellation() } finally { listener?.remove() }
        }
    }
    fun authenticate(name: String, email: String, password: String, confirm: String, register: Boolean) {
        error.value = if (register) Validation.registration(name, email, password, confirm) else Validation.login(email, password)
        if (error.value != null) return

        action {
            val auth = app.auth ?: error("Add app/google-services.json to enable Firebase backend.")
            if (register) {
                val user = auth.createUserWithEmailAndPassword(email.trim(), password).await().user!!
                user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
                repository?.cacheProfile(UserRole.SITE_ENGINEER)

                // Registration defaults to Site Engineer. Privileged roles require backend authorization.
                FirebaseFirestore.getInstance(app.firebaseApp!!).collection("users").document(user.uid).set(
                    mapOf(
                        "uid" to user.uid,
                        "fullName" to name.trim(),
                        "email" to email.trim(),
                        "role" to UserRole.SITE_ENGINEER.name
                    ),
                    SetOptions.merge()
                ).await()
            } else {
                auth.signInWithEmailAndPassword(email.trim(), password).await()
            }
        }
    }

    fun resetPassword(email: String) {
        Validation.login(email, "placeholder")?.let {
            error.value = it
            return
        }
        action {
            val auth = app.auth ?: error("Firebase is not configured.")
            auth.sendPasswordResetEmail(email.trim()).await()
            events.emit("Password reset link dispatched if account is registered.")
        }
    }

    fun logout() {
        val old = uid.value
        if (old != null) {
            WorkManager.getInstance(app).cancelAllWorkByTag("sync-$old")
        }
        accountJob?.cancel()
        app.auth?.signOut()
        switchAccount(null)
    }

    fun setTheme(value: String) {
        theme.value = value
        preferences.edit().putString("theme", value).apply()
    }

    fun sync() {
        uid.value?.let {
            SyncScheduler.enqueue(app, it)
            events.tryEmit("Sync queued. It will execute when connected.")
        }
    }

    fun retryDefect(id: String) {
        val account = uid.value ?: return
        action {
            val repo = repository ?: error("Please sign in again.")
            val report = repo.db.defects().get(id) ?: error("Report not found.")
            if (report.ownerUserId == account && report.pendingAction != "REPAIR") repo.retryOriginalEvidence(id)
            else SyncScheduler.enqueue(app, account, id)
            events.emit("Report retry queued. Its saved photograph will be retained.")
        }
    }

    fun action(operation: String = "action", block: suspend () -> Unit) {
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            error.value = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val firestoreError = generateSequence<Throwable>(e) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                // Only operation labels and SDK error codes enter Logcat. Never log tokens, credentials,
                // document data, exception messages or the Throwable (which may contain request details).
                if (firestoreError != null) Log.w("BuildTrackFirebase", "operation=$operation firestore_code=${firestoreError.code.name}")
                val message = if (firestoreError != null) when (firestoreError.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> if (operation == "project_create")
                        "Firebase denied project creation (PERMISSION_DENIED). Confirm your manager role and ask your administrator to publish the current BuildTrack Firestore rules."
                        else "Firebase denied this action (PERMISSION_DENIED). Check your account and project access."
                    FirebaseFirestoreException.Code.UNAUTHENTICATED -> "Firebase could not verify your session (UNAUTHENTICATED). Sign out and sign in again."
                    FirebaseFirestoreException.Code.UNAVAILABLE -> "Firebase is unavailable (UNAVAILABLE). Check your connection and retry."
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "Firebase took too long to respond (DEADLINE_EXCEEDED). Please retry."
                    else -> "Firebase could not complete this action (${firestoreError.code.name}). Please retry or contact your administrator."
                } else when (e) {
                    is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException ->
                        "Email or password is incorrect. Please verify."
                    is FirebaseAuthUserCollisionException ->
                        "An account already exists for this email. Sign in instead."
                    is com.google.firebase.FirebaseNetworkException ->
                        "Unable to reach server. Check internet connection."
                    is IllegalArgumentException, is IllegalStateException ->
                        e.message ?: "Invalid request."
                    else ->
                        "Operation could not be completed. Check connection and retry."
                }
                error.value = message
                events.emit(message)
            } finally {
                busy.value = false
            }
        }
    }

    override fun onCleared() {
        app.auth?.removeAuthStateListener(authListener)
    }
}

