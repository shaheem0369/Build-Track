package com.shaheem.buildtrack.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.google.android.gms.maps.model.LatLng
import com.shaheem.buildtrack.data.local.DefectEntity
import com.shaheem.buildtrack.data.local.DefectStatusHistoryEntity
import com.shaheem.buildtrack.data.local.ProjectEntity
import com.shaheem.buildtrack.data.remote.WeatherRepository
import com.shaheem.buildtrack.data.remote.WeatherResult
import com.shaheem.buildtrack.data.remote.weatherDescription
import com.shaheem.buildtrack.domain.*
import com.shaheem.buildtrack.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date
import java.util.UUID

fun displayDate(time: Long): String {
    if (time <= 0) return "Not set"
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))
}

@Composable
fun DefectPhoto(
    defect: DefectEntity,
    model: AppViewModel,
    isRepair: Boolean = false,
    modifier: Modifier = Modifier.height(180.dp)
) {
    val online by model.online.collectAsStateWithLifecycle()
    var retryPhoto by remember(defect.localId, isRepair) { mutableIntStateOf(0) }
    var photoError by remember(defect.localId, isRepair) { mutableStateOf<String?>(null) }
    val photo by produceState<File?>(null, defect.localId, defect.imageRemoteUrl, defect.imageLocalPath, defect.repairLocalPath, defect.repairRemoteUrl, isRepair, online, retryPhoto, defect.evidenceStatus) {
        photoError = null
        value = try {
            model.repository?.photo(defect, isRepairPhoto = isRepair)
        } catch (e: CancellationException) {
            throw e
        } catch (e: com.shaheem.buildtrack.data.remote.EvidenceException) {
            photoError = e.message
            null
        } catch (_: Exception) {
            photoError = "Photograph unavailable. Check connection and project access."
            null
        }
    }

    if (photo == null) {
        Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(if (isRepair) Icons.Default.CheckCircle else Icons.Default.PhotoCamera, null, tint = MutedCaption)
                Spacer(Modifier.height(4.dp))
                Text(
                    photoError ?: if (isRepair) "Repair photograph is pending or downloading" else "Evidence photograph unavailable offline or downloading",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if ((if (isRepair) defect.repairRemoteUrl else defect.imageRemoteUrl).isNotBlank()) {
                    TextButton(onClick = { retryPhoto++ }) { Text("Retry photograph") }
                }
            }
        }
    } else {
        var expanded by remember { mutableStateOf(false) }
        AsyncImage(
            model = photo,
            contentDescription = if (isRepair) "Repair photograph of ${defect.title}" else "Evidence of ${defect.title}",
            modifier = modifier.fillMaxWidth().clickable { expanded = true },
            contentScale = ContentScale.Crop
        )
        if (expanded) Dialog(onDismissRequest = { expanded = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            var scale by remember { mutableFloatStateOf(1f) }
            Surface(Modifier.fillMaxSize()) { Column {
                TextButton(onClick = { expanded = false }) { Text("Close photo • pinch to zoom") }
                AsyncImage(photo, "Full evidence photograph", Modifier.fillMaxWidth().weight(1f).pointerInput(Unit) {
                    detectTransformGestures { _, _, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 5f) }
                }.graphicsLayer(scaleX = scale, scaleY = scale), contentScale = ContentScale.Fit)
            } }
        }
    }
}

@Composable
fun PriorityBadge(priority: String) {
    val (color, label) = when (priority) {
        DefectPriority.CRITICAL.name -> DangerRed to "Critical Priority"
        DefectPriority.HIGH.name -> ConstructionOrange to "High Priority"
        DefectPriority.MEDIUM.name -> WarningAmber to "Medium Priority"
        else -> SuccessGreen to "Low Priority"
    }
    Surface(
        color = color.copy(alpha = 0.15f),
        shape = MaterialTheme.shapes.small
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(color, MaterialTheme.shapes.small))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = color)
        }
    }
}

@Composable
fun StatusBadge(status: String) {
    val (color, label) = when (status) {
        DefectStatus.PENDING.name -> WarningAmber to "Pending Review"
        DefectStatus.ASSIGNED.name -> PrimaryTeal to "Assigned"
        DefectStatus.IN_PROGRESS.name -> Color(0xFF2563EB) to "In Progress"
        DefectStatus.READY_FOR_INSPECTION.name -> Color(0xFF7C3AED) to "Ready for Inspection"
        DefectStatus.RESOLVED.name -> SuccessGreen to "Resolved / Closed"
        DefectStatus.REJECTED.name -> DangerRed to "Rejected"
        else -> MutedCaption to status
    }
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun DefectCard(
    defect: DefectEntity,

    model: AppViewModel,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(96.dp)) {
                DefectPhoto(defect, model, modifier = Modifier.height(108.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PriorityBadge(defect.priority)
                    StatusBadge(defect.status)
                }
                Text(defect.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text(
                    "${defect.projectName.ifBlank { defect.projectId }} • ${defect.building} ${defect.floor}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PrimaryTeal
                )
                Text(
                    DefectCategory.valueOf(defect.category).label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(displayDate(defect.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "Metadata: ${SyncStatus.valueOf(defect.metadataSyncStatus).label} • Photo: ${evidenceStatusLabel(defect.evidenceStatus)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (defect.syncStatus == SyncStatus.FAILED.name) DangerRed else PrimaryTeal
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateDefectScreen(
    model: AppViewModel,
    id: String? = null,
    onSaved: (String) -> Unit,
    onCancel: () -> Unit
) {
    val defects by model.defects.collectAsStateWithLifecycle()
    val projects by model.projects.collectAsStateWithLifecycle()
    val existing = defects.firstOrNull { it.localId == id }

    var step by rememberSaveable { mutableIntStateOf(1) }

    // Step 1: Details
    var title by rememberSaveable(id) { mutableStateOf(existing?.title.orEmpty()) }
    var description by rememberSaveable(id) { mutableStateOf(existing?.description.orEmpty()) }
    var selectedProjectId by rememberSaveable(id) {
        mutableStateOf(existing?.projectId ?: model.selectedProject.value.takeIf { it != "All" } ?: projects.firstOrNull()?.projectId.orEmpty())
    }
    var category by rememberSaveable(id) { mutableStateOf(existing?.category ?: DefectCategory.STRUCTURAL.name) }
    var priority by rememberSaveable(id) { mutableStateOf(existing?.priority ?: DefectPriority.HIGH.name) }

    // Step 2: Photos
    var image by rememberSaveable(id) { mutableStateOf(existing?.imageLocalPath.orEmpty()) }
    var showCamera by rememberSaveable { mutableStateOf(false) }

    // Step 3: Location
    var building by rememberSaveable(id) { mutableStateOf(existing?.building.orEmpty()) }
    var floor by rememberSaveable(id) { mutableStateOf(existing?.floor.orEmpty()) }
    var room by rememberSaveable(id) { mutableStateOf(existing?.room.orEmpty()) }
    var latitude by rememberSaveable(id) {
        mutableStateOf(existing?.latitude?.toString() ?: projects.firstOrNull { it.projectId == selectedProjectId }?.latitude?.toString().orEmpty())
    }
    var longitude by rememberSaveable(id) {
        mutableStateOf(existing?.longitude?.toString() ?: projects.firstOrNull { it.projectId == selectedProjectId }?.longitude?.toString().orEmpty())
    }
    var confirmedLocation by rememberSaveable(id) { mutableStateOf(existing != null) }

    var validationError by remember { mutableStateOf<String?>(null) }
    val busy by model.busy.collectAsStateWithLifecycle()
    val online by model.online.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(existing?.localId) {
        if (existing != null && image.isBlank()) {
            try { image = model.repository?.photo(existing)?.absolutePath.orEmpty() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { validationError = "Download the original photo while online or retake it." }
        }
    }

    // Gallery Picker launcher
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            model.action { image = com.shaheem.buildtrack.data.repository.EvidenceFiles.import(context, model.uid.value!!, uri) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == null) "Report Construction Defect" else "Edit Defect Report") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 3-Step Indicator
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepTab("1. Details", active = step == 1, complete = step > 1) { step = 1 }
                StepTab("2. Photos", active = step == 2, complete = step > 2) { if (title.trim().length in 5..100 && description.trim().length in 15..2000 && selectedProjectId.isNotBlank()) step = 2 }
                StepTab("3. Location", active = step == 3, complete = false) { if (image.isNotBlank() && selectedProjectId.isNotBlank()) step = 3 }
            }
            HorizontalDivider()
            if (projects.isEmpty()) Text("No authorized projects. Ask your administrator for project access and connect to refresh.")
            validationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            when (step) {
                1 -> {
                    // Step 1: Defect Information
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Step 1: Defect Classification", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)

                        // Project Selector
                        Text("Construction Project", style = MaterialTheme.typography.labelMedium)
                        ProjectDropdown(
                            projects = projects,
                            selectedId = selectedProjectId,
                            onSelect = {
                                if (id != null) return@ProjectDropdown
                                selectedProjectId = it
                                confirmedLocation = false
                                val prj = projects.firstOrNull { p -> p.projectId == it }
                                if (prj != null) {
                                    latitude = prj.latitude.toString()
                                    longitude = prj.longitude.toString()
                                }
                            }
                        )

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Defect Title") },
                            placeholder = { Text("e.g. Deep Shear Crack in Concrete Column") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Detailed Defect Description") },
                            placeholder = { Text("State observations, suspected cause, and immediate structural concerns...") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3
                        )

                        // Category Dropdown
                        Text("Defect Category", style = MaterialTheme.typography.labelMedium)
                        CategoryDropdown(selectedCategory = category, onSelect = { category = it })

                        // Priority Selector
                        Text("Priority / Severity Level", style = MaterialTheme.typography.labelMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DefectPriority.entries.forEach { p ->
                                FilterChip(
                                    selected = priority == p.name,
                                    onClick = { priority = p.name },
                                    label = { Text(p.label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (projects.none { it.projectId == selectedProjectId }) {
                                validationError = "Select an authorized project."
                            } else if (title.trim().length !in 5..100) {
                                validationError = "Title must be 5–100 characters."
                            } else if (description.trim().length !in 15..2000) {
                                validationError = "Description must be 15–2000 characters."
                            } else {
                                validationError = null
                                step = 2
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Next: Photographic Evidence →")
                    }
                }

                2 -> {
                    // Step 2: Photographic Evidence
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Step 2: Photographic Evidence (Before Repair)", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
                        Text("Capture high-resolution evidence using CameraX or select an image from device storage.", style = MaterialTheme.typography.bodySmall)

                        if (image.isNotBlank() && File(image).exists()) {
                            AsyncImage(
                                model = File(image),
                                contentDescription = "Defect photo preview",
                                modifier = Modifier.fillMaxWidth().height(240.dp),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth().height(200.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(
                                    Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.AddAPhoto, null, modifier = Modifier.size(48.dp), tint = PrimaryTeal)
                                    Spacer(Modifier.height(8.dp))
                                    Text("No evidence photograph captured yet", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showCamera = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CameraAlt, null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (image.isBlank()) "CameraX" else "Retake")
                            }

                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Gallery")
                            }

                            if (image.isNotBlank()) {
                                IconButton(onClick = { image = "" }) {
                                    Icon(Icons.Default.Delete, "Remove Photo", tint = DangerRed)
                                }
                            }
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step = 1 }, modifier = Modifier.weight(1f)) {
                            Text("← Back")
                        }
                        Button(
                            onClick = {
                                if (image.isBlank() || !File(image).exists()) {
                                    validationError = "Defect evidence photograph is mandatory."
                                } else {
                                    validationError = null
                                    step = 3
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Next: Site Location →")
                        }
                    }
                }

                3 -> {
                    // Step 3: Location & Weather
                    val lat = latitude.toDoubleOrNull()
                    val lng = longitude.toDoubleOrNull()
                    val validCoords = lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0

                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Step 3: Defect Location inside Site", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = building,
                                onValueChange = { building = it },
                                label = { Text("Building / Block") },
                                placeholder = { Text("e.g. Tower A") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = floor,
                                onValueChange = { floor = it },
                                label = { Text("Floor") },
                                placeholder = { Text("e.g. Floor 3") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }

                        OutlinedTextField(
                            value = room,
                            onValueChange = { room = it },
                            label = { Text("Room / Inspection Area") },
                            placeholder = { Text("e.g. East Stairwell Landing") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        LocationButton { a, b ->
                            latitude = a.toString()
                            longitude = b.toString()
                            confirmedLocation = false
                        }
                        Text("Site-level coordinates. Building, floor and room identify the indoor defect.")
                        OutlinedTextField(latitude, { latitude = it; confirmedLocation = false }, label = { Text("Latitude (manual or GPS)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(longitude, { longitude = it; confirmedLocation = false }, label = { Text("Longitude (manual or GPS)") }, modifier = Modifier.fillMaxWidth())

                        if (validCoords) {
                            SiteMap(
                                defects = emptyList(),
                                online = online,
                                onOpen = {},
                                selected = LatLng(lat!!, lng!!),
                                onSelect = {
                                    latitude = it.latitude.toString()
                                    longitude = it.longitude.toString()
                                    confirmedLocation = false
                                },
                                modifier = Modifier.height(180.dp)
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = confirmedLocation, onCheckedChange = { confirmedLocation = it })
                                Text("I confirm this construction site location pin", style = MaterialTheme.typography.bodySmall)
                            }

                            WeatherCard(model, lat, lng)
                        }
                    }

                    validationError?.let {
                        Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall)
                    }

                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step = 2 }, modifier = Modifier.weight(1f)) {
                            Text("← Back")
                        }
                        Button(
                            enabled = !busy,
                            onClick = {
                                val err = if (!confirmedLocation) {
                                    "Please confirm the site location pin before submitting."
                                } else {
                                    Validation.defect(title, description, selectedProjectId, building, floor, room, lat, lng, image.isNotBlank())
                                }
                                if (err != null) {
                                    validationError = err
                                } else {
                                    validationError = null
                                    model.action {
                                        val savedId = model.repository!!.saveDefect(
                                            title = title,
                                            description = description,
                                            projectId = selectedProjectId,
                                            category = DefectCategory.valueOf(category),
                                            priority = DefectPriority.valueOf(priority),
                                            building = building,
                                            floor = floor,
                                            room = room,
                                            image = image,
                                            lat = lat,
                                            lng = lng,
                                            id = id
                                        )
                                        onSaved(savedId)
                                        model.events.emit("Defect saved locally in Room. Cloud sync queued.")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1.5f).height(50.dp)
                        ) {
                            Text("Submit Defect Report")
                        }
                    }
                }
            }
        }
    }

    if (showCamera) {
        Dialog(
            onDismissRequest = { showCamera = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize()) {
                CameraPanel(
                    uid = model.uid.value ?: "offline-engineer",
                    scan = false,
                    onPhoto = {
                        image = it
                        showCamera = false
                    },
                    onClose = { showCamera = false }
                )
            }
        }
    }
}

@Composable
fun StepTab(title: String, active: Boolean, complete: Boolean, onClick: () -> Unit) {
    Surface(
        color = when {
            active -> PrimaryTeal.copy(alpha = 0.15f)
            complete -> SuccessGreen.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) PrimaryTeal else if (complete) SuccessGreen else MutedCaption,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun ProjectDropdown(
    projects: List<ProjectEntity>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val current = projects.firstOrNull { it.projectId == selectedId }?.projectName ?: selectedId
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(current, maxLines = 1, modifier = Modifier.weight(1f))
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            projects.forEach { p ->
                DropdownMenuItem(
                    text = { Text("${p.projectName} (${p.projectId})") },
                    onClick = {
                        onSelect(p.projectId)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun CategoryDropdown(selectedCategory: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val label = DefectCategory.valueOf(selectedCategory).label
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, maxLines = 1, modifier = Modifier.weight(1f))
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DefectCategory.entries.forEach { cat ->
                DropdownMenuItem(
                    text = { Text(cat.label) },
                    onClick = {
                        onSelect(cat.name)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun WeatherCard(model: AppViewModel, lat: Double, lng: Double) {
    var retry by remember { mutableIntStateOf(0) }
    val result by produceState<WeatherResult?>(null, lat, lng, retry) {
        value = null
        kotlinx.coroutines.delay(400)
        value = model.repository?.let { WeatherRepository(it.db.cache()).fetch(lat, lng) }
    }

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Site Weather & Environmental Advisory", style = MaterialTheme.typography.titleSmall, color = PrimaryTeal)
                TextButton(onClick = { retry++ }) { Text("Refresh", style = MaterialTheme.typography.labelSmall) }
            }
            if (result == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            result?.let { w ->
                w.data?.let {
                    Text(
                        "${it.temperature} °C • Humidity ${it.humidity}% • Precipitation ${it.precipitation} mm • ${weatherDescription(it.weatherCode)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (w.advisory.isNotBlank()) {
                    Surface(color = ConstructionOrange.copy(alpha = 0.12f), shape = MaterialTheme.shapes.small) {
                        Text(
                            "Advisory: ${w.advisory}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ConstructionOrange,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (w.message.isNotBlank()) {
                    Text(w.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DefectDetailsScreen(
    model: AppViewModel,
    id: String,
    onEdit: (String) -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit
) {
    val defects by model.defects.collectAsStateWithLifecycle()
    val defect = defects.firstOrNull { it.localId == id }
    val role by model.role.collectAsStateWithLifecycle()
    val currentUid by model.uid.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val online by model.online.collectAsStateWithLifecycle()

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAssignDialog by remember { mutableStateOf(false) }
    var showRepairEvidenceDialog by remember { mutableStateOf(false) }
    var showSupervisorVerifyDialog by remember { mutableStateOf(false) }
    var showDeadline by remember { mutableStateOf(false) }

    val historyFlow = remember(id) { model.repository?.db?.defects()?.history(id) ?: flowOf(emptyList()) }
    val history by historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val evidenceFlow = remember(id) { model.repository?.db?.defects()?.photos(id) ?: flowOf(emptyList()) }
    val evidence by evidenceFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(id) {
        try { model.repository?.loadHistory(id) } catch (_: Exception) { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Defect Record #${id.take(8)}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (defect == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Defect not found or has been deleted.")
            }
            return@Scaffold
        }

        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with priority & status
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                PriorityBadge(defect.priority)
                StatusBadge(defect.status)
            }

            Text(defect.title, style = MaterialTheme.typography.headlineSmall)

            // Before Photo Evidence
            Text("Initial Defect Evidence (Before Repair)", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
            DefectPhoto(defect, model, isRepair = false, modifier = Modifier.height(240.dp))

            // After Photo if exists
            if (defect.repairLocalPath.isNotBlank() || defect.repairRemoteUrl.isNotBlank()) {
                Text("Corrective Repair Evidence (After Repair)", style = MaterialTheme.typography.titleMedium, color = SuccessGreen)
                DefectPhoto(defect, model, isRepair = true, modifier = Modifier.height(240.dp))
            }
            evidence.filter { it.photoType == PhotoType.AFTER.name && it.remoteStoragePath.isNotBlank() && it.remoteStoragePath != defect.repairRemoteUrl }.forEach { past ->
                Text("Earlier repair submission • ${displayDate(past.createdAt)}")
                DefectPhoto(defect.copy(repairRemoteUrl=past.remoteStoragePath,repairLocalPath=""),model,isRepair=true,modifier=Modifier.height(200.dp))
            }

            // Description Card
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Description", style = MaterialTheme.typography.labelMedium, color = PrimaryTeal)
                    Text(defect.description, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Location details
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Location Hierarchy", style = MaterialTheme.typography.labelMedium, color = PrimaryTeal)
                    Text("Project: ${defect.projectName.ifBlank { defect.projectId }}", style = MaterialTheme.typography.bodyMedium)
                    Text("Building / Block: ${defect.building}", style = MaterialTheme.typography.bodyMedium)
                    Text("Floor: ${defect.floor} • Room / Zone: ${defect.room}", style = MaterialTheme.typography.bodyMedium)
                    Text("GPS Coordinates: ${defect.latitude}, ${defect.longitude}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Map
            SiteMap(
                defects = listOf(defect),
                online = online,
                onOpen = {},
                selected = LatLng(defect.latitude, defect.longitude),
                modifier = Modifier.height(220.dp)
            )

            // Weather Card
            WeatherCard(model, defect.latitude, defect.longitude)

            // Metadata card
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Report Metadata", style = MaterialTheme.typography.labelMedium, color = PrimaryTeal)
                    Text("Reported by: ${defect.ownerName.ifBlank { defect.ownerUserId }}", style = MaterialTheme.typography.bodySmall)
                    Text("Logged: ${displayDate(defect.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    if (defect.assignedToName.isNotBlank()) {
                        Text("Assigned to: ${defect.assignedToName}", style = MaterialTheme.typography.bodySmall, color = PrimaryTeal)
                    }
                    if (defect.deadline > 0) {
                        Text("Repair Deadline: ${displayDate(defect.deadline)}", style = MaterialTheme.typography.bodySmall, color = ConstructionOrange)
                        DeadlineIndicator(defect.deadline,defect.status)
                    }
                    Text("Assignment date: ${displayDate(defect.assignedAt)}")
                    if (defect.repairDescription.isNotBlank()) Text("Repair description: ${defect.repairDescription}")
                    if (defect.repairSubmittedAt > 0) Text("Submitted by ${defect.repairSubmittedBy} at ${displayDate(defect.repairSubmittedAt)}")
                    if (defect.verifiedAt > 0) Text("Verified by ${defect.verifiedBy} at ${displayDate(defect.verifiedAt)}")
                    if (defect.lastInspectionNote.isNotBlank()) Text("Inspection / rework instructions: ${defect.lastInspectionNote}")
                    if (defect.managerNote.isNotBlank()) {
                        Text("Manager Note: ${defect.managerNote}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(com.shaheem.buildtrack.domain.synchronizationLabel(defect.syncStatus, defect.metadataSyncStatus, defect.evidenceStatus))
                    Text("Metadata: ${SyncStatus.valueOf(defect.metadataSyncStatus).label}\nPhoto: ${evidenceStatusLabel(defect.evidenceStatus)}", style = MaterialTheme.typography.bodySmall)
                    if (defect.syncError.isNotBlank()) Text(defect.syncError, style = MaterialTheme.typography.bodySmall)
                    if (defect.ownerUserId == currentUid && defect.imageLocalPath.isNotBlank() && defect.evidenceStatus != "UPLOADED") {
                        OutlinedButton(enabled = !busy, onClick = { model.retryDefect(defect.localId) }) { Text("Retry photograph sync") }
                    }
                    if (defect.pendingAction == "REPAIR" && defect.syncStatus != SyncStatus.SYNCED.name) Text("Pending repair submission: ${defect.actionNote}\nYour after-repair photograph is saved on this device. Photo upload is pending. Inspectors should wait for the photograph to become available.")
                }
            }

            // QR Code Section
            Text("Physical Inspection QR Reference", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
            Text("Attach this QR code to the on-site physical location for quick field inspection scanning.", style = MaterialTheme.typography.bodySmall)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QrImage(defect.localId)
            }

            // Status Timeline
            Text("Defect Lifecycle History", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
            history.forEach { h ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(h.newStatus, style = MaterialTheme.typography.labelMedium, color = PrimaryTeal)
                            Text(displayDate(h.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (h.updatedByName.isNotBlank()) {
                            Text("Updated by: ${h.updatedByName}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (h.comment.isNotBlank()) {
                            Text(h.comment, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            // Action Buttons by Role
            HorizontalDivider()
            Text(if (defect.status == "READY_FOR_INSPECTION") "Repair Inspection" else "Repair task actions (${role.label})", style = MaterialTheme.typography.titleMedium, color = PrimaryTeal)
            if (role == UserRole.SITE_SUPERVISOR && defect.status == "READY_FOR_INSPECTION" && !Workflow.canInspect(role,currentUid.orEmpty(),defect.repairSubmittedBy)) Text("A different authorized supervisor must inspect this repair. You cannot approve your own work.")

            // Site Engineer edit/delete if pending
            if (defect.ownerUserId == currentUid && defect.status == DefectStatus.PENDING.name) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onEdit(defect.localId) }, modifier = Modifier.weight(1f)) {
                        Text("Edit Defect")
                    }
                    OutlinedButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.weight(1f)) {
                        Text("Delete Defect", color = DangerRed)
                    }
                }
            }

            // Upload Repair Evidence (Engineer or Supervisor)
            if (defect.status == DefectStatus.ASSIGNED.name && Workflow.canRepair(role, currentUid.orEmpty(), defect.assignedTo)) {
                Button(enabled = !busy, onClick = { model.action { model.repository!!.startRepair(id); model.events.emit("Repair started on Firebase.") } }) { Text("Start repair") }
            }
            if (defect.status == DefectStatus.IN_PROGRESS.name && Workflow.canRepair(role, currentUid.orEmpty(), defect.assignedTo)) {
                var progress by rememberSaveable(id) { mutableStateOf("") }
                OutlinedTextField(progress,{progress=it},label={Text("Repair progress notes")},modifier=Modifier.fillMaxWidth())
                OutlinedButton(enabled=!busy && progress.trim().length in 5..1000,onClick={model.action { model.repository!!.updateRepairProgress(id,progress); progress=""; model.events.emit("Progress recorded in Firebase history.") }}) { Text("Record repair progress online") }
                Button(
                    onClick = { showRepairEvidenceDialog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ConstructionOrange)
                ) {
                    Icon(Icons.Default.UploadFile, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Submit Completed Work")
                }
            }

            // Head Office Manager actions
            if (role == UserRole.HEAD_OFFICE_MANAGER && defect.remoteId != null && defect.status in listOf("PENDING", "ASSIGNED", "IN_PROGRESS", "READY_FOR_INSPECTION")) {
                Button(
                    onClick = { showAssignDialog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.PersonAdd, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Assign Defect & Set Deadline")
                }
                if (defect.status != "PENDING") OutlinedButton(onClick = { showDeadline = true }) { Text("Adjust task deadline") }
                if (defect.status in listOf("PENDING","ASSIGNED")) {
                var reason by rememberSaveable(id) { mutableStateOf("") }
                OutlinedTextField(reason, { reason = it }, label = { Text("Reason to reject this defect") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(enabled = !busy && reason.trim().length in 5..1000, onClick = { model.action { model.repository!!.updateStatusByManager(id, DefectStatus.REJECTED, reason); model.events.emit("Defect rejected with recorded reason.") } }) { Text("Reject defect") }
                }
            }

            // Site Supervisor inspection review
            if (role == UserRole.SITE_SUPERVISOR) {
                if (defect.status == DefectStatus.READY_FOR_INSPECTION.name && Workflow.canInspect(role,currentUid.orEmpty(),defect.repairSubmittedBy)) {
                    Button(
                        onClick = { showSupervisorVerifyDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                    ) {
                        Icon(Icons.Default.Verified, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Supervisor Verification & Closure")
                    }
                }
            }
        }
    }
    if (showDeadline && defect != null) DeadlineAdjustmentDialog(model,id,defect.deadline) { showDeadline = false }

    // Delete Confirmation Dialog
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Defect Report?") },
            text = { Text("This will remove the defect locally and queue tombstone deletion on cloud synchronization.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    model.action {
                        model.repository!!.deleteDefect(id)
                        onDeleted()
                        model.events.emit("Defect deleted locally.")
                    }
                }) {
                    Text("Delete", color = DangerRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // Assign Dialog (Head Office Manager)
    if (showAssignDialog) {
        AssignDefectDialog(
            model = model,
            defectId = id,
            currentAssignee = defect?.assignedToName.orEmpty(),
            onDismiss = { showAssignDialog = false },
            onAssign = { memberUid, name, deadline, note, assignmentPriority ->
                model.action {
                    model.repository!!.assignDefect(
                        defectId = id,
                        assignedToUid = memberUid,
                        assignedToName = name,
                        deadline = deadline,
                        managerNote = note, priority = assignmentPriority
                    )
                    showAssignDialog = false
                    model.events.emit("Defect assigned to $name.")
                }
            }
        )
    }

    // Repair Evidence Dialog
    if (showRepairEvidenceDialog) {
        UploadRepairDialog(
            defectId = id,
            model = model,
            onDismiss = { showRepairEvidenceDialog = false },
            onSubmit = { path, comment ->
                model.action {
                    model.repository!!.uploadRepairEvidence(id, path, comment)
                    showRepairEvidenceDialog = false
                    model.events.emit("Repair evidence saved locally. Inspection is requested only after successful synchronization.")
                }
            }
        )
    }

    // Supervisor Inspection Dialog
    if (showSupervisorVerifyDialog) {
        SupervisorVerifyDialog(
            onDismiss = { showSupervisorVerifyDialog = false },
            onVerify = { approve, comment ->
                model.action {
                    model.repository!!.supervisorVerify(id, approve, comment)
                    showSupervisorVerifyDialog = false
                    val msg = if (approve) "Defect approved and marked Resolved." else "Rework requested from site team."
                    model.events.emit(msg)
                }
            }
        )
    }
}

@Composable
fun UploadRepairDialog(
    defectId: String,
    model: AppViewModel,
    onDismiss: () -> Unit,
    onSubmit: (path: String, comment: String) -> Unit
) {
    var repairPhotoPath by rememberSaveable { mutableStateOf("") }
    var comment by rememberSaveable { mutableStateOf("") }
    var showCamera by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            model.action { repairPhotoPath = com.shaheem.buildtrack.data.repository.EvidenceFiles.import(context, model.uid.value!!, uri) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Upload Repair Evidence (After Repair)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Provide photographic proof that the defect was remediated.")

                if (repairPhotoPath.isNotBlank() && File(repairPhotoPath).exists()) {
                    AsyncImage(
                        model = File(repairPhotoPath),
                        contentDescription = "Repair proof",
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        contentScale = ContentScale.Crop
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showCamera = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CameraAlt, null)
                        Spacer(Modifier.width(4.dp))
                        Text("CameraX")
                    }
                    OutlinedButton(
                        onClick = { galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Gallery")
                    }
                }

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Remediation Notes") },
                    placeholder = { Text("Detail the repair materials and testing done...") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )

                error?.let { Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (repairPhotoPath.isBlank()) {
                    error = "A photograph of the completed repair is required."
                } else if (comment.trim().length !in 5..1000) {
                    error = "Provide a repair description (5–1000 characters)."
                } else {
                    onSubmit(repairPhotoPath, comment)
                }
            }) {
                Text("Submit for Inspection")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showCamera) {
        Dialog(
            onDismissRequest = { showCamera = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(Modifier.fillMaxSize()) {
                CameraPanel(
                    uid = model.uid.value ?: "repair-eng",
                    scan = false,
                    onPhoto = {
                        repairPhotoPath = it
                        showCamera = false
                    },
                    onClose = { showCamera = false }
                )
            }
        }
    }
}

@Composable
fun SupervisorVerifyDialog(
    onDismiss: () -> Unit,
    onVerify: (approve: Boolean, comment: String) -> Unit
) {
    var approve by remember { mutableStateOf(true) }
    var comment by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Site Supervisor Inspection") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Inspect the completed repair against the original defect evidence.")

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = approve, onClick = {
                        approve = true
                        comment = ""
                    })
                    Text("Approve & Mark Resolved", color = SuccessGreen, style = MaterialTheme.typography.bodyMedium)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = !approve, onClick = {
                        approve = false
                        comment = ""
                    })
                    Text("Request Rework (Reject Repair)", color = DangerRed, style = MaterialTheme.typography.bodyMedium)
                }

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Supervisor Inspection Comment") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onVerify(approve, comment) },
                colors = ButtonDefaults.buttonColors(containerColor = if (approve) SuccessGreen else DangerRed)
            ) {
                Text(if (approve) "Verify & Close Defect" else "Reject & Request Rework")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}



