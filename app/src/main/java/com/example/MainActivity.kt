package com.example

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppLanguage
import com.example.data.ThemeMode
import com.example.qr.CreateQrScreen
import com.example.qr.CreateQrViewModel
import com.example.ui.HistoryScreen
import com.example.ui.HomeScreen
import com.example.ui.MainViewModel
import com.example.ui.MiuiPermissionsScreen
import com.example.ui.SettingsScreen
import com.example.ui.theme.QuickScanTheme
import com.example.util.LocaleHelper
import com.example.util.ScanActionHelper

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(R.string.nav_home, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_home_tab"),
    CREATE(R.string.nav_create, Icons.Filled.QrCode2, Icons.Outlined.QrCode2, "nav_create_tab"),
    HISTORY(R.string.nav_history, Icons.Filled.History, Icons.Outlined.History, "nav_history_tab"),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings_tab")
}

class MainActivity : ComponentActivity() {

    private val app by lazy { application as QuickScanApp }
    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(app.repository, app.preferences)
    }
    private val createQrViewModel: CreateQrViewModel by viewModels {
        CreateQrViewModel.Factory(app.repository)
    }

    private var hasCameraPermission by mutableStateOf(false)
    private var showManualTileGuide by mutableStateOf(false)

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        ScanQuickTileService.requestTileUpdate(this)
    }

    override fun attachBaseContext(newBase: Context) {
        val appRef = newBase.applicationContext as? QuickScanApp
        val language = appRef?.preferences?.currentLanguage
        super.attachBaseContext(if (language != null) LocaleHelper.wrapContext(newBase, language) else newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb())
        )
        super.onCreate(savedInstanceState)

        hasCameraPermission = checkCameraPermission()
        ScanQuickTileService.requestTileUpdate(this)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val scanCount by viewModel.scanCount.collectAsStateWithLifecycle()
            val latestScan by viewModel.latestScan.collectAsStateWithLifecycle()
            val filteredScans by viewModel.filteredScans.collectAsStateWithLifecycle()
            val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
            val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()

            var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
            var showMiuiScreen by rememberSaveable { mutableStateOf(false) }

            val layoutDirection = when (settings.language) {
                AppLanguage.ARABIC -> LayoutDirection.Rtl
                AppLanguage.ENGLISH -> LayoutDirection.Ltr
                AppLanguage.SYSTEM -> LocalLayoutDirection.current
            }

            if (currentTab != AppTab.HOME && !showMiuiScreen) {
                BackHandler { currentTab = AppTab.HOME }
            }

            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                QuickScanTheme(themeMode = settings.themeMode) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp

                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            floatingActionButton = {
                                if (!useRail && currentTab != AppTab.SETTINGS && currentTab != AppTab.CREATE) {
                                    FloatingActionButton(
                                        onClick = { launchScanner() },
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.testTag("fab_scan_now")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.QrCodeScanner,
                                            contentDescription = stringResource(R.string.home_scan_now)
                                        )
                                    }
                                }
                            },
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ) {
                                        AppTab.entries.forEach { tab ->
                                            val selected = currentTab == tab
                                            NavigationBarItem(
                                                selected = selected && !showMiuiScreen,
                                                onClick = {
                                                    showMiuiScreen = false
                                                    currentTab = tab
                                                },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = stringResource(tab.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(tab.labelRes)) },
                                                modifier = Modifier.testTag(tab.testTag)
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (useRail) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        header = {
                                            FloatingActionButton(
                                                onClick = { launchScanner() },
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.QrCodeScanner,
                                                    contentDescription = stringResource(R.string.home_scan_now)
                                                )
                                            }
                                        }
                                    ) {
                                        Spacer(modifier = Modifier.weight(1f))
                                        AppTab.entries.forEach { tab ->
                                            val selected = currentTab == tab
                                            NavigationRailItem(
                                                selected = selected && !showMiuiScreen,
                                                onClick = {
                                                    showMiuiScreen = false
                                                    currentTab = tab
                                                },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = stringResource(tab.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(tab.labelRes)) },
                                                modifier = Modifier.testTag(tab.testTag)
                                            )
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }

                                Box(modifier = Modifier.weight(1f)) {
                                    if (showMiuiScreen) {
                                        MiuiPermissionsScreen(
                                            hasCameraPermission = hasCameraPermission,
                                            allowLockScreenScan = settings.allowLockScreenScan,
                                            onRequestCameraPermission = {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            },
                                            onAllowLockScreenChange = { enabled ->
                                                viewModel.setAllowLockScreenScan(enabled)
                                                ScanQuickTileService.requestTileUpdate(this@MainActivity)
                                            },
                                            onBack = { showMiuiScreen = false }
                                        )
                                    } else Crossfade(targetState = currentTab, label = "tab_crossfade") { tab ->
                                        when (tab) {
                                            AppTab.HOME -> HomeScreen(
                                                settings = settings,
                                                hasCameraPermission = hasCameraPermission,
                                                scanCount = scanCount,
                                                latestScan = latestScan,
                                                onScanNow = { launchScanner() },
                                                onCreateQr = { currentTab = AppTab.CREATE },
                                                onAddTile = { requestAddQuickSettingsTile() },
                                                onRefreshTile = {
                                                    ScanQuickTileService.requestTileUpdate(this@MainActivity)
                                                    Toast.makeText(
                                                        this@MainActivity,
                                                        R.string.home_tile_refreshed,
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                onRequestPermission = {
                                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                                },
                                                onToggleLockScreen = {
                                                    viewModel.setAllowLockScreenScan(!settings.allowLockScreenScan)
                                                    ScanQuickTileService.requestTileUpdate(this@MainActivity)
                                                },
                                                onOpenMiuiSetup = { showMiuiScreen = true },
                                                onOpenHistory = { currentTab = AppTab.HISTORY },
                                                onCopyText = { text ->
                                                    ScanActionHelper.copyToClipboard(this@MainActivity, text)
                                                }
                                            )

                                            AppTab.CREATE -> CreateQrScreen(
                                                viewModel = createQrViewModel
                                            )

                                            AppTab.HISTORY -> HistoryScreen(
                                                scans = filteredScans,
                                                totalCount = scanCount,
                                                searchQuery = searchQuery,
                                                activeFilter = activeFilter,
                                                onSearchQueryChange = viewModel::setSearchQuery,
                                                onFilterChange = viewModel::setFilter,
                                                onOpenScan = { type, value ->
                                                    ScanActionHelper.openContent(this@MainActivity, type, value)
                                                },
                                                onCopyScan = { value ->
                                                    ScanActionHelper.copyToClipboard(this@MainActivity, value)
                                                },
                                                onShareScan = { value ->
                                                    ScanActionHelper.shareText(this@MainActivity, value)
                                                },
                                                onDeleteScan = viewModel::deleteScan,
                                                onClearAll = viewModel::clearHistory
                                            )

                                            AppTab.SETTINGS -> SettingsScreen(
                                                settings = settings,
                                                onAllowLockScreenChange = { enabled ->
                                                    viewModel.setAllowLockScreenScan(enabled)
                                                    ScanQuickTileService.requestTileUpdate(this@MainActivity)
                                                },
                                                onSoundChange = viewModel::setSoundEnabled,
                                                onVibrationChange = viewModel::setVibrationEnabled,
                                                onAutoSaveChange = viewModel::setAutoSaveHistory,
                                                onThemeModeChange = { mode: ThemeMode ->
                                                    viewModel.setThemeMode(mode)
                                                },
                                                onLanguageChange = { newLang ->
                                                    if (newLang != settings.language) {
                                                        viewModel.setLanguage(newLang)
                                                        ScanQuickTileService.requestTileUpdate(this@MainActivity)
                                                        recreate()
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (showManualTileGuide) {
                            AlertDialog(
                                onDismissRequest = { showManualTileGuide = false },
                                title = { Text(stringResource(R.string.home_tile_manual_guide_title)) },
                                text = { Text(stringResource(R.string.home_tile_manual_guide_body)) },
                                confirmButton = {
                                    TextButton(onClick = { showManualTileGuide = false }) {
                                        Text(stringResource(android.R.string.ok))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasCameraPermission = checkCameraPermission()
        ScanQuickTileService.requestTileUpdate(this)
    }

    private fun launchScanner() {
        startActivity(Intent(this, ScannerActivity::class.java))
    }

    private fun checkCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = getSystemService(StatusBarManager::class.java)
            if (statusBarManager != null) {
                val componentName = ComponentName(this, ScanQuickTileService::class.java)
                val icon = Icon.createWithResource(this, R.drawable.ic_qs_scan)
                statusBarManager.requestAddTileService(
                    componentName,
                    getString(R.string.tile_label),
                    icon,
                    ContextCompat.getMainExecutor(this)
                ) { resultCode ->
                    when (resultCode) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> {
                            Toast.makeText(this, R.string.home_tile_added, Toast.LENGTH_SHORT).show()
                        }
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                            Toast.makeText(this, R.string.home_tile_already_added, Toast.LENGTH_SHORT).show()
                        }
                        else -> {
                            showManualTileGuide = true
                        }
                    }
                }
                return
            }
        }
        showManualTileGuide = true
    }
}
