package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ScanSource {
    CAMERA,
    GALLERY,
    GENERATED
}

enum class ScanContentType {
    URL,
    EMAIL,
    PHONE,
    WIFI,
    GEO,
    BARCODE,
    TEXT
}

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rawValue: String,
    val formatName: String,
    val contentType: String,
    val source: String,
    val timestamp: Long = System.currentTimeMillis(),
    val styleSummary: String = ""
)
