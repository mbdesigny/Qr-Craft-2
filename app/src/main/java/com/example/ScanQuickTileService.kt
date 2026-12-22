package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.util.LocaleHelper

/**
 * Independent, persistent Quick Settings TileService hardened for Android 12 (API 31)
 * and MIUI 14 background/lock-screen execution policies.
 */
class ScanQuickTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileState()
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        // Do not call requestListeningState() after removal to avoid noisy MIUI background wakes.
    }

    override fun onClick() {
        super.onClick()
        val app = application as? QuickScanApp
        val allowLockScreen = app?.preferences?.allowLockScreenScan ?: true

        if (isLocked && !allowLockScreen) {
            runCatching {
                unlockAndRun { launchScanner(launchedWhileLocked = false) }
            }.onFailure { error ->
                Log.w(TAG, "unlockAndRun failed, retrying direct launch", error)
                launchScanner(launchedWhileLocked = isLocked)
            }
        } else {
            launchScanner(launchedWhileLocked = isLocked)
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchScanner(launchedWhileLocked: Boolean) {
        val intent = Intent(this, ScannerActivity::class.java).apply {
            action = ACTION_SCAN_FROM_TILE
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(EXTRA_FROM_TILE, true)
            putExtra(EXTRA_LAUNCHED_LOCKED, launchedWhileLocked)
        }

        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    TILE_REQUEST_CODE,
                    intent,
                    pendingFlags
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                // Android 12/13 (API 31-33) and older require the Intent overload.
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }.onFailure { error ->
            Log.e(TAG, "Failed to launch ScannerActivity from Quick Settings Tile", error)
            // Fallback via PendingIntent.send() in case MIUI restricts the collapse path
            runCatching {
                PendingIntent.getActivity(
                    this,
                    TILE_REQUEST_CODE,
                    intent,
                    pendingFlags
                ).send()
            }.onFailure { fallbackError ->
                Log.e(TAG, "PendingIntent fallback launch also failed", fallbackError)
            }
        }
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val app = application as? QuickScanApp
        val localizedContext = app?.let {
            LocaleHelper.wrapContext(this, it.preferences.currentLanguage)
        } ?: this

        val hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val allowLockScreen = app?.preferences?.allowLockScreenScan ?: true

        runCatching {
            tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_scan)
            tile.label = localizedContext.getString(R.string.tile_label)
            tile.state = if (hasCameraPermission) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = when {
                    !hasCameraPermission -> localizedContext.getString(R.string.tile_subtitle_permission)
                    allowLockScreen -> localizedContext.getString(R.string.tile_subtitle_locked)
                    else -> localizedContext.getString(R.string.tile_subtitle_ready)
                }
            }
            tile.updateTile()
        }.onFailure { error ->
            Log.w(TAG, "Unable to update Quick Settings tile state", error)
        }
    }

    companion object {
        private const val TAG = "ScanQuickTileService"
        const val ACTION_SCAN_FROM_TILE = "com.bymusta.qrcraft.action.SCAN_FROM_TILE"
        const val EXTRA_FROM_TILE = "extra_from_tile"
        const val EXTRA_LAUNCHED_LOCKED = "extra_launched_locked"
        private const val TILE_REQUEST_CODE = 4201

        /**
         * Safely requests the system to rebind and refresh ScanQuickTileService.
         * Guards against MIUI 14 background restrictions and binder failures.
         */
        fun requestTileUpdate(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    requestListeningState(
                        context.applicationContext,
                        ComponentName(context.applicationContext, ScanQuickTileService::class.java)
                    )
                }.onFailure { error ->
                    Log.w(TAG, "requestListeningState ignored by system", error)
                }
            }
        }
    }
}
