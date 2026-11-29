package com.shaheem.buildtrack.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import com.shaheem.buildtrack.R
import com.shaheem.buildtrack.data.local.DefectEntity
import com.shaheem.buildtrack.data.local.ProjectEntity
import com.shaheem.buildtrack.domain.*
import com.shaheem.buildtrack.ui.theme.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildTrackAppShell(model: AppViewModel) {
    val uid by model.uid.collectAsStateWithLifecycle()
    val online by model.online.collectAsStateWithLifecycle()
    val role by model.role.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(model) {
        model.events.collect { snackbar.showSnackbar(it) }
    }

    key(uid) {
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route ?: "home"

        val tabs = listOf(
            Triple("home", "Dashboard", Icons.Default.Home),
            Triple("defects", "Defects", Icons.AutoMirrored.Filled.Assignment),
            if (role == UserRole.SITE_ENGINEER) Triple("create", "+ Report", Icons.Default.AddCircle) else Triple("projects", "Projects", Icons.Default.Business),
            Triple("map", "Site Map", Icons.Default.Map),
            Triple("profile", "Profile", Icons.Default.Person)
        )

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                if (uid != null && route !in listOf("create", "edit/{id}", "scan")) {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(R.drawable.ic_buildtrack),
                                    contentDescription = "BuildTrack Logo",
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("BuildTrack", style = MaterialTheme.typography.titleMedium)
                                    Text(role.label, style = MaterialTheme.typography.labelSmall, color = ConstructionOrange)
                                }
                            }
                        },
                        navigationIcon = {
                            if (route !in tabs.map { it.first }) {
                                IconButton(onClick = { nav.popBackStack() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { nav.navigate("scan") }) {
                                Icon(Icons.Default.QrCodeScanner, "Scan Defect QR")
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (uid != null && route != "create" && route in tabs.map { it.first }) {
                    NavigationBar {
                        tabs.forEach { (path, label, icon) ->
                            NavigationBarItem(
                                selected = route == path,
                                onClick = {
                                    nav.navigate(path) {
                                        popUpTo("home") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        icon,
                                        label,
                                        tint = if (path == "create") ConstructionOrange else LocalContentColor.current
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (uid != null && !online) {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CloudOff, null, tint = ConstructionOrange, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Offline Mode • Defect reports save locally in Room and queue for cloud sync.",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                if (uid == null) {
                    AuthScreen(model)
                } else {
                    NavHost(nav, startDestination = "home", modifier = Modifier.weight(1f)) {
                        composable("home") {
                            Column {
                                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (role == UserRole.HEAD_OFFICE_MANAGER) TextButton(onClick = { nav.navigate("projects") }) { Text("Manage projects") }
                                    TextButton(onClick = { model.taskAssignee.value = if (role == UserRole.HEAD_OFFICE_MANAGER) "All" else "Self"; nav.navigate("tasks") }) { Text("Assigned tasks") }
                                }
                            Box(Modifier.weight(1f)) {
                            when (role) {
                                UserRole.HEAD_OFFICE_MANAGER -> HeadOfficeDashboard(model, { nav.navigate("detail/$it") })
                                UserRole.SITE_SUPERVISOR -> SupervisorDashboard(model, { nav.navigate("detail/$it") })
                                else -> SiteEngineerDashboard(
                                    model = model,
                                    onCreate = { nav.navigate("create") },
                                    onOpen = { nav.navigate("detail/$it") }
                                )
                            }
                            }
                            }
                        }
                        composable("defects") {
                            MyDefectsScreen(
                                model = model,
                                onCreate = { nav.navigate("create") },
                                onOpen = { nav.navigate("detail/$it") }
                            )
                        }
                        composable("create") {
                            CreateDefectScreen(
                                model = model,
                                id = null,
                                onSaved = { nav.navigate("detail/$it") { popUpTo("create") { inclusive = true } } },
                                onCancel = { nav.popBackStack() }
                            )
                        }
                        composable("edit/{id}") { back ->
                            CreateDefectScreen(
                                model = model,
                                id = back.arguments?.getString("id"),
                                onSaved = { nav.popBackStack() },
                                onCancel = { nav.popBackStack() }
                            )
                        }
                        composable("detail/{id}") { back ->
                            DefectDetailsScreen(
                                model = model,
                                id = back.arguments?.getString("id").orEmpty(),
                                onEdit = { nav.navigate("edit/$it") },
                                onDeleted = { nav.popBackStack() },
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("map") {
                            SiteMapScreen(model) { nav.navigate("detail/$it") }
                        }
                        composable("scan") {
                            CameraPanel(
                                uid = uid!!,
                                scan = true,
                                onCode = { id ->
                                    model.action {
                                        model.repository!!.resolve(id)
                                        nav.navigate("detail/$id")
                                    }
                                },
                                onClose = { nav.popBackStack() }
                            )
                        }
                        composable("profile") {
                            ProfileScreen(model)
                        }
                        composable("projects") { ProjectsScreen(model, { nav.navigate("map") }, { nav.navigate("defects") }, { nav.navigate("tasks") }) }
                        composable("tasks") { AssignedTasksScreen(model) { nav.navigate("detail/$it") } }
                    }
                }
            }
        }
    }
}

@Composable
fun AuthScreen(model: AppViewModel) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    val busy by model.busy.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Image(
            painter = painterResource(R.drawable.ic_buildtrack),
            contentDescription = "BuildTrack Logo",
            modifier = Modifier.size(80.dp)
        )
        Text("BuildTrack", style = MaterialTheme.typography.headlineLarge, color = PrimaryTeal)
        Text("Construction Site Defect Reporting & Management", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text("Building Better Through Quality", style = MaterialTheme.typography.bodySmall, color = ConstructionOrange)

        if (!model.configured) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(
                    "Firebase Setup Reminder\nPlace google-services.json inside the app folder and rebuild. First sign-in requires internet; offline reporting requires a previously authenticated account and cached authorized project.",
                    Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            if (register) "Register New Site Engineer Account" else "Sign In to BuildTrack Site Portal",
            style = MaterialTheme.typography.titleMedium
        )

        if (register) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full Name (Engineer / Inspector)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Corporate or Site Email") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Toggle Password")
                }
            }
        )

        if (register) {
            OutlinedTextField(
                value = confirm,
                onValueChange = { confirm = it },
                label = { Text("Confirm Password") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Surface(color = PrimaryTeal.copy(alpha = 0.08f), shape = MaterialTheme.shapes.small) {
                Text(
                    "Default Role: Site Engineer. Privileged roles (Head Office Manager & Supervisor) are assigned via secure backend credentials.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        error?.let {
            Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall)
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        Button(
            enabled = !busy,
            onClick = { model.authenticate(name, email, password, confirm, register) },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(if (register) "Create Site Engineer Account" else "Sign In to Portal")
        }

        TextButton(enabled = !busy, onClick = { register = !register; model.error.value = null }) {
            Text(if (register) "Already registered? Sign In" else "New Engineer? Register Account")
        }

        if (!register) {
            TextButton(enabled = !busy, onClick = { model.resetPassword(email) }) {
                Text("Forgot Password? Send Reset Link")
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "NIBM HNDSE Mobile Application Development Coursework\nBuildTrack — Sri Lanka Construction QA Prototype",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteEngineerDashboard(
    model: AppViewModel,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit
) {
    val defects by model.defects.collectAsStateWithLifecycle()
    val projects by model.projects.collectAsStateWithLifecycle()
    val profile by model.profile.collectAsStateWithLifecycle()
    val selectedPrj by model.selectedProject.collectAsStateWithLifecycle()

    val filteredDefects = defects.filter {
        selectedPrj == "All" || it.projectId == selectedPrj
    }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = false,
        onRefresh = model::sync
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Hello, ${profile?.fullName ?: "Site Engineer"}", style = MaterialTheme.typography.titleLarge)
                    Text("Site QA & Defect Monitoring", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(color = ConstructionOrange.copy(alpha = 0.12f), shape = MaterialTheme.shapes.small) {
                    Text(
                        UserRole.SITE_ENGINEER.label,
                        color = ConstructionOrange,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Project Selector
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Active Project Filter:", style = MaterialTheme.typography.labelSmall, color = PrimaryTeal)
                    Spacer(Modifier.height(4.dp))
                    var expanded by remember { mutableStateOf(false) }
                    val currentLabel = if (selectedPrj == "All") "All Assigned Construction Sites" else projects.firstOrNull { it.projectId == selectedPrj }?.projectName ?: selectedPrj
                    Box {
                        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(currentLabel, maxLines = 1, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(text = { Text("All Assigned Sites") }, onClick = { model.selectProject("All"); expanded = false })
                            projects.forEach { prj ->
                                DropdownMenuItem(
                                    text = { Text(prj.projectName) },
                                    onClick = { model.selectProject(prj.projectId); expanded = false }
                                )
                            }
                        }
                    }
                }
            }

            // 2x2 Metric Cards
            Text("Defect Metrics", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Total Defects", filteredDefects.size.toString(), PrimaryTeal, Modifier.weight(1f))
                MetricCard("Pending Review", filteredDefects.count { it.status == DefectStatus.PENDING.name }.toString(), WarningAmber, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("In Progress", filteredDefects.count { it.status in listOf(DefectStatus.ASSIGNED.name, DefectStatus.IN_PROGRESS.name) }.toString(), Color(0xFF2563EB), Modifier.weight(1f))
                MetricCard("Resolved / Closed", filteredDefects.count { it.status == DefectStatus.RESOLVED.name }.toString(), SuccessGreen, Modifier.weight(1f))
            }

            // Quick action CTA
            Button(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ConstructionOrange)
            ) {
                Icon(Icons.Default.AddLocationAlt, null)
                Spacer(Modifier.width(8.dp))
                Text("Report New Construction Defect")
            }

            // Recent reported defects
            Text("Recent Site Reports", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
            if (filteredDefects.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.CheckCircle, null, tint = SuccessGreen, modifier = Modifier.size(40.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("No active defects in selected project", style = MaterialTheme.typography.titleMedium)
                        Text("Capture photos and log defects when issues are discovered on site.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                filteredDefects.take(5).forEach { defect ->
                    DefectCard(defect, model) { onOpen(defect.localId) }
                }
            }
        }
    }
}

@Composable
fun HeadOfficeDashboard(
    model: AppViewModel,
    onOpen: (String) -> Unit
) {
    val allDefects by model.defects.collectAsStateWithLifecycle()
    val selected by model.selectedProject.collectAsStateWithLifecycle()
    val defects = allDefects.filter { selected == "All" || it.projectId == selected }
    val projects by model.projects.collectAsStateWithLifecycle()
    var selectedStatus by rememberSaveable { mutableStateOf("All") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AuthorizedProjectSelector(model)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Head Office Manager", style = MaterialTheme.typography.titleLarge)
                Text("Enterprise Construction QA Governance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(color = PrimaryTeal.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
                Text(
                    UserRole.HEAD_OFFICE_MANAGER.label,
                    color = PrimaryTeal,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Summary Metric Grid
        Text("Authorized Project Metrics (${projects.size} Projects)", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("Total Defects", defects.size.toString(), PrimaryTeal, Modifier.weight(1f))
            MetricCard("Pending Assign", defects.count { it.status == DefectStatus.PENDING.name }.toString(), WarningAmber, Modifier.weight(1f))
            MetricCard("Critical", defects.count { it.priority == DefectPriority.CRITICAL.name }.toString(), DangerRed, Modifier.weight(1f))
        }

        WorkflowMetrics(defects)
        Text("${projects.count { it.projectStatus == "ACTIVE" }} active projects / ${projects.size} authorized projects", style = MaterialTheme.typography.titleMedium)
        ManagerQueues(model,defects,onOpen)
        // Category distribution
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Defect Category Distribution", style = MaterialTheme.typography.titleSmall, color = PrimaryTeal)
                DefectCategory.entries.take(6).forEach { cat ->
                    val count = defects.count { it.category == cat.name }
                    if (count > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cat.label, style = MaterialTheme.typography.bodySmall)
                            Text("$count defects", style = MaterialTheme.typography.labelSmall, color = PrimaryTeal)
                        }
                    }
                }
            }
        }

        // Filter chips
        Text("Filter Defect Submissions", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", DefectStatus.PENDING.label, DefectStatus.ASSIGNED.label, DefectStatus.READY_FOR_INSPECTION.label).forEach { s ->
                FilterChip(
                    selected = selectedStatus == s,
                    onClick = { selectedStatus = s },
                    label = { Text(s) }
                )
            }
        }

        val filtered = defects.filter {
            selectedStatus == "All" || DefectStatus.valueOf(it.status).label == selectedStatus
        }

        filtered.forEach { defect ->
            DefectCard(defect, model) { onOpen(defect.localId) }
        }
    }
}

@Composable
fun SupervisorDashboard(
    model: AppViewModel,
    onOpen: (String) -> Unit
) {
    val allDefects by model.defects.collectAsStateWithLifecycle()
    val selected by model.selectedProject.collectAsStateWithLifecycle()
    val defects = allDefects.filter { selected == "All" || it.projectId == selected }
    val readyForInspection = defects.filter { it.status == DefectStatus.READY_FOR_INSPECTION.name }
    val assignedWork = defects.filter { it.status in listOf(DefectStatus.ASSIGNED.name, DefectStatus.IN_PROGRESS.name) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AuthorizedProjectSelector(model)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Site Supervisor Portal", style = MaterialTheme.typography.titleLarge)
                Text("Field Inspection & Remediation Verification", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(color = SuccessGreen.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
                Text(
                    UserRole.SITE_SUPERVISOR.label,
                    color = SuccessGreen,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Supervisor metrics
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard("Ready for Inspection", readyForInspection.size.toString(), Color(0xFF7C3AED), Modifier.weight(1f))
            MetricCard("Active Repairs", assignedWork.size.toString(), Color(0xFF2563EB), Modifier.weight(1f))
        }

        Text("Inspection & Verification Queue", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
        if (readyForInspection.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.TaskAlt, null, tint = SuccessGreen)
                    Spacer(Modifier.height(6.dp))
                    Text("No defects currently awaiting supervisor inspection.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            readyForInspection.forEach { defect ->
                DefectCard(defect, model) { onOpen(defect.localId) }
            }
        }

        Text("Active Remediation in Progress", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
        assignedWork.forEach { defect ->
            DefectCard(defect, model) { onOpen(defect.localId) }
        }
    }
}

@Composable
fun MetricCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyDefectsScreen(
    model: AppViewModel,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit
) {
    val defects by model.defects.collectAsStateWithLifecycle()
    val projects by model.projects.collectAsStateWithLifecycle()
    val role by model.role.collectAsStateWithLifecycle()
    val currentUid by model.uid.collectAsStateWithLifecycle()
    val currentProject by model.selectedProject.collectAsStateWithLifecycle()

    var search by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var selectedStatus by rememberSaveable { mutableStateOf("All") }
    var selectedPriority by rememberSaveable { mutableStateOf("All") }
    var sortNewest by rememberSaveable { mutableStateOf(true) }

    val filtered = defects.filter { defect ->
        val matchesSearch = defect.title.contains(search, ignoreCase = true) ||
                defect.description.contains(search, ignoreCase = true) ||
                defect.building.contains(search, ignoreCase = true) ||
                defect.room.contains(search, ignoreCase = true)
        val matchesCategory = selectedCategory == "All" || DefectCategory.valueOf(defect.category).label == selectedCategory
        val matchesStatus = selectedStatus == "All" || DefectStatus.valueOf(defect.status).label == selectedStatus
        val matchesPriority = selectedPriority == "All" || DefectPriority.valueOf(defect.priority).label == selectedPriority
        val visibleToRole = role != UserRole.SITE_ENGINEER || defect.ownerUserId == currentUid || defect.assignedTo == currentUid
        val matchesProject = currentProject == "All" || defect.projectId == currentProject
        visibleToRole && matchesProject && matchesSearch && matchesCategory && matchesStatus && matchesPriority
    }.let { list ->
        if (sortNewest) list.sortedByDescending { it.createdAt } else list.sortedBy { it.createdAt }
    }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = false,
        onRefresh = model::sync
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (role == UserRole.SITE_ENGINEER) "My Defect Reports" else "All Defect Reports", style = MaterialTheme.typography.headlineSmall)
                Button(onClick = onCreate) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Report Defect")
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search title, building, floor, description") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            AuthorizedProjectSelector(model)
            // Category filter row
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceDropdown("Category", listOf("All") + DefectCategory.entries.map { it.label }, selectedCategory) { selectedCategory = it }
                ChoiceDropdown("Status", listOf("All") + DefectStatus.entries.map { it.label }, selectedStatus) { selectedStatus = it }
                ChoiceDropdown("Priority", listOf("All") + DefectPriority.entries.map { it.label }, selectedPriority) { selectedPriority = it }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${filtered.size} defects matching filters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { sortNewest = !sortNewest }) {
                    Text(if (sortNewest) "Sort: Newest First" else "Sort: Oldest First")
                }
            }

            if (filtered.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.FilterAlt, null, modifier = Modifier.size(36.dp), tint = PrimaryTeal)
                        Spacer(Modifier.height(8.dp))
                        Text("No matching defects found", style = MaterialTheme.typography.titleMedium)
                        Text("Adjust your search query or reset filter options.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                filtered.forEach { defect ->
                    DefectCard(defect, model) { onOpen(defect.localId) }
                }
            }
        }
    }
}

@Composable
fun ChoiceDropdown(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("$label: $selected", maxLines = 1, style = MaterialTheme.typography.labelSmall)
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(text = { Text(opt) }, onClick = { onSelect(opt); expanded = false })
            }
        }
    }
}

@Composable
fun SiteMapScreen(model: AppViewModel, onOpen: (String) -> Unit) {
    val projects by model.projects.collectAsStateWithLifecycle()
    val allDefects by model.defects.collectAsStateWithLifecycle()
    val selected by model.selectedProject.collectAsStateWithLifecycle()
    val defects = allDefects.filter { selected == "All" || it.projectId == selected }
    val online by model.online.collectAsStateWithLifecycle()
    var userPin by remember { mutableStateOf<com.google.android.gms.maps.model.LatLng?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AuthorizedProjectSelector(model)
        Text("Construction Site & Defect Map", style = MaterialTheme.typography.headlineSmall)
        Text("GPS markers identify the construction site boundaries. Exact defect rooms and floors are detailed inside each report.", style = MaterialTheme.typography.bodySmall)

        LocationButton { lat, lng ->
            userPin = com.google.android.gms.maps.model.LatLng(lat, lng)
        }

        SiteMap(
            defects = defects,
            online = online,
            onOpen = onOpen,
            selected = userPin,
            modifier = Modifier.height(460.dp),
            projects = projects.filter { selected == "All" || it.projectId == selected },
            onProject = model::selectProject
        )

        Text("${defects.size} registered defects on active sites. Color represents severity (Green=Low, Yellow=Medium, Orange=High, Red=Critical).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Defects at shared site coordinates", style = MaterialTheme.typography.titleMedium)
        defects.forEach { defect -> DefectCard(defect, model) { onOpen(defect.localId) } }
    }
}

@Composable
fun ProfileScreen(model: AppViewModel) {
    val profile by model.profile.collectAsStateWithLifecycle()
    val defects by model.defects.collectAsStateWithLifecycle()
    val role by model.role.collectAsStateWithLifecycle()
    val theme by model.theme.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var name by rememberSaveable(profile?.fullName) { mutableStateOf(profile?.fullName.orEmpty()) }
    var showLogout by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("User Profile & Engineering Role", style = MaterialTheme.typography.headlineSmall)
        ProjectsScreenLink(model)
        TextButton(onClick = { model.resetPassword(profile?.email.orEmpty()) }) { Text("Send password reset email") }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(profile?.email.orEmpty(), style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Inspector / Engineer Name") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = !busy,
                    onClick = {
                        model.action {
                            model.repository!!.updateProfile(name)
                            model.events.emit("Profile name updated.")
                        }
                    }
                ) {
                    Text("Save Name Changes")
                }
            }
        }

        OutboxPanel(model)
        // Active Role Card
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Assigned Role: ${role.label}", style = MaterialTheme.typography.titleMedium, color = ConstructionOrange)
                Text(role.description, style = MaterialTheme.typography.bodySmall)

                Text("Roles are assigned by your trusted project administrator.")
            }
        }

        // Appearance Theme
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Application Theme", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("System", "Light", "Dark").forEach { t ->
                        FilterChip(
                            selected = theme == t,
                            onClick = { model.setTheme(t) },
                            label = { Text(t) }
                        )
                    }
                }
            }
        }

        // System Settings
        OutlinedButton(
            onClick = {
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${context.packageName}")
                    )
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Settings, null)
            Spacer(Modifier.width(8.dp))
            Text("Android System Permissions")
        }

        // Logout
        Button(
            onClick = { showLogout = true },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
        ) {
            Icon(Icons.Default.ExitToApp, null)
            Spacer(Modifier.width(8.dp))
            Text("Sign Out of Session")
        }

        Text(
            "Account isolation active. Each user operates on an independent Room SQLite database. Unsynced drafts remain preserved.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("Sign Out?") },
            text = { Text("Local unsynced reports remain securely in your account's offline database.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogout = false
                    model.logout()
                }) {
                    Text("Sign Out", color = DangerRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogout = false }) { Text("Cancel") }
            }
        )
    }
}


