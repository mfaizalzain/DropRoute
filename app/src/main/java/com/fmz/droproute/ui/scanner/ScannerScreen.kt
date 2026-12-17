package com.fmz.droproute.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fmz.droproute.ui.components.AddEditStopSheet
import com.fmz.droproute.ui.theme.ElectricTeal400
import com.fmz.droproute.ui.theme.RouteAmber500
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    onBack: () -> Unit,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ScannerEvent.CloseScanner -> onBack()
                is ScannerEvent.ScanSuccessHaptic -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                is ScannerEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val textRecognizer = remember {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
            textRecognizer.close()
        }
    }

    LaunchedEffect(uiState.isFlashOn, boundCamera) {
        boundCamera?.cameraControl?.enableTorch(uiState.isFlashOn)
    }

    @OptIn(ExperimentalGetImage::class)
    fun captureAndRecognize() {
        val capture = imageCapture ?: return
        if (uiState.isCapturing || uiState.pendingConfirmData != null) return

        viewModel.onCaptureStarted()
        capture.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(imageProxy: ImageProxy) {
                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        imageProxy.close()
                        viewModel.onOcrError("Unable to read camera frame")
                        return
                    }

                    val inputImage = InputImage.fromMediaImage(
                        mediaImage,
                        imageProxy.imageInfo.rotationDegrees
                    )
                    textRecognizer.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            viewModel.onOcrResult(visionText.text)
                        }
                        .addOnFailureListener { err ->
                            viewModel.onOcrError("OCR failed: ${err.localizedMessage ?: "try again"}")
                        }
                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                }

                override fun onError(exception: ImageCaptureException) {
                    viewModel.onOcrError("Capture failed: ${exception.localizedMessage ?: "try again"}")
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = Color.Black
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (hasCameraPermission) {
                // Full-screen CameraX Preview
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener(
                            {
                                runCatching {
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val captureUseCase = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                        .build()
                                    imageCapture = captureUseCase

                                    cameraProvider.unbindAll()
                                    boundCamera = cameraProvider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        captureUseCase
                                    )
                                }.onFailure { err ->
                                    viewModel.onOcrError("Camera error: ${err.localizedMessage ?: "unavailable"}")
                                }
                            },
                            ContextCompat.getMainExecutor(ctx)
                        )
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Rectangular shipping-label framing overlay
                LabelFramingOverlay(modifier = Modifier.fillMaxSize())

                // Top bar overlay: Back, Batch Scan toggle, Flash toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    }

                    // Batch Scan Mode toggle pill
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (uiState.isBatchMode) {
                            ElectricTeal400.copy(alpha = 0.25f)
                        } else {
                            Color.Black.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (uiState.isBatchMode) ElectricTeal400 else Color.White.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { viewModel.toggleBatchMode() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = if (uiState.isBatchMode) ElectricTeal400 else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = buildString {
                                    append(if (uiState.isBatchMode) "Batch ON" else "Single Scan")
                                    if (uiState.batchScannedCount > 0) {
                                        append(" (${uiState.batchScannedCount})")
                                    }
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    // Flash / Torch toggle
                    Surface(
                        shape = CircleShape,
                        color = if (uiState.isFlashOn) {
                            RouteAmber500
                        } else {
                            Color.Black.copy(alpha = 0.55f)
                        }
                    ) {
                        IconButton(
                            onClick = { viewModel.toggleFlash() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (uiState.isFlashOn) {
                                    Icons.Rounded.FlashOn
                                } else {
                                    Icons.Rounded.FlashOff
                                },
                                contentDescription = "Toggle flash",
                                tint = if (uiState.isFlashOn) Color.Black else Color.White
                            )
                        }
                    }
                }

                // Bottom Capture Control
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp)
                        .align(Alignment.BottomCenter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (uiState.isCapturing) {
                            "Reading Malaysian label on-device..."
                        } else {
                            "Align address & phone inside frame"
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )

                    // Single oversized shutter button
                    Surface(
                        onClick = { captureAndRecognize() },
                        enabled = !uiState.isCapturing && uiState.pendingConfirmData == null,
                        shape = CircleShape,
                        color = Color.White,
                        border = BorderStroke(4.dp, ElectricTeal400),
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (uiState.isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(34.dp),
                                    strokeWidth = 3.5.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Capture label",
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                // Camera permission required card
                CameraPermissionPlaceholder(
                    onRequestPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onBack = onBack
                )
            }
        }
    }

    // Editable Confirm & Add Bottom Sheet after OCR extraction
    uiState.pendingConfirmData?.let { parsedData ->
        AddEditStopSheet(
            title = "Confirm & Add Stop",
            initialData = parsedData,
            confirmButtonLabel = if (uiState.isBatchMode) "Save & Scan Next" else "Confirm & Add",
            showPasteAction = false,
            isSaving = uiState.isSaving,
            onDismiss = { viewModel.dismissConfirmSheet() },
            onConfirm = { viewModel.confirmAndSave(it) }
        )
    }
}

@Composable
private fun LabelFramingOverlay(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val frameWidth = size.width * 0.88f
        val frameHeight = (frameWidth * 0.62f).coerceAtMost(size.height * 0.42f)
        val left = (size.width - frameWidth) / 2f
        val top = (size.height - frameHeight) / 2f - size.height * 0.04f
        val frameRect = Rect(Offset(left, top), Size(frameWidth, frameHeight))
        val cornerRad = 20.dp.toPx()

        // Dim scrim outside the framing rectangle
        drawRect(color = Color.Black.copy(alpha = 0.56f))

        // Clear transparent cutout for the shipping label
        drawRoundRect(
            color = Color.Transparent,
            topLeft = frameRect.topLeft,
            size = frameRect.size,
            cornerRadius = CornerRadius(cornerRad, cornerRad),
            blendMode = BlendMode.Clear
        )

        // Subtle inner border
        drawRoundRect(
            color = Color.White.copy(alpha = 0.55f),
            topLeft = frameRect.topLeft,
            size = frameRect.size,
            cornerRadius = CornerRadius(cornerRad, cornerRad),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Bold corner brackets in Electric Teal
        val bracketLen = 28.dp.toPx()
        val strokePx = 4.dp.toPx()
        val bracketColor = ElectricTeal400

        // Top-left
        drawLine(bracketColor, Offset(left, top + bracketLen), Offset(left, top), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, top), Offset(left + bracketLen, top), strokePx, StrokeCap.Round)
        // Top-right
        val right = frameRect.right
        val bottom = frameRect.bottom
        drawLine(bracketColor, Offset(right - bracketLen, top), Offset(right, top), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, top), Offset(right, top + bracketLen), strokePx, StrokeCap.Round)
        // Bottom-left
        drawLine(bracketColor, Offset(left, bottom - bracketLen), Offset(left, bottom), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, bottom), Offset(left + bracketLen, bottom), strokePx, StrokeCap.Round)
        // Bottom-right
        drawLine(bracketColor, Offset(right - bracketLen, bottom), Offset(right, bottom), strokePx, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, bottom - bracketLen), Offset(right, bottom), strokePx, StrokeCap.Round)
    }
}

@Composable
private fun CameraPermissionPlaceholder(
    onRequestPermission: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "Camera permission needed",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "DropRoute scans shipping labels 100% on-device using Google ML Kit — no photos leave your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Text("Allow Camera")
            }
            Surface(
                onClick = onBack,
                color = Color.Transparent
            ) {
                Text(
                    text = "Go Back",
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
