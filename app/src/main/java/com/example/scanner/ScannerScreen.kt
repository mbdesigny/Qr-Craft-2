package com.example.scanner

import android.view.MotionEvent
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.ScannerFrameEmerald
import com.example.ui.theme.ScannerLaserGlow
import com.example.ui.theme.ScannerScrim
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    uiState: ScannerUiState,
    hasCameraPermission: Boolean,
    showSettingsButton: Boolean,
    canBindCamera: Boolean = true,
    onClose: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onPickImage: () -> Unit,
    onCodeDetected: (DetectedCode) -> Unit,
    onTorchToggle: (Boolean) -> Unit,
    onFlashAvailabilityChanged: (Boolean) -> Unit,
    onCameraUnavailable: (Boolean) -> Unit,
    onOpenResult: (DetectedCode) -> Unit,
    onCopyResult: (DetectedCode) -> Unit,
    onShareResult: (DetectedCode) -> Unit,
    onSaveResult: () -> Unit,
    onUnlockDevice: () -> Unit,
    onScanAgain: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var focusTapPoint by remember { mutableStateOf<Offset?>(null) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        BarcodeAnalyzer(onCodeDetected = onCodeDetected)
    }

    // Pause live analyzer whenever result sheet or image scanning is active
    LaunchedEffect(uiState.detectedCode, uiState.isScanningImage) {
        analyzer.setPaused(uiState.detectedCode != null || uiState.isScanningImage)
    }

    // Sync torch toggle with bound CameraX instance
    LaunchedEffect(uiState.isTorchEnabled, boundCamera) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            runCatching { cam.cameraControl.enableTorch(uiState.isTorchEnabled) }
        }
    }

    // Auto-hide tap-to-focus ring after a short beat
    LaunchedEffect(focusTapPoint) {
        if (focusTapPoint != null) {
            delay(750L)
            focusTapPoint = null
        }
    }

    // Turn off torch immediately when paused/stopped so flash never gets stuck on MIUI lock screen
    DisposableEffect(lifecycleOwner, boundCamera) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                boundCamera?.let { cam ->
                    if (cam.cameraInfo.hasFlashUnit()) {
                        runCatching { cam.cameraControl.enableTorch(false) }
                    }
                }
                if (uiState.isTorchEnabled) {
                    onTorchToggle(false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Deterministic shutdown order: turn off torch -> unbind camera -> stop executor -> close ML Kit scanner
    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                boundCamera?.let { cam ->
                    if (cam.cameraInfo.hasFlashUnit()) {
                        cam.cameraControl.enableTorch(false)
                    }
                }
            }
            runCatching { cameraProvider?.unbindAll() }
            boundCamera = null
            cameraProvider = null
            analyzer.close()
            runCatching { analysisExecutor.shutdown() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCameraPermission && canBindCamera && !uiState.isCameraUnavailable) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }

                    previewView.setOnTouchListener { view, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val camera = boundCamera
                            if (camera != null) {
                                val factory = previewView.meteringPointFactory
                                val point = factory.createPoint(event.x, event.y)
                                val action = FocusMeteringAction.Builder(
                                    point,
                                    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                )
                                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                    .build()
                                runCatching { camera.cameraControl.startFocusAndMetering(action) }
                                focusTapPoint = Offset(event.x, event.y)
                            }
                            view.performClick()
                        }
                        true
                    }

                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        // Guard against rapid exit from lock screen before CameraX finished initializing
                        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                            return@addListener
                        }
                        runCatching {
                            val provider = cameraProviderFuture.get()
                            cameraProvider = provider

                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { analysis ->
                                    analysis.setAnalyzer(analysisExecutor, analyzer)
                                }

                            provider.unbindAll()
                            val camera = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                            boundCamera = camera
                            onFlashAvailabilityChanged(camera.cameraInfo.hasFlashUnit())
                            onCameraUnavailable(false)
                        }.onFailure {
                            onCameraUnavailable(true)
                        }
                    }, ContextCompat.getMainExecutor(ctx))

                    previewView
                }
            )

            // Reticle overlay with animated laser line
            ScannerOverlay(
                focusTapPoint = focusTapPoint,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Permission required, locked-disallowed, or camera unavailable fallback state
            ScannerFallbackPanel(
                hasCameraPermission = hasCameraPermission,
                isCameraUnavailable = uiState.isCameraUnavailable,
                isDeviceLockedAndRestricted = uiState.isDeviceLocked && !canBindCamera,
                showSettingsButton = showSettingsButton,
                onRequestPermission = onRequestPermission,
                onUnlockDevice = onUnlockDevice,
                onOpenAppSettings = onOpenAppSettings,
                onPickImage = onPickImage,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Top controls bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FilledTonalIconButton(
                onClick = onClose,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.55f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("scanner_close_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.scanner_close)
                )
            }

            if (uiState.isDeviceLocked) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.92f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.result_locked_banner_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiary
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = stringResource(R.string.scanner_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.size(48.dp))
        }

        // Bottom hint + Flash & Gallery actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedVisibility(
                visible = uiState.statusMessageRes != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                uiState.statusMessageRes?.let { msgRes ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.78f)
                    ) {
                        Text(
                            text = stringResource(msgRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (hasCameraPermission && canBindCamera && !uiState.isCameraUnavailable) {
                Text(
                    text = stringResource(
                        if (uiState.isDeviceLocked) R.string.scanner_hint_locked else R.string.scanner_hint
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = { onTorchToggle(!uiState.isTorchEnabled) },
                    enabled = hasCameraPermission && canBindCamera && uiState.hasFlashUnit && !uiState.isCameraUnavailable,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (uiState.isTorchEnabled) {
                            ScannerFrameEmerald
                        } else {
                            Color.Black.copy(alpha = 0.6f)
                        },
                        contentColor = if (uiState.isTorchEnabled) Color.Black else Color.White,
                        disabledContainerColor = Color.Black.copy(alpha = 0.3f),
                        disabledContentColor = Color.White.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("scanner_torch_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isTorchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                        contentDescription = stringResource(
                            if (uiState.isTorchEnabled) R.string.scanner_flash_on else R.string.scanner_flash_off
                        ),
                        modifier = Modifier.size(26.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onPickImage,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("scanner_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = stringResource(R.string.scanner_gallery),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Loading indicator while decoding gallery image
        if (uiState.isScanningImage) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = stringResource(R.string.scanner_scanning_image),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }

        // Instant scan result bottom sheet
        val detected = uiState.detectedCode
        if (detected != null) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = onScanAgain,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
            ) {
                ScanResultSheetContent(
                    detectedCode = detected,
                    isSaved = uiState.isSavedToHistory,
                    isDeviceLocked = uiState.isDeviceLocked,
                    onOpenClick = { onOpenResult(detected) },
                    onCopyClick = { onCopyResult(detected) },
                    onShareClick = { onShareResult(detected) },
                    onSaveClick = onSaveResult,
                    onUnlockClick = onUnlockDevice,
                    onScanAgainClick = onScanAgain
                )
            }
        }
    }
}

@Composable
private fun ScannerOverlay(
    focusTapPoint: Offset?,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laser_progress"
    )

    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val frameSide = minOf(size.width * 0.72f, size.height * 0.42f)
        val left = (size.width - frameSide) / 2f
        val top = (size.height - frameSide) / 2f - size.height * 0.04f
        val cornerRadius = 22.dp.toPx()

        drawRect(color = ScannerScrim)

        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(frameSide, frameSide),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            blendMode = BlendMode.Clear
        )

        drawRoundRect(
            color = Color.White.copy(alpha = 0.25f),
            topLeft = Offset(left, top),
            size = Size(frameSide, frameSide),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = 1.dp.toPx())
        )

        val laserY = top + 16.dp.toPx() + (frameSide - 32.dp.toPx()) * laserProgress
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, ScannerLaserGlow, Color.White, ScannerLaserGlow, Color.Transparent),
                startX = left + 14.dp.toPx(),
                endX = left + frameSide - 14.dp.toPx()
            ),
            start = Offset(left + 14.dp.toPx(), laserY),
            end = Offset(left + frameSide - 14.dp.toPx(), laserY),
            strokeWidth = 2.5.dp.toPx(),
            cap = StrokeCap.Round
        )

        val stroke = 4.5.dp.toPx()
        val len = 34.dp.toPx()
        val right = left + frameSide
        val bottom = top + frameSide

        drawLine(ScannerFrameEmerald, Offset(left, top + len), Offset(left, top + 6.dp.toPx()), stroke, StrokeCap.Round)
        drawLine(ScannerFrameEmerald, Offset(left + 6.dp.toPx(), top), Offset(left + len, top), stroke, StrokeCap.Round)
        drawLine(ScannerFrameEmerald, Offset(right - len, top), Offset(right - 6.dp.toPx(), top), stroke, StrokeCap.Round)
        drawLine(ScannerFrameEmerald, Offset(right, top + 6.dp.toPx()), Offset(right, top + len), stroke, StrokeCap.Round)
        drawLine(ScannerFrameEmerald, Offset(left, bottom - len), Offset(left, bottom - 6.dp.toPx()), stroke, StrokeCap.Round)
        drawLine(ScannerFrameEmerald, Offset(left + 6.dp.toPx(), bottom), Offset(left + len, bottom), stroke, StrokeCap.Round)
        drawLine(ScannerFrameEmerald, Offset(right - len, bottom), Offset(right - 6.dp.toPx(), bottom), stroke, StrokeCap.Round)
        drawLine(ScannerFrameEmerald, Offset(right, bottom - 6.dp.toPx()), Offset(right, bottom - len), stroke, StrokeCap.Round)

        if (focusTapPoint != null) {
            drawCircle(
                color = ScannerFrameEmerald,
                radius = 28.dp.toPx(),
                center = focusTapPoint,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.7f),
                radius = 4.dp.toPx(),
                center = focusTapPoint
            )
        }
    }
}

@Composable
private fun ScannerFallbackPanel(
    hasCameraPermission: Boolean,
    isCameraUnavailable: Boolean,
    isDeviceLockedAndRestricted: Boolean,
    showSettingsButton: Boolean,
    onRequestPermission: () -> Unit,
    onUnlockDevice: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDeviceLockedAndRestricted) Icons.Filled.Lock else Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Text(
                text = stringResource(
                    when {
                        isDeviceLockedAndRestricted -> R.string.result_locked_banner_title
                        isCameraUnavailable && hasCameraPermission -> R.string.scanner_title
                        else -> R.string.scanner_permission_title
                    }
                ),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(
                    when {
                        isDeviceLockedAndRestricted -> R.string.result_locked_banner_body
                        isCameraUnavailable && hasCameraPermission -> R.string.scanner_camera_unavailable
                        else -> R.string.scanner_permission_body
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            if (isDeviceLockedAndRestricted) {
                Button(
                    onClick = onUnlockDevice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("scanner_unlock_required_button")
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.result_unlock_button))
                }
            } else if (!hasCameraPermission) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("scanner_grant_permission_button")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.scanner_permission_grant))
                }

                if (showSettingsButton) {
                    OutlinedButton(
                        onClick = onOpenAppSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.scanner_permission_settings))
                    }
                }
            }

            OutlinedButton(
                onClick = onPickImage,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.scanner_gallery))
            }
        }
    }
}
