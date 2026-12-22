package com.example.data

import kotlinx.coroutines.flow.Flow

class ScanHistoryRepository(private val dao: ScanHistoryDao) {
    val allScans: Flow<List<ScanHistoryEntity>> = dao.getAllScans()
    val latestScan: Flow<ScanHistoryEntity?> = dao.getLatestScan()
    val scanCount: Flow<Int> = dao.getScanCount()

    suspend fun insert(scan: ScanHistoryEntity): Long = dao.insertScan(scan)

    suspend fun deleteById(id: Long) = dao.deleteScanById(id)

    suspend fun clearAll() = dao.clearAllScans()
}
