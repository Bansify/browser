package com.bansify.browser.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bansify.browser.R
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Determines how a decoded QR payload should be handled:
 * - `http://` or `https://` URL -> [QrAction.OpenUrlInNewTab]
 * - Any other non-blank payload -> [QrAction.SearchQuery]
 */
sealed interface QrAction {
    data class OpenUrlInNewTab(val url: String) : QrAction
    data class SearchQuery(val query: String) : QrAction
}

object QrResultClassifier {
    fun classify(rawPayload: String): QrAction? {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return null
        return if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            QrAction.OpenUrlInNewTab(trimmed)
        } else {
            QrAction.SearchQuery(trimmed)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerBottomSheet(
    onDismiss: () -> Unit,
    onResult: (QrAction) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var showManualEntry by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("qr_scanner_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.QrCodeScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.qr_scanner_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.qr_scanner_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("qr_scanner_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (hasCameraPermission) {
                CameraQrPreviewBox(
                    onDecoded = { raw ->
                        val action = QrResultClassifier.classify(raw)
                        if (action != null) {
                            onResult(action)
                        }
                    }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(24.dp)
                        .testTag("qr_permission_denied_box"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = stringResource(R.string.qr_camera_permission_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.qr_camera_permission_explanation),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.testTag("qr_request_permission_button")
                    ) {
                        Text(stringResource(R.string.qr_grant_camera_permission))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (showManualEntry || permissionDenied) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualText,
                        onValueChange = { manualText = it },
                        label = { Text(stringResource(R.string.qr_manual_entry_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_manual_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = {
                                val action = QrResultClassifier.classify(manualText)
                                if (action != null) {
                                    onResult(action)
                                }
                            },
                            enabled = manualText.isNotBlank(),
                            modifier = Modifier.testTag("qr_manual_submit")
                        ) {
                            Text(stringResource(R.string.qr_open_or_search))
                        }
                    }
                }
            } else {
                TextButton(
                    onClick = { showManualEntry = true },
                    modifier = Modifier.testTag("qr_enter_code_manually_button")
                ) {
                    Text(stringResource(R.string.qr_enter_code_manually))
                }
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraQrPreviewBox(
    onDecoded: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasEmitted = remember { AtomicBoolean(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner) {
        val isDisposed = AtomicBoolean(false)
        val inFlightFrames = AtomicInteger(0)
        val resourcesReleased = AtomicBoolean(false)
        val cameraExecutor = Executors.newSingleThreadExecutor()
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_AZTEC, Barcode.FORMAT_DATA_MATRIX)
            .build()
        val scanner = BarcodeScanning.getClient(options)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var activeAnalysis: ImageAnalysis? = null

        fun releaseResourcesIfIdle() {
            if (isDisposed.get() && inFlightFrames.get() <= 0 && resourcesReleased.compareAndSet(false, true)) {
                runCatching { scanner.close() }
                runCatching { cameraExecutor.shutdown() }
            }
        }

        val listener = Runnable {
            if (isDisposed.get()) return@Runnable
            val cameraProvider = runCatching { cameraProviderFuture.get() }
                .onFailure { cameraError = "Camera preview unavailable on this device." }
                .getOrNull() ?: return@Runnable
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val analysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(1280, 720))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            activeAnalysis = analysis

            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                if (isDisposed.get() || hasEmitted.get()) {
                    runCatching { imageProxy.close() }
                    return@setAnalyzer
                }
                val mediaImage = imageProxy.image
                if (mediaImage != null) {
                    inFlightFrames.incrementAndGet()
                    if (isDisposed.get()) {
                        inFlightFrames.decrementAndGet()
                        runCatching { imageProxy.close() }
                        releaseResourcesIfIdle()
                        return@setAnalyzer
                    }
                    try {
                        val image = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees
                        )
                        scanner.process(image)
                            .addOnSuccessListener { barcodes ->
                                if (isDisposed.get()) return@addOnSuccessListener
                                val raw = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                                if (raw != null && hasEmitted.compareAndSet(false, true)) {
                                    ContextCompat.getMainExecutor(context).execute {
                                        if (!isDisposed.get()) {
                                            onDecoded(raw)
                                        }
                                    }
                                }
                            }
                            .addOnFailureListener {
                                // Ignore transient ML Kit frame decoding errors.
                            }
                            .addOnCompleteListener {
                                runCatching { imageProxy.close() }
                                inFlightFrames.decrementAndGet()
                                releaseResourcesIfIdle()
                            }
                    } catch (_: Throwable) {
                        runCatching { imageProxy.close() }
                        inFlightFrames.decrementAndGet()
                        releaseResourcesIfIdle()
                    }
                } else {
                    runCatching { imageProxy.close() }
                }
            }

            if (!isDisposed.get()) {
                runCatching {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                    cameraError = null
                }.onFailure {
                    cameraError = "Unable to bind camera. Use manual entry below."
                }
            }
        }

        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            isDisposed.set(true)
            runCatching { activeAnalysis?.clearAnalyzer() }
            runCatching {
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            }
            releaseResourcesIfIdle()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black)
            .testTag("qr_camera_preview"),
        contentAlignment = Alignment.Center
    ) {
        val err = cameraError
        if (err != null) {
            Text(
                text = err,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp)
            )
        } else {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
            val frameColor = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.size(190.dp)) {
                drawRoundRect(
                    color = frameColor,
                    topLeft = Offset.Zero,
                    size = ComposeSize(size.width, size.height),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
    }
}
