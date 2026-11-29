package com.shaheem.buildtrack.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.maps.android.compose.*
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.shaheem.buildtrack.BuildConfig
import com.shaheem.buildtrack.data.local.DefectEntity
import com.shaheem.buildtrack.domain.DefectCategory
import com.shaheem.buildtrack.domain.DefectPriority
import com.shaheem.buildtrack.domain.DefectQr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

@Composable
fun PermissionGate(permissions: Array<String>, reason: String, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(permissions.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED })
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.any { it }
        asked = true
    }

    if (granted) {
        content()
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(reason, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { launcher.launch(permissions) }) {
                Text("Grant Required Permission")
            }
            if (asked) {
                Text("Permission was not granted. You can enable it in Android system settings.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }) {
                    Text("Open App Settings")
                }
                TextButton(onClick = {
                    granted = permissions.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
                }) {
                    Text("Re-check Permission")
                }
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun CameraPanel(
    uid: String,
    scan: Boolean,
    onPhoto: (String) -> Unit = {},
    onCode: (String) -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val cameraScope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (scan) "Scan Defect Reference QR Code" else "Capture Defect Evidence Photo",
            style = MaterialTheme.typography.headlineSmall
        )
        TextButton(onClick = onClose) { Text("Back / Close Camera") }

        PermissionGate(
            arrayOf(Manifest.permission.CAMERA),
            "Camera access is required to ${if (scan) "scan physical defect QR tags" else "capture on-site defect photographs"}. No background recording occurs."
        ) {
            val preview = remember { PreviewView(context) }
            val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
            val executor = remember { Executors.newSingleThreadExecutor() }
            val scanner = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()) }
            val currentCode by rememberUpdatedState(onCode)
            var consumed by remember { mutableStateOf(false) }

            DisposableEffect(owner, scan) {
                val future = ProcessCameraProvider.getInstance(context)
                var provider: ProcessCameraProvider? = null
                var disposed = false
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                val previewUseCase = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }

                future.addListener({
                    if (!disposed) {
                        try {
                            provider = future.get()
                            if (scan) {
                                analysis.setAnalyzer(executor) { frame ->
                                    val media = frame.image
                                    if (media == null) {
                                        frame.close()
                                    } else {
                                        scanner.process(InputImage.fromMediaImage(media, frame.imageInfo.rotationDegrees))
                                            .addOnSuccessListener { codes ->
                                                val raw = codes.firstOrNull()?.rawValue
                                                if (!disposed && raw != null && !consumed) {
                                                    val id = DefectQr.decode(raw)
                                                    if (id == null) {
                                                        message = "Not a recognized BuildTrack defect QR code."
                                                    } else {
                                                        consumed = true
                                                        currentCode(id)
                                                    }
                                                }
                                            }
                                            .addOnFailureListener {
                                                if (!disposed) message = "Could not read QR code. Hold camera steady."
                                            }
                                            .addOnCompleteListener { frame.close() }
                                    }
                                }
                            }
                            provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, previewUseCase, if (scan) analysis else capture)
                            ready = true
                        } catch (_: Exception) {
                            message = "Camera unavailable. Check permissions or close other camera apps."
                        }
                    }
                }, ContextCompat.getMainExecutor(context))

                onDispose {
                    disposed = true
                    analysis.clearAnalyzer()
                    provider?.unbind(previewUseCase, analysis, capture)
                    scanner.close()
                    executor.shutdown()
                }
            }

            AndroidView(factory = { preview }, modifier = Modifier.fillMaxWidth().weight(1f))
            message?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (!scan) {
                Button(
                    enabled = ready && !capturing,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    onClick = {
                        capturing = true
                        val file = File(context.filesDir, "photos/$uid/${UUID.randomUUID()}.jpg").also { it.parentFile?.mkdirs() }
                        capture.takePicture(
                            ImageCapture.OutputFileOptions.Builder(file).build(),
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                    cameraScope.launch {
                                        try {
                                            val normalized = com.shaheem.buildtrack.data.repository.EvidenceFiles.normalizeCapture(context, uid, file)
                                            // This source was just captured and has not been attached to any report.
                                            file.delete()
                                            onPhoto(normalized)
                                        } catch (e: CancellationException) { throw e }
                                        catch (_: Exception) { message = "Could not prepare a photograph up to 5 MB. The captured source is retained." }
                                        finally { capturing = false }
                                    }
                                }
                                override fun onError(exception: ImageCaptureException) {
                                    capturing = false
                                    message = "Capture failed. Please retry."
                                }
                            }
                        )
                    }
                ) {
                    Text(if (capturing) "Saving Photograph…" else "Capture Defect Photo")
                }
            }

            if (scan && consumed) {
                TextButton(onClick = { consumed = false; message = null }) {
                    Text("Scan Another Defect Code")
                }
            }
        }
    }
}

@Composable
fun LocationButton(onLocation: (Double, Double) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    PermissionGate(
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        "Location access detects your construction site coordinates. Confirm or adjust the site pin before saving."
    ) {
        Button(
            enabled = !busy,
            onClick = {
                scope.launch {
                    busy = true
                    error = null
                    val token = CancellationTokenSource()
                    try {
                        val precise = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        val location = withTimeout(20_000) {
                            LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(
                                if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                                token.token
                            ).await()
                        }
                        if (location == null) {
                            error = "Location unavailable. Please enable GPS in Android settings or input coordinates."
                        } else {
                            onLocation(location.latitude, location.longitude)
                        }
                    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                        error = "GPS timed out. Try outdoors or enter coordinates manually."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = "Could not obtain site location. Verify GPS permissions."
                    } finally {
                        token.cancel()
                        busy = false
                    }
                }
            }
        ) {
            Text(if (busy) "Acquiring GPS Position…" else "Use Current Site GPS")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun SiteMap(
    defects: List<DefectEntity>,
    online: Boolean,
    onOpen: (String) -> Unit,
    selected: LatLng? = null,
    onSelect: ((LatLng) -> Unit)? = null,
    modifier: Modifier = Modifier.height(340.dp),
    projects: List<com.shaheem.buildtrack.data.local.ProjectEntity> = emptyList(),
    onProject: (String) -> Unit = {}
) {
    if (!BuildConfig.MAPS_CONFIGURED) {
        Card(modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Google Maps API key not configured.", style = MaterialTheme.typography.titleMedium)
                Text("Site GPS coordinates and manual entry remain fully functional. See MANUAL_SETUP.md to add your Maps API key.", style = MaterialTheme.typography.bodySmall)
            }
        }
        return
    }

    if (com.google.android.gms.common.GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(LocalContext.current) != com.google.android.gms.common.ConnectionResult.SUCCESS) {
        Text("Google Play services is unavailable. Coordinate data remains active.")
        return
    }

    if (!online) {
        Text("Offline mode: Maps tiles require active internet. Cached tiles may be incomplete.", style = MaterialTheme.typography.bodySmall)
    }

    val camera = rememberCameraPositionState()
    var loaded by remember { mutableStateOf(false) }
    var timedOut by remember { mutableStateOf(false) }

    LaunchedEffect(selected, defects.firstOrNull()?.localId, projects.firstOrNull()?.projectId) {
        val point = selected ?: defects.firstOrNull()?.let { LatLng(it.latitude, it.longitude) } ?: projects.firstOrNull()?.let { LatLng(it.latitude, it.longitude) }
        if (point == null) return@LaunchedEffect
        camera.position = CameraPosition.fromLatLngZoom(point, 15f)
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(12_000)
        if (!loaded) timedOut = true
    }

    if (!loaded) {
        Text(if (timedOut) "Map slow to load. Verify connection and Maps API key." else "Loading Construction Site Map…", style = MaterialTheme.typography.bodySmall)
    }

    GoogleMap(
        modifier = modifier.fillMaxWidth(),
        cameraPositionState = camera,
        onMapLoaded = { loaded = true },
        onMapClick = { onSelect?.invoke(it) }
    ) {
        projects.forEach { project -> Marker(state = rememberUpdatedMarkerState(LatLng(project.latitude, project.longitude)), title = project.projectName, snippet = "Select construction project", icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE), onInfoWindowClick = { onProject(project.projectId) }) }
        defects.forEach { defect ->
            val priorityHue = when (defect.priority) {
                DefectPriority.CRITICAL.name -> BitmapDescriptorFactory.HUE_RED
                DefectPriority.HIGH.name -> BitmapDescriptorFactory.HUE_ORANGE
                DefectPriority.MEDIUM.name -> BitmapDescriptorFactory.HUE_YELLOW
                else -> BitmapDescriptorFactory.HUE_GREEN
            }
            Marker(
                state = rememberUpdatedMarkerState(LatLng(defect.latitude, defect.longitude)),
                title = defect.title,
                snippet = "${defect.projectName} • ${defect.building} ${defect.floor} • ${defect.status}",
                icon = BitmapDescriptorFactory.defaultMarker(priorityHue),
                onInfoWindowClick = { onOpen(defect.localId) }
            )
        }
        selected?.let {
            Marker(
                state = rememberUpdatedMarkerState(it),
                title = "Confirmed Defect Location Pin",
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
            )
        }
    }
}

@Composable
fun QrImage(id: String) {
    val bitmap = remember(id) {
        val matrix = QRCodeWriter().encode(DefectQr.encode(id), BarcodeFormat.QR_CODE, 512, 512)
        android.graphics.Bitmap.createBitmap(512, 512, android.graphics.Bitmap.Config.ARGB_8888).apply {
            val pixels = IntArray(512 * 512) { i ->
                if (matrix[i % 512, i / 512]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
            setPixels(pixels, 0, 512, 0, 0, 512, 512)
        }
    }
    Image(bitmap.asImageBitmap(), "QR Code for Defect #$id", Modifier.size(220.dp))
}
