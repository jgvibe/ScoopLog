package com.example.drawer

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.wifi.WifiNetworkSuggestion
import android.provider.Settings
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.ScoopLogTheme
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class QrScanActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScoopLogTheme(dynamicColor = false, themeMode = com.example.data.model.ThemeMode.DARK) {
                QrScanScreen(onClose = { finish() })
            }
        }
    }
}

private sealed class QrUi {
    data object Scan : QrUi()
    data object History : QrUi()
    data object Settings : QrUi()
    data object Type : QrUi()
    data class Pick(val values: List<String>) : QrUi()
    data class Result(val value: String) : QrUi()
    data class Batch(val values: List<String>) : QrUi()
}

@Composable
private fun QrScanScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var ui by remember { mutableStateOf<QrUi>(QrUi.Scan) }
    var batch by remember { mutableStateOf(listOf<String>()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scanGallery(context, uri) { values ->
            ui = when {
                values.isEmpty() -> {
                    DrawerActions.toast(context, "No QR found in that image")
                    QrUi.Scan
                }
                values.size == 1 -> acceptScan(context, values.first())
                else -> QrUi.Pick(values)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            !hasCameraPermission -> PermissionPane(
                onAllow = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onClose = onClose
            )
            ui is QrUi.Scan -> CameraPane(
                onScanned = { values ->
                    if (QrStore.batch(context)) {
                        val next = (batch + values).distinct()
                        batch = next
                        values.forEach { QrHistory.add(context, it) }
                        buzz(context)
                        beep(context)
                        ui = QrUi.Batch(next)
                    } else {
                        ui = if (values.size == 1) acceptScan(context, values.first()) else QrUi.Pick(values)
                    }
                },
                onGallery = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onHistory = { ui = QrUi.History },
                onSettings = { ui = QrUi.Settings },
                onType = { ui = QrUi.Type },
                onPaste = {
                    val pasted = clipboardText(context)
                    if (pasted.isBlank()) DrawerActions.toast(context, "Clipboard is empty")
                    else ui = acceptScan(context, pasted)
                },
                onClose = onClose
            )
            ui is QrUi.Settings -> SettingsPane(onBack = { ui = QrUi.Scan })
            ui is QrUi.Type -> TypePane(
                onInspect = { ui = acceptScan(context, it) },
                onBack = { ui = QrUi.Scan }
            )
            ui is QrUi.Batch -> BatchPane(
                values = (ui as QrUi.Batch).values,
                onPick = { ui = QrUi.Result(it) },
                onScanMore = { ui = QrUi.Scan },
                onShare = { DrawerActions.shareText(context, (ui as QrUi.Batch).values.joinToString("\n")) },
                onClear = {
                    batch = emptyList()
                    ui = QrUi.Scan
                }
            )
            ui is QrUi.Pick -> PickPane(
                values = (ui as QrUi.Pick).values,
                onPick = { ui = acceptScan(context, it) },
                onScanAgain = { ui = QrUi.Scan }
            )
            ui is QrUi.History -> HistoryPane(
                onPick = { ui = QrUi.Result(it) },
                onBack = { ui = QrUi.Scan }
            )
            else -> {
                val value = (ui as QrUi.Result).value
                ResultPane(
                    value = value,
                    onCopy = {
                        DrawerActions.copyText(context, it)
                        DrawerActions.toast(context, "Copied")
                    },
                    onOpenWith = { payload, packageName ->
                        QrStore.setLastPackage(context, packageName)
                        DrawerActions.openQrUrl(context, payload, packageName)
                    },
                    onShare = { DrawerActions.shareText(context, it) },
                    onScanAgain = { ui = QrUi.Scan },
                    onHistory = { ui = QrUi.History },
                    onClose = onClose
                )
            }
        }
    }
}

private fun acceptScan(context: Context, value: String): QrUi.Result {
    QrHistory.add(context, value)
    buzz(context)
    beep(context)
    if (QrStore.autoCopy(context)) {
        DrawerActions.copyText(context, value)
        DrawerActions.toast(context, "QR copied")
    }
    return QrUi.Result(value)
}

@Composable
private fun CameraPane(
    onScanned: (List<String>) -> Unit,
    onGallery: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onType: () -> Unit,
    onPaste: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val handled = remember { AtomicBoolean(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var torchOn by remember { mutableStateOf(false) }
    var useFront by remember { mutableStateOf(false) }
    val batchMode = QrStore.batch(context)

    DisposableEffect(lifecycleOwner, useFront, batchMode) {
        val cameraExecutor = Executors.newSingleThreadExecutor()
        val scanner = qrScanner(context)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val analysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(1280, 720))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                analyzeQr(scanner, imageProxy) { values ->
                    if (values.isNotEmpty() && (batchMode || handled.compareAndSet(false, true))) {
                        mainExecutor.execute { onScanned(values) }
                    }
                }
            }
            try {
                cameraProvider.unbindAll()
                val bound = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                camera = bound
                zoomRatio = bound.cameraInfo.zoomState.value?.zoomRatio ?: 1f
            } catch (_: Exception) {
                DrawerActions.toast(context, "Camera unavailable")
            }
        }
        cameraProviderFuture.addListener(listener, mainExecutor)
        onDispose {
            camera = null
            runCatching { cameraProviderFuture.get().unbindAll() }
            scanner.close()
            cameraExecutor.shutdown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(camera) {
                    detectTapGestures { offset ->
                        val bound = camera ?: return@detectTapGestures
                        val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                        bound.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                    }
                }
                .pointerInput(camera) {
                    detectTransformGestures { _, _, zoom, _ ->
                        val bound = camera ?: return@detectTransformGestures
                        val zoomState = bound.cameraInfo.zoomState.value ?: return@detectTransformGestures
                        val next = (zoomState.zoomRatio * zoom)
                            .coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
                        bound.cameraControl.setZoomRatio(next)
                        zoomRatio = next
                    }
                }
        )
        ScanChrome(
            zoomRatio = zoomRatio,
            torchOn = torchOn,
            onTorch = {
                val bound = camera ?: return@ScanChrome
                torchOn = !torchOn
                bound.cameraControl.enableTorch(torchOn)
            },
            onZoom = { delta ->
                val bound = camera ?: return@ScanChrome
                val zoomState = bound.cameraInfo.zoomState.value ?: return@ScanChrome
                val next = (zoomState.zoomRatio + delta).coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
                bound.cameraControl.setZoomRatio(next)
                zoomRatio = next
            },
            onFlip = { useFront = !useFront },
            onGallery = onGallery,
            onHistory = onHistory,
            onSettings = onSettings,
            onType = onType,
            onPaste = onPaste,
            onClose = onClose
        )
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun analyzeQr(
    scanner: BarcodeScanner,
    imageProxy: androidx.camera.core.ImageProxy,
    onScanned: (List<String>) -> Unit
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    scanner.process(image)
        .addOnSuccessListener { barcodes -> onScanned(barcodeValues(barcodes)) }
        .addOnCompleteListener { imageProxy.close() }
}

private fun scanGallery(context: Context, uri: Uri, onDone: (List<String>) -> Unit) {
    val scanner = qrScanner(context)
    val bitmap = loadBitmap(context, uri)
    if (bitmap == null) {
        scanner.close()
        onDone(emptyList())
        return
    }
    scanner.process(InputImage.fromBitmap(bitmap, 0))
        .addOnSuccessListener { first ->
            val values = barcodeValues(first)
            if (values.isNotEmpty()) {
                scanner.close()
                onDone(values)
            } else {
                scanner.process(InputImage.fromBitmap(invert(bitmap), 0))
                    .addOnSuccessListener { second -> onDone(barcodeValues(second)) }
                    .addOnFailureListener { onDone(emptyList()) }
                    .addOnCompleteListener { scanner.close() }
            }
        }
        .addOnFailureListener {
            scanner.close()
            onDone(emptyList())
        }
}

private fun qrScanner(context: Context? = null): BarcodeScanner {
    val allCodes = context?.let { QrStore.allCodes(it) } ?: true
    val builder = BarcodeScannerOptions.Builder()
    if (allCodes) builder.setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
    else builder.setBarcodeFormats(Barcode.FORMAT_QR_CODE)
    return BarcodeScanning.getClient(builder.build())
}

private fun barcodeValues(barcodes: List<Barcode>): List<String> =
    barcodes.mapNotNull { QrPayload.normalize(it.rawValue).ifEmpty { null } }.distinct()

private fun loadBitmap(context: Context, uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
} catch (_: Exception) {
    null
}

private fun invert(src: Bitmap): Bitmap {
    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val paint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    Canvas(out).drawBitmap(src, 0f, 0f, paint)
    return out
}

private fun clipboardText(context: Context): String {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
}

private fun beep(context: Context) {
    if (!QrStore.beep(context)) return
    runCatching {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80).startTone(ToneGenerator.TONE_PROP_BEEP, 120)
    }
}

private fun addWifi(context: Context, wifi: QrWifi) {
    if (Build.VERSION.SDK_INT >= 30) {
        val builder = WifiNetworkSuggestion.Builder()
            .setSsid(wifi.ssid)
            .setIsHiddenSsid(wifi.hidden)
        if (wifi.password.isNotBlank() && wifi.security.contains("WPA", true)) {
            builder.setWpa2Passphrase(wifi.password)
        }
        val intent = Intent(Settings.ACTION_WIFI_ADD_NETWORKS).apply {
            putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(builder.build()))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
    } else {
        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun buzz(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } ?: return
    if (Build.VERSION.SDK_INT >= 26) {
        vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(40)
    }
}

@Composable
private fun ScanChrome(
    zoomRatio: Float,
    torchOn: Boolean,
    onTorch: () -> Unit,
    onZoom: (Float) -> Unit,
    onFlip: () -> Unit,
    onGallery: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onType: () -> Unit,
    onPaste: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("Keith QR", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text("Pinch to zoom  ${"%.1f".format(zoomRatio)}x   tap to focus", color = Color.White)
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(240.dp)
                .border(2.dp, Color.White, RoundedCornerShape(24.dp))
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text("Point the camera at a code", color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onZoom(-0.4f) }) { Text("-") }
                OutlinedButton(onClick = { onZoom(0.4f) }) { Text("+") }
                OutlinedButton(onClick = onTorch) { Text(if (torchOn) "Light off" else "Light") }
                OutlinedButton(onClick = onFlip) { Text("Flip") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onGallery) { Text("Photo") }
                OutlinedButton(onClick = onHistory) { Text("History") }
                OutlinedButton(onClick = onPaste) { Text("Paste") }
                OutlinedButton(onClick = onType) { Text("Type") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSettings) { Text("Settings") }
                OutlinedButton(onClick = onClose) { Text("Close") }
            }
        }
    }
}

@Composable
private fun PickPane(values: List<String>, onPick: (String) -> Unit, onScanAgain: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0C))
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("Several codes found", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        values.forEach { value ->
            Text(
                text = value,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(value) }
                    .padding(vertical = 12.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onScanAgain) { Text("Scan again") }
    }
}

@Composable
private fun HistoryPane(
    onPick: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf(QrHistory.items(context)) }
    var query by remember { mutableStateOf("") }
    val visible = items.filter { query.isBlank() || it.value.contains(query, true) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0C))
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("Scan history", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search") })
        Spacer(Modifier.height(16.dp))
        if (visible.isEmpty()) Text("No scans yet", color = Color.White)
        visible.forEach { item ->
            Text(
                text = item.value,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(item.value) }
                    .padding(vertical = 12.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = {
                QrHistory.clear(context)
                items = emptyList()
            }) { Text("Clear") }
            OutlinedButton(onClick = { DrawerActions.shareText(context, QrHistory.exportText(context)) }) { Text("Share all") }
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun ResultPane(
    value: String,
    onCopy: (String) -> Unit,
    onOpenWith: (String, String) -> Unit,
    onShare: (String) -> Unit,
    onScanAgain: () -> Unit,
    onHistory: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val inspection = remember(value) { QrInspect.inspect(value) }
    var strip by remember { mutableStateOf(QrStore.stripTrackers(context)) }
    val payload = if (strip && inspection.cleanedUrl != null) inspection.cleanedUrl else inspection.raw
    val uri = QrPayload.openableUri(payload)
    val webUri = QrPayload.webUri(payload)
    val targets = remember(payload) {
        uri?.let { QrLaunchTargets.forUri(context, it) }.orEmpty()
    }
    var previewTitle by remember(payload) { mutableStateOf<String?>(null) }
    var previewLoading by remember(payload) { mutableStateOf(webUri != null) }

    LaunchedEffect(payload) {
        val url = webUri?.toString() ?: return@LaunchedEffect
        previewTitle = withContext(Dispatchers.IO) { QrPreview.fetchTitle(url) }
        previewLoading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0C))
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("QR preview", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(inspection.kind.name, color = Color(0xFFB8C0CC))
        Spacer(Modifier.height(16.dp))
        if (webUri != null) {
            Text(
                text = previewTitle ?: if (previewLoading) "Loading page title…" else "No page title",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(webUri.host ?: webUri.toString(), color = Color(0xFFB8C0CC))
            Spacer(Modifier.height(8.dp))
        }
        inspection.wifi?.let { wifi ->
            Text("Network  ${wifi.ssid}", color = Color.White)
            Text("Security  ${wifi.security}", color = Color.White)
            if (wifi.password.isNotBlank()) Text("Password  ${wifi.password}", color = Color.White)
            if (wifi.hidden) Text("Hidden network", color = Color.White)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onCopy(wifi.ssid) }) { Text("Copy SSID") }
                if (wifi.password.isNotBlank()) {
                    Button(onClick = { onCopy(wifi.password) }) { Text("Copy password") }
                }
                Button(onClick = { addWifi(context, wifi) }) { Text("Add Wi-Fi") }
            }
            Spacer(Modifier.height(12.dp))
        }
        inspection.contact?.let { contact ->
            if (contact.name.isNotBlank()) Text("Name  ${contact.name}", color = Color.White)
            if (contact.org.isNotBlank()) Text("Org  ${contact.org}", color = Color.White)
            if (contact.phone.isNotBlank()) Text("Phone  ${contact.phone}", color = Color.White)
            if (contact.email.isNotBlank()) Text("Email  ${contact.email}", color = Color.White)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (contact.phone.isNotBlank()) Button(onClick = { onCopy(contact.phone) }) { Text("Copy phone") }
                if (contact.email.isNotBlank()) Button(onClick = { onCopy(contact.email) }) { Text("Copy email") }
            }
            Spacer(Modifier.height(12.dp))
        }
        inspection.event?.let { event ->
            if (event.title.isNotBlank()) Text("Event  ${event.title}", color = Color.White)
            if (event.start.isNotBlank()) Text("Start  ${event.start}", color = Color.White)
            if (event.end.isNotBlank()) Text("End  ${event.end}", color = Color.White)
            if (event.location.isNotBlank()) Text("Where  ${event.location}", color = Color.White)
            Spacer(Modifier.height(12.dp))
        }
        Text(payload, color = Color.White, style = MaterialTheme.typography.bodyLarge)
        if (inspection.cleanedUrl != null && inspection.cleanedUrl != inspection.raw) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                strip = !strip
                QrStore.setStripTrackers(context, strip)
            }) { Text(if (strip) "Trackers removed" else "Keep original link") }
        }
        inspection.warnings.forEach { warning ->
            Spacer(Modifier.height(6.dp))
            Text(warning, color = Color(0xFFFFB020))
        }
        Spacer(Modifier.height(24.dp))
        if (targets.isNotEmpty()) {
            Text("Open with", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            targets.forEach { target ->
                Text(
                    text = target.label,
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenWith(payload, target.packageName) }
                        .padding(vertical = 12.dp)
                )
            }
        } else if (uri != null) {
            Button(onClick = { DrawerActions.openQrUrl(context, payload) }) { Text("Open") }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { onCopy(payload) }) { Text("Copy") }
            OutlinedButton(onClick = { onShare(payload) }) { Text("Share") }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onScanAgain) { Text("Scan again") }
            OutlinedButton(onClick = onHistory) { Text("History") }
            OutlinedButton(onClick = onClose) { Text("Close") }
        }
    }
}

@Composable
private fun SettingsPane(onBack: () -> Unit) {
    val context = LocalContext.current
    var autoCopy by remember { mutableStateOf(QrStore.autoCopy(context)) }
    var beepOn by remember { mutableStateOf(QrStore.beep(context)) }
    var batch by remember { mutableStateOf(QrStore.batch(context)) }
    var allCodes by remember { mutableStateOf(QrStore.allCodes(context)) }
    var strip by remember { mutableStateOf(QrStore.stripTrackers(context)) }
    var urlLaunch by remember { mutableStateOf(QrStore.urlLaunch(context)) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0C))
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("QR settings", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        SettingRow("Auto copy", autoCopy) {
            autoCopy = it
            QrStore.setAutoCopy(context, it)
        }
        SettingRow("Beep", beepOn) {
            beepOn = it
            QrStore.setBeep(context, it)
        }
        SettingRow("Batch scan", batch) {
            batch = it
            QrStore.setBatch(context, it)
        }
        SettingRow("Scan barcodes too", allCodes) {
            allCodes = it
            QrStore.setAllCodes(context, it)
        }
        SettingRow("Strip trackers", strip) {
            strip = it
            QrStore.setStripTrackers(context, it)
        }
        Spacer(Modifier.height(16.dp))
        Text("Open QR links with", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        listOf(
            QrUrlLaunch.CHROME to "Chrome",
            QrUrlLaunch.DEFAULT to "Default browser",
            QrUrlLaunch.ASK to "Ask each time"
        ).forEach { (mode, label) ->
            Text(
                text = if (mode == urlLaunch) "✓  $label" else label,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        urlLaunch = mode
                        QrStore.setUrlLaunch(context, mode)
                    }
                    .padding(vertical = 10.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onBack) { Text("Back") }
    }
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White)
        Text(if (checked) "On" else "Off", color = Color.White)
    }
}

@Composable
private fun TypePane(onInspect: (String) -> Unit, onBack: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0C))
            .padding(24.dp)
    ) {
        Text("Inspect text", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Paste or type a code") })
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { if (text.isNotBlank()) onInspect(text) }) { Text("Inspect") }
            OutlinedButton(onClick = onBack) { Text("Back") }
        }
    }
}

@Composable
private fun BatchPane(
    values: List<String>,
    onPick: (String) -> Unit,
    onScanMore: () -> Unit,
    onShare: () -> Unit,
    onClear: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0C))
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Text("Batch scans", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        values.forEach { value ->
            Text(
                text = value,
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(value) }
                    .padding(vertical = 12.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onScanMore) { Text("Scan more") }
            OutlinedButton(onClick = onShare) { Text("Share") }
            OutlinedButton(onClick = onClear) { Text("Clear") }
        }
    }
}

@Composable
private fun PermissionPane(onAllow: () -> Unit, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Camera access is needed to scan QR codes", color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAllow) { Text("Allow camera") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClose) { Text("Close") }
    }
}
