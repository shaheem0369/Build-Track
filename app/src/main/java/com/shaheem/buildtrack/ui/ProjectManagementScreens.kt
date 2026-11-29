package com.shaheem.buildtrack.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shaheem.buildtrack.data.local.*
import com.shaheem.buildtrack.domain.*
import java.time.*

@Composable fun ManagementPage(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

/** Material date picker uses UTC dates; convert the selected date and local time into a device-zone instant. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DateTimeField(label: String, value: Long, includeTime: Boolean = false, onValue: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var timeOpen by remember { mutableStateOf(false) }
    val local = remember(value) { Instant.ofEpochMilli(value.takeIf { it > 0 } ?: System.currentTimeMillis()).atZone(ZoneId.systemDefault()) }
    val date = rememberDatePickerState(initialSelectedDateMillis = local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    val time = rememberTimePickerState(initialHour = local.hour, initialMinute = local.minute, is24Hour = true)
    var selectedDay by remember { mutableStateOf(local.toLocalDate()) }
    OutlinedButton(onClick = { open = true }) { Text("$label: ${if (value > 0) displayDate(value) else "Choose date${if (includeTime) " and time" else ""}"}") }
    fun commit() { onValue(selectedDay.atTime(if (includeTime) LocalTime.of(time.hour,time.minute) else LocalTime.MIDNIGHT).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) }
    if (open) DatePickerDialog(onDismissRequest = { open = false }, confirmButton = { TextButton(onClick = {
        selectedDay = Instant.ofEpochMilli(date.selectedDateMillis ?: return@TextButton).atZone(ZoneOffset.UTC).toLocalDate()
        open = false
        if (includeTime) timeOpen = true else commit()
    }) { Text(if (includeTime) "Next: time" else "Use date") } }, dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }) { DatePicker(date) }
    if (timeOpen) AlertDialog(onDismissRequest = { timeOpen = false }, title = { Text("$label • device timezone") }, text = { TimePicker(time) }, confirmButton = { TextButton(onClick = { commit(); timeOpen = false }) { Text("Use date and time") } }, dismissButton = { TextButton(onClick = { timeOpen = false }) { Text("Cancel") } })
}

@Composable fun ManageProjectsScreen(model: AppViewModel, openMap: () -> Unit, openDefects: () -> Unit, openTasks: () -> Unit) {
    val projects by model.projects.collectAsStateWithLifecycle()
    val defects by model.defects.collectAsStateWithLifecycle()
    val role by model.role.collectAsStateWithLifecycle()
    var current by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable { mutableStateOf("list") }
    var search by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("All") }
    val project = projects.firstOrNull { it.projectId == current }
    BackHandler(page != "list") { page = if (page == "team" || page == "edit") "details" else "list" }
    if (role != UserRole.HEAD_OFFICE_MANAGER) { Text("Manager authorization required."); return }
    when(page) {
        "create", "edit" -> ProjectFormScreen(model, if (page == "edit") project else null, { page = if (project == null) "list" else "details" }) { id -> current = id; page = "details" }
        "team" -> if (project != null) ProjectTeamScreen(model, project, { page = "details" }, { uid -> model.taskAssignee.value = uid; model.selectProject(project.projectId); openTasks() }) else ManagementPage("Project unavailable") { TextButton(onClick = { page = "list" }) { Text("Back") } }
        "details" -> if (project != null) {
            val site = defects.filter { it.projectId == project.projectId }
            val flow = remember(project.projectId) { model.repository!!.db.projects().members(project.projectId) }
            val members by flow.collectAsStateWithLifecycle(initialValue = emptyList())
            var archive by remember { mutableStateOf(false) }
            var archiveReason by rememberSaveable { mutableStateOf("") }
            ManagementPage(project.projectName) {
                TextButton(onClick = { page = "list" }) { Text("Back to projects") }
                Text(project.projectDescription); Text(project.siteAddress); Text("Buildings: ${project.buildings}")
                Text("${project.latitude}, ${project.longitude}")
                Text("Start: ${displayDate(project.startDate)}\nProject completion: ${displayDate(project.expectedCompletionDate)}\nStatus: ${project.projectStatus.replace('_',' ')}")
                Text("Engineers: ${members.count { it.active && it.role == "SITE_ENGINEER" }} • Supervisors: ${members.count { it.active && it.role == "SITE_SUPERVISOR" }}")
                WorkflowMetrics(site)
                Button(onClick = { page = "team" }) { Text("Manage project team") }
                Button(onClick = { model.selectProject(project.projectId); openDefects() }) { Text("View defect reports") }
                OutlinedButton(onClick = { model.selectProject(project.projectId); model.taskAssignee.value = "All"; openTasks() }) { Text("View assignments") }
                OutlinedButton(onClick = { model.selectProject(project.projectId); openMap() }) { Text("Open site map") }
                OutlinedButton(onClick = { page = "edit" }) { Text("Edit project settings") }
                if (project.projectStatus != "ARCHIVED") OutlinedButton(onClick = { archive = true }) { Text("Archive project") }
                ProjectActivity(model, project.projectId)
            }
            if (archive) AlertDialog(onDismissRequest = { archive = false }, title = { Text("Archive this project?") }, text = { Column {
                Text("Existing records are retained. New defects are blocked. Enter the reason; task deadlines remain separate.")
                OutlinedTextField(archiveReason, { archiveReason = it }, label = { Text("Archive reason") })
            } }, confirmButton = { TextButton(enabled = archiveReason.trim().length in 5..1000, onClick = { model.action { model.projectRepository.archive(project.projectId, archiveReason); archive = false; model.events.emit("Project archived on Firebase.") } }) { Text("Archive") } }, dismissButton = { TextButton(onClick = { archive = false }) { Text("Cancel") } })
        } else ManagementPage("Loading project…") { Text("The confirmed project will appear after its membership listener refreshes."); TextButton(onClick = { page = "list" }) { Text("Back to projects") } }
        else -> ManagementPage("Manage Construction Projects") {
            Button(onClick = { current = null; page = "create" }) { Text("Add project") }
            OutlinedTextField(search, { search = it }, label = { Text("Search projects") }, modifier = Modifier.fillMaxWidth())
            ChoiceDropdown("Status", listOf("All","ACTIVE","ON_HOLD","COMPLETED","ARCHIVED"), status, { status = it })
            val list = projects.filter { (status == "All" || it.projectStatus == status) && (it.projectName.contains(search,true) || it.siteAddress.contains(search,true)) }
            if (list.isEmpty()) Text("No matching managed projects. Create a project online or adjust the filters.")
            list.forEach { p ->
                val flow = remember(p.projectId) { model.repository!!.db.projects().members(p.projectId) }
                val members by flow.collectAsStateWithLifecycle(initialValue = emptyList())
                val site = defects.filter { it.projectId == p.projectId }
                Card(onClick = { current = p.projectId; page = "details" }) { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(p.projectName, style = MaterialTheme.typography.titleLarge); Text(p.siteAddress)
                    Text("${p.projectStatus.replace('_',' ')} • Completion: ${displayDate(p.expectedCompletionDate)}")
                    Text("${members.count { it.active && it.role == "SITE_ENGINEER" }} engineers • ${members.count { it.active && it.role == "SITE_SUPERVISOR" }} supervisors")
                    Text("${site.size} defects • ${site.count { it.status == "PENDING" }} pending • ${site.count { it.status == "IN_PROGRESS" }} in progress • ${site.count { it.status == "RESOLVED" }} resolved")
                } }
            }
        }
    }
}

@Composable fun ProjectFormScreen(model: AppViewModel, existing: ProjectEntity?, cancel: () -> Unit, saved: (String) -> Unit) {
    var name by rememberSaveable(existing?.projectId) { mutableStateOf(existing?.projectName.orEmpty()) }
    var description by rememberSaveable(existing?.projectId) { mutableStateOf(existing?.projectDescription.orEmpty()) }
    var address by rememberSaveable(existing?.projectId) { mutableStateOf(existing?.siteAddress.orEmpty()) }
    var buildings by rememberSaveable(existing?.projectId) { mutableStateOf(existing?.buildings.orEmpty()) }
    var latitude by rememberSaveable(existing?.projectId) { mutableStateOf(existing?.latitude?.toString().orEmpty()) }
    var longitude by rememberSaveable(existing?.projectId) { mutableStateOf(existing?.longitude?.toString().orEmpty()) }
    var start by rememberSaveable(existing?.projectId) { mutableLongStateOf(existing?.startDate ?: 0L) }
    var completion by rememberSaveable(existing?.projectId) { mutableLongStateOf(existing?.expectedCompletionDate ?: 0L) }
    var status by rememberSaveable(existing?.projectId) { mutableStateOf(existing?.projectStatus ?: "ACTIVE") }
    var reason by rememberSaveable(existing?.projectId) { mutableStateOf(if (existing == null) "Construction project created." else "") }
    var validation by remember { mutableStateOf<String?>(null) }
    val busy by model.busy.collectAsStateWithLifecycle()
    ManagementPage(if (existing == null) "Create construction project" else "Edit project") {
        TextButton(onClick = cancel) { Text("Cancel / back") }
        Text("Project creation and changes require internet. A Maps key is optional.")
        OutlinedTextField(name, { name = it }, label = { Text("Project name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(description, { description = it }, label = { Text("Description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(address, { address = it }, label = { Text("Site address") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(buildings, { buildings = it }, label = { Text("Building / block information") }, modifier = Modifier.fillMaxWidth())
        DateTimeField("Project start", start, onValue = { start = it })
        DateTimeField("Expected project completion", completion, onValue = { completion = it })
        LocationButton { lat, lng -> latitude = lat.toString(); longitude = lng.toString() }
        OutlinedTextField(latitude, { latitude = it }, label = { Text("Latitude") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(longitude, { longitude = it }, label = { Text("Longitude") }, modifier = Modifier.fillMaxWidth())
        ChoiceDropdown("Status", listOf("ACTIVE","ON_HOLD","COMPLETED","ARCHIVED"), status, { status = it })
        if (existing != null) OutlinedTextField(reason, { reason = it }, label = { Text("Reason for this change") }, modifier = Modifier.fillMaxWidth())
        validation?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(enabled = !busy, onClick = {
            val input = ProjectInput(name,description,address,buildings,latitude.toDoubleOrNull(),longitude.toDoubleOrNull(),start,completion,status)
            validation = input.error()
            if (validation == null) model.action(operation = if (existing == null) "project_create" else "project_update") { val id = model.projectRepository.save(input,existing,reason); saved(id); model.events.emit("Project saved on Firebase.") }
        }) { Text(if (existing == null) "Create project" else "Save project changes") }
    }
}

@Composable fun ProjectTeamScreen(model: AppViewModel, project: ProjectEntity, back: () -> Unit, tasks: (String) -> Unit) {
    val membersFlow = remember(project.projectId) { model.repository!!.db.projects().members(project.projectId) }
    val members by membersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val busy by model.busy.collectAsStateWithLifecycle()
    var email by rememberSaveable { mutableStateOf("") }
    var reason by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<StaffDirectoryEntry>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf<ProjectMemberEntity?>(null) }
    ManagementPage("Manage Project Team") {
        TextButton(onClick = back) { Text("Back to project") }
        Text(project.projectName)
        Text("Look up a registered staff email. Global roles are assigned by the trusted administrator; adding someone here grants project access only.")
        OutlinedTextField(email, { email = it; searched = false; results = emptyList() }, label = { Text("Registered staff email") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(reason, { reason = it }, label = { Text("Assignment / removal reason (required)") }, modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy, onClick = { model.action { results = model.projectRepository.lookupStaff(email); searched = true } }) { Text("Find registered engineer or supervisor") }
        if (searched && results.isEmpty()) Text("No eligible staff found. Ask the administrator to enroll this registered account in the staff directory.")
        results.forEach { staff -> Card { Column(Modifier.padding(12.dp)) {
            Text("${staff.fullName} • ${staff.role.label}\n${staff.email}")
            Button(enabled = !busy && reason.trim().length in 5..1000, onClick = { model.action { model.projectRepository.setMembership(project.projectId,staff,true,reason); model.events.emit("Staff project access confirmed."); results = emptyList() } }) { Text("Add to project") }
        } } }
        Text("Project personnel", style = MaterialTheme.typography.titleLarge)
        members.forEach { person -> Card { Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text("${person.fullName} • ${person.role.replace('_',' ')}")
            Text("Assigned ${displayDate(person.assignedAt)} • ${if (person.active) "Active" else "Access removed"}")
            TextButton(onClick = { tasks(person.userId) }) { Text("View assigned tasks") }
            if (person.active && person.role in listOf("SITE_ENGINEER","SITE_SUPERVISOR")) OutlinedButton(onClick = { remove = person }) { Text("Remove project access") }
        } } }
    }
    remove?.let { person -> AlertDialog(onDismissRequest = { remove = null }, title = { Text("Remove ${person.fullName}'s access?") }, text = { Text("The account will lose this project on refresh. Review and reassign their open tasks. Enter a removal reason in the team form before confirming.") }, confirmButton = { TextButton(enabled = !busy && reason.trim().length in 5..1000, onClick = { model.action { model.projectRepository.setMembership(project.projectId, StaffDirectoryEntry(person.userId,person.fullName,"",UserRole.valueOf(person.role)),false,reason); remove = null; model.events.emit("Project access removed.") } }) { Text("Remove access") } }, dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } }) }
}

@Composable fun ProjectActivity(model: AppViewModel, projectId: String) {
    val records by produceState<List<String>>(emptyList(),projectId) { value = try { model.projectRepository.activity(projectId) } catch (_: Exception) { listOf("Activity is unavailable offline.") } }
    Text("Project administration history", style = MaterialTheme.typography.titleMedium)
    records.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable fun ProjectSummary(model: AppViewModel) {
    val projects by model.projects.collectAsStateWithLifecycle()
    ManagementPage("Assigned project summary") {
        if (projects.isEmpty()) Text("No authorized projects are cached.")
        projects.forEach { project -> Card { Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(project.projectName,style=MaterialTheme.typography.titleLarge)
            Text(project.siteAddress); Text(project.projectDescription)
            Text("${project.projectStatus} • Project completion ${displayDate(project.expectedCompletionDate)}")
            val flow=remember(project.projectId){model.repository!!.db.projects().members(project.projectId)}
            val members by flow.collectAsStateWithLifecycle(initialValue=emptyList())
            members.filter{it.active}.forEach{Text("${it.fullName} • ${it.role.replace('_',' ')}")}
        } } }
        Text("Use the main Projects or Site Map screen to open project records.")
    }
}
