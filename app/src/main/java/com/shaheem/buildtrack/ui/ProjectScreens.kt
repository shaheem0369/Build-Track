package com.shaheem.buildtrack.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shaheem.buildtrack.domain.*
import androidx.compose.runtime.saveable.rememberSaveable

@Composable fun WorkflowMetrics(defects: List<com.shaheem.buildtrack.data.local.DefectEntity>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DefectStatus.entries.forEach { status -> MetricCard(status.label, defects.count { it.status == status.name }.toString(), MaterialTheme.colorScheme.primary, Modifier.widthIn(min = 110.dp)) }
        MetricCard("Overdue", defects.count { it.deadline in 1 until System.currentTimeMillis() && it.status !in listOf("RESOLVED", "REJECTED") }.toString(), MaterialTheme.colorScheme.error)
    }
}
@Composable fun ProjectsScreenLink(model: AppViewModel) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }) { Text("View assigned projects and personnel") }
    if (show) androidx.compose.ui.window.Dialog(onDismissRequest = { show = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) { Column {
            TextButton(onClick = { show = false }) { Text("Back to profile") }
            ProjectSummary(model)
        } }
    }
}

@Composable fun AssignDefectDialog(model: AppViewModel, defectId: String, currentAssignee: String,
    onDismiss: () -> Unit, onAssign: (String, String, Long, String, DefectPriority) -> Unit) {
    val defects by model.defects.collectAsStateWithLifecycle()
    val defect = defects.firstOrNull { it.localId == defectId } ?: return
    val flow = remember(defect.projectId) { model.repository!!.db.projects().members(defect.projectId) }
    val members by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val busy by model.busy.collectAsStateWithLifecycle()
    var assignee by rememberSaveable { mutableStateOf(defect.assignedTo) }
    var note by rememberSaveable { mutableStateOf("") }
    var deadline by rememberSaveable { mutableLongStateOf(defect.deadline) }
    var priority by rememberSaveable { mutableStateOf(defect.priority) }
    val eligible = members.filter { it.active && it.role in listOf("SITE_ENGINEER","SITE_SUPERVISOR") }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Assign Corrective Work")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("${defect.title}\n${defect.projectName}\n${defect.building} / ${defect.floor} / ${defect.room}")
        if(eligible.isEmpty()) Text("No active engineers or supervisors. Add registered staff to this project first.")
        eligible.forEach { member -> Row { RadioButton(assignee==member.userId,{assignee=member.userId});Text("${member.fullName} • ${member.role.replace('_',' ')}",Modifier.padding(top=12.dp)) } }
        DateTimeField("Repair task deadline",deadline,true,{deadline=it})
        ChoiceDropdown("Priority",DefectPriority.entries.map{it.name},priority,{priority=it})
        OutlinedTextField(note,{note=it},label={Text("Repair instructions / reassignment reason")},minLines=3)
        if(defect.status!="PENDING") Text("Reassignment restarts the task as Assigned. Earlier repair evidence and history remain retained.")
    }},confirmButton={Button(enabled=!busy && eligible.any{it.userId==assignee} && deadline>0 && note.trim().length in 5..1000,onClick={
        val member=eligible.first{it.userId==assignee};onAssign(assignee,member.fullName,deadline,note,DefectPriority.valueOf(priority))
    }){Text("Assign task")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
@Composable fun AuthorizedProjectSelector(model: AppViewModel) {
    val projects by model.projects.collectAsStateWithLifecycle()
    val selected by model.selectedProject.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(projects.firstOrNull { it.projectId == selected }?.projectName ?: "All authorized projects") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("All authorized projects") }, onClick = { model.selectProject("All"); open = false })
            projects.forEach { project -> DropdownMenuItem(text = { Text(project.projectName) }, onClick = { model.selectProject(project.projectId); open = false }) }
        }
    }
}
@Composable fun ProjectsScreen(model: AppViewModel, openMap: () -> Unit, openDefects: () -> Unit = openMap, openTasks: () -> Unit = openDefects) {
    val authorizedRole by model.role.collectAsStateWithLifecycle()
    if (authorizedRole == UserRole.HEAD_OFFICE_MANAGER) { ManageProjectsScreen(model, openMap, openDefects, openTasks); return }
    val projects by model.projects.collectAsStateWithLifecycle()
    val defects by model.defects.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your construction projects", style = MaterialTheme.typography.headlineSmall)
        Text("Only projects assigned by your administrator appear here.")
        if (projects.isEmpty()) Text("No authorized projects are cached. Connect to the internet and ask your administrator to add your account to a project.")
        projects.forEach { project ->
            Card { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(project.projectName, style = MaterialTheme.typography.titleLarge)
                Text(project.projectDescription); Text(project.siteAddress)
                Text("Blocks: ${project.buildings.ifBlank { "Not specified" }} • ${project.projectStatus}")
                Text("${project.latitude}, ${project.longitude}")
                val siteDefects = defects.filter { it.projectId == project.projectId }
                Text("${siteDefects.count { it.status == DefectStatus.RESOLVED.name }} resolved / ${siteDefects.size} defects")
                val flow = remember(project.projectId) { model.repository!!.db.projects().members(project.projectId) }
                val members by flow.collectAsStateWithLifecycle(initialValue = emptyList())
                Text("Project personnel", style = MaterialTheme.typography.titleMedium)
                members.forEach { Text("${it.fullName} • ${it.role.replace('_', ' ')}") }
                Button(onClick = { model.selectProject(project.projectId); openMap() }) { Text("Select project and open map") }
            } }
        }
    }
}

@Composable fun OutboxPanel(model: AppViewModel) {
    val repo = model.repository ?: return
    val flow = remember(repo) { repo.db.defects().outbox() }
    val pending by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    Text("Pending synchronization (${pending.size})", style = MaterialTheme.typography.titleMedium)
    pending.forEach { defect ->
        Card { Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(defect.title)
            Text(com.shaheem.buildtrack.domain.synchronizationLabel(defect.syncStatus, defect.metadataSyncStatus, defect.evidenceStatus))
            Text("${if (defect.isDeleted) "Deletion • " else ""}Metadata: ${SyncStatus.valueOf(defect.metadataSyncStatus).label} • Photo: ${evidenceStatusLabel(defect.evidenceStatus)}")
            TextButton(onClick = { model.retryDefect(defect.localId) }) { Text("Retry this report") }
            if (defect.syncError.isNotBlank()) {
                Text(defect.syncError)
                Text("Local report and photograph retained until synchronization succeeds.")
            }
        } }
    }
    if (pending.isNotEmpty()) OutlinedButton(onClick = model::sync) { Text("Retry synchronization") }
}


