package com.shaheem.buildtrack.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shaheem.buildtrack.domain.*

@Composable fun CurrentTime(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while(true) { kotlinx.coroutines.delay(30_000); now = System.currentTimeMillis() } }
    return now
}
@Composable fun DeadlineIndicator(deadline: Long, status: String) {
    val now = CurrentTime()
    val state = Deadlines.state(deadline,status,now)
    val color = when(state) {
        DeadlineState.OVERDUE -> MaterialTheme.colorScheme.error
        DeadlineState.APPROACHING -> Color(0xFF946200)
        DeadlineState.WITHIN_DEADLINE -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text("${state.name.replace('_',' ')}${if (deadline > 0) " • ${displayDate(deadline)}" else ""}", color = color, style = MaterialTheme.typography.labelLarge)
    if (deadline > 0 && state !in listOf(DeadlineState.CLOSED,DeadlineState.NOT_SET)) Text(Deadlines.remaining(deadline,now), style = MaterialTheme.typography.bodySmall)
}
@Composable fun AssignedTasksScreen(model: AppViewModel, open: (String) -> Unit) {
    val all by model.defects.collectAsStateWithLifecycle()
    val uid by model.uid.collectAsStateWithLifecycle()
    val assignee by model.taskAssignee.collectAsStateWithLifecycle()
    val project by model.selectedProject.collectAsStateWithLifecycle()
    val role by model.role.collectAsStateWithLifecycle()
    val now = CurrentTime()
    var status by rememberSaveable { mutableStateOf("All Tasks") }
    val tasks = all.filter { d -> d.assignedTo.isNotBlank() && (if (role == UserRole.HEAD_OFFICE_MANAGER && assignee == "All") true else d.assignedTo == (if (assignee == "Self" || role != UserRole.HEAD_OFFICE_MANAGER) uid else assignee)) && (project == "All" || d.projectId == project) }
    val filtered = tasks.filter { d -> when(status) {
        "Overdue" -> Deadlines.state(d.deadline,d.status,now) == DeadlineState.OVERDUE
        "Completed" -> d.status == "RESOLVED"
        "All Tasks" -> true
        else -> DefectStatus.valueOf(d.status).label == status
    } }.sortedBy { it.deadline.takeIf { time -> time > 0 } ?: Long.MAX_VALUE }
    ManagementPage("My Assigned Tasks") {
        Text(if (role == UserRole.HEAD_OFFICE_MANAGER) "Authorized project tasks" else "Repair tasks assigned to your account")
        AuthorizedProjectSelector(model)
        ChoiceDropdown("Tasks",listOf("All Tasks","Assigned","In Progress","Ready for Inspection","Overdue","Completed"),status,{status=it})
        if (filtered.isEmpty()) Text("No tasks match this selection.")
        filtered.forEach { d -> Card(onClick = { open(d.localId) }) { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(d.title,style=MaterialTheme.typography.titleLarge); Text("${d.projectName} • ${d.building} / ${d.floor} / ${d.room}")
            PriorityBadge(d.priority); StatusBadge(d.status)
            Text("Assigned to ${d.assignedToName} • ${displayDate(d.assignedAt)}")
            DeadlineIndicator(d.deadline,d.status)
            Text("Repair instructions: ${d.managerNote}")
            if (d.lastInspectionNote.isNotBlank()) Text("Inspection / rework: ${d.lastInspectionNote}")
            if (d.repairSubmittedAt > 0) Text("Submitted: ${displayDate(d.repairSubmittedAt)}")
            Text("Metadata: ${SyncStatus.valueOf(d.metadataSyncStatus).label} • Photo: ${evidenceStatusLabel(d.evidenceStatus)}")
        } } }
    }
}
@Composable fun DeadlineAdjustmentDialog(model: AppViewModel, id: String, previous: Long, dismiss: () -> Unit) {
    var deadline by rememberSaveable { mutableLongStateOf(previous) }
    var reason by rememberSaveable { mutableStateOf("") }
    val busy by model.busy.collectAsStateWithLifecycle()
    AlertDialog(onDismissRequest=dismiss,title={Text("Adjust repair deadline")},text={Column {
        DateTimeField("Task deadline",deadline,true,{deadline=it})
        OutlinedTextField(reason,{reason=it},label={Text("Reason / instructions (required)")})
    }},confirmButton={Button(enabled=!busy && reason.trim().length in 5..1000,onClick={model.action { model.repository!!.adjustDeadline(id,deadline,reason); dismiss(); model.events.emit("Deadline confirmed and recorded in history.") }}){Text("Save deadline")}},dismissButton={TextButton(onClick=dismiss){Text("Cancel")}})
}

@Composable fun ManagerQueues(model: AppViewModel, defects: List<com.shaheem.buildtrack.data.local.DefectEntity>, open: (String) -> Unit) {
    val now=CurrentTime()
    val sections=listOf("Recent Defect Reports" to defects.sortedByDescending{it.createdAt},
        "Tasks Awaiting Assignment" to defects.filter{it.status=="PENDING"},
        "Overdue Repair Tasks" to defects.filter{Deadlines.state(it.deadline,it.status,now)==DeadlineState.OVERDUE},
        "Completed Repairs Awaiting Inspection" to defects.filter{it.status=="READY_FOR_INSPECTION"})
    sections.forEach{(name,list)-> Text(name,style=MaterialTheme.typography.titleLarge)
        if(list.isEmpty()) Text("No items in this queue.")
        list.take(3).forEach{d->DefectCard(d,model){open(d.localId)}}
    }
    Text("Project Performance",style=MaterialTheme.typography.titleLarge)
    defects.groupBy{it.projectId}.forEach{(_,site)->Text("${site.first().projectName}: ${site.count{it.status=="RESOLVED"}} resolved / ${site.size} defects")}
}
