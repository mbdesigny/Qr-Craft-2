package com.example

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scanner.BarcodeAnalyzer
import com.example.scanner.ScannerScreen
import com.example.scanner.ScannerViewModel
import com.example.ui.theme.QuickScanTheme
import com.example.util.LocaleHelper
import com.example.util.MiuiPermissionHelper
import com.example.util.ScanActionHelper
import com.example.util.ScanFeedback
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated scanner activity designed to launch instantaneously from ScanQuickTileService,
 * including directly over the Lock Screen on Android 12 (API 31) and MIUI 14 without reopen loops.
 */
class ScannerActivity : ComponentActivity() {

    private val app by lazy { application as QuickScanApp }
    private val viewModel: ScannerViewModel by viewModels {
        ScannerViewModel.Factory(app.repository, app.preferences)
    }

    private var hasCameraPermission by mutableStateOf(false)
    private var showSettingsButton by mutableStateOf(false)
    private var hasRequestedUnlockOnEntry = false
    private val messageScope = MainScope()

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        showSettingsButton = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        ScanQuickTileService.requestTileUpdate(this)
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            handleGalleryImage(uri)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val appRef = newBase.applicationContext as? QuickScanApp
        val language = appRef?.preferences?.currentLanguage
        super.attachBaseContext(if (language != null) LocaleHelper.wrapContext(newBase, language) else newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val allowLockScreen = app.preferences.allowLockScreenScan
        applyLockScreenFlags(allowLockScreen)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        super.onCreate(savedInstanceState)

        val locked = isDeviceLocked()
        viewModel.updateLockState(locked)
        hasCameraPermission = checkCameraPermission()

        // Avoid popping Android runtime permission dialogs behind the lock screen on MIUI 14.
        if (!hasCameraPermission && !locked) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        // If user disabled Lock Screen scanning and device is locked, request unlock once cleanly.
        if (locked && !allowLockScreen && savedInstanceState == null) {
            hasRequestedUnlockOnEntry = true
            requestKeyguardDismiss(
                finishOnCancel = true,
                onSuccess = {
                    viewModel.updateLockState(false)
                    if (!checkCameraPermission()) {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            )
        }

        setContent {
            val userSettings by app.preferences.settings.collectAsStateWithLifecycle()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val canBindCamera = !uiState.isDeviceLocked || userSettings.allowLockScreenScan

            QuickScanTheme(themeMode = userSettings.themeMode) {
                ScannerScreen(
                    uiState = uiState,
                    hasCameraPermission = hasCameraPermission,
                    showSettingsButton = showSettingsButton,
                    canBindCamera = canBindCamera,
                    onClose = { finishAndRemoveTaskIfIsolated() },
                    onRequestPermission = {
                        if (isDeviceLocked()) {
                            requestKeyguardDismiss(
                                finishOnCancel = false,
                                onSuccess = {
                                    viewModel.updateLockState(false)
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            )
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onOpenAppSettings = { MiuiPermissionHelper.openAppDetails(this) },
                    onPickImage = {
                        if (isDeviceLocked()) {
                            requestKeyguardDismiss(
                                finishOnCancel = false,
                                onSuccess = {
                                    viewModel.updateLockState(false)
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                        } else {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    onCodeDetected = { code ->
                        ScanFeedback.trigger(
                            context = this,
                            playSound = app.preferences.soundEnabled,
                            vibrate = app.preferences.vibrationEnabled
                        )
                        viewModel.onCodeDetected(code, isDeviceLocked = isDeviceLocked())
                    },
                    onTorchToggle = { enabled ->
                        viewModel.setTorchEnabled(enabled)
                    },
                    onFlashAvailabilityChanged = { hasFlash ->
                        viewModel.updateFlashAvailability(hasFlash)
                    },
                    onCameraUnavailable = { unavailable ->
                        viewModel.setCameraUnavailable(unavailable)
                    },
                    onOpenResult = { code ->
                        runProtectedAction {
                            ScanActionHelper.openContent(this, code.contentType, code.rawValue)
                        }
                    },
                    onCopyResult = { code ->
                        runProtectedAction {
                            ScanActionHelper.copyToClipboard(this, code.rawValue)
                        }
                    },
                    onShareResult = { code ->
                        runProtectedAction {
                            ScanActionHelper.shareText(this, code.rawValue)
                        }
                    },
                    onSaveResult = {
                        runProtectedAction {
                            viewModel.saveCurrentCodeManually()
                            Toast.makeText(this, R.string.result_saved_toast, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onUnlockDevice = {
                        requestKeyguardDismiss(
                            finishOnCancel = false,
                            onSuccess = {
                                viewModel.updateLockState(false)
                                if (!checkCameraPermission()) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                        )
                    },
                    onScanAgain = {
                        viewModel.clearDetectedCode()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLockScreenFlags(app.preferences.allowLockScreenScan)
        val locked = isDeviceLocked()
        viewModel.updateLockState(locked)
        hasCameraPermission = checkCameraPermission()
    }

    override fun onResume() {
        super.onResume()
        hasCameraPermission = checkCameraPermission()
        val locked = isDeviceLocked()
        viewModel.updateLockState(locked)
        if (!locked) {
            hasRequestedUnlockOnEntry = false
        }
        ScanQuickTileService.requestTileUpdate(this)
    }

    override fun onStop() {
        // Ensure torch UI state resets when exiting quickly or locking the screen
        viewModel.setTorchEnabled(false)
        super.onStop()
    }

    override fun onDestroy() {
        messageScope.cancel()
        super.onDestroy()
    }

    private fun finishAndRemoveTaskIfIsolated() {
        if (intent?.getBooleanExtra(ScanQuickTileService.EXTRA_FROM_TILE, false) == true) {
            finishAndRemoveTask()
        } else {
            finish()
        }
    }

    private fun applyLockScreenFlags(allowLockScreen: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(allowLockScreen)
            setTurnScreenOn(allowLockScreen)
        } else {
            @Suppress("DEPRECATION")
            if (allowLockScreen) {
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            } else {
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        }
    }

    private fun isDeviceLocked(): Boolean {
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguardManager?.isKeyguardLocked == true
    }

    private fun runProtectedAction(action: () -> Unit) {
        if (isDeviceLocked()) {
            requestKeyguardDismiss(
                finishOnCancel = false,
                onSuccess = {
                    viewModel.updateLockState(false)
                    action()
                }
            )
        } else {
            viewModel.updateLockState(false)
            action()
        }
    }

    private fun requestKeyguardDismiss(
        finishOnCancel: Boolean,
        onSuccess: () -> Unit
    ) {
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguardManager == null || !keyguardManager.isKeyguardLocked) {
            onSuccess()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            keyguardManager.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        runOnUiThread { onSuccess() }
                    }

                    override fun onDismissCancelled() {
                        runOnUiThread {
                            if (finishOnCancel && hasRequestedUnlockOnEntry) {
                                finishAndRemoveTaskIfIsolated()
                            } else {
                                showTemporaryBanner(R.string.result_unlock_cancelled)
                            }
                        }
                    }

                    override fun onDismissError() {
                        runOnUiThread {
                            if (finishOnCancel && hasRequestedUnlockOnEntry) {
                                finishAndRemoveTaskIfIsolated()
                            } else {
                                showTemporaryBanner(R.string.result_unlock_cancelled)
                            }
                        }
                    }
                }
            )
        } else {
            showTemporaryBanner(R.string.result_locked_banner_body)
        }
    }

    private fun handleGalleryImage(uri: Uri) {
        viewModel.setScanningImage(true)
        BarcodeAnalyzer.scanFromUri(
            context = this,
            uri = uri,
            onResult = { detected ->
                viewModel.setScanningImage(false)
                if (detected != null) {
                    ScanFeedback.trigger(
                        context = this,
                        playSound = app.preferences.soundEnabled,
                        vibrate = app.preferences.vibrationEnabled
                    )
                    viewModel.onCodeDetected(detected, isDeviceLocked = isDeviceLocked())
                } else {
                    showTemporaryBanner(R.string.scanner_no_code_found)
                }
            },
            onError = {
                viewModel.setScanningImage(false)
                showTemporaryBanner(R.string.scanner_image_error)
            }
        )
    }

    private fun showTemporaryBanner(messageRes: Int) {
        viewModel.showMessage(messageRes)
        messageScope.launch {
            delay(2800L)
            if (viewModel.uiState.value.statusMessageRes == messageRes) {
                viewModel.showMessage(null)
            }
        }
    }

    private fun checkCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
}
