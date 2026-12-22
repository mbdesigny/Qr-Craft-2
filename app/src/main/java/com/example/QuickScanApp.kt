package com.example

import android.app.Application
import com.example.data.AppPreferences
import com.example.data.QuickScanDatabase
import com.example.data.ScanHistoryRepository

class QuickScanApp : Application() {
    val preferences: AppPreferences by lazy { AppPreferences(this) }
    val database: QuickScanDatabase by lazy { QuickScanDatabase.getInstance(this) }
    val repository: ScanHistoryRepository by lazy { ScanHistoryRepository(database.scanHistoryDao()) }

    override fun onCreate() {
        super.onCreate()
        ScanQuickTileService.requestTileUpdate(this)
    }
}
