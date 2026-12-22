package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.AppPreferences
import com.example.data.ScanContentType
import com.example.data.ScanHistoryEntity
import com.example.data.ScanHistoryRepository
import com.example.data.ThemeMode
import com.example.data.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryFilter {
    ALL,
    CREATED,
    URL,
    BARCODE,
    TEXT
}

class MainViewModel(
    private val repository: ScanHistoryRepository,
    private val preferences: AppPreferences
) : ViewModel() {

    val settings: StateFlow<UserSettings> = preferences.settings

    val scanCount: StateFlow<Int> = repository.scanCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val latestScan: StateFlow<ScanHistoryEntity?> = repository.latestScan
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allScans: StateFlow<List<ScanHistoryEntity>> = repository.allScans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeFilter = MutableStateFlow(HistoryFilter.ALL)
    val activeFilter: StateFlow<HistoryFilter> = _activeFilter.asStateFlow()

    val filteredScans: StateFlow<List<ScanHistoryEntity>> = combine(
        repository.allScans,
        _searchQuery,
        _activeFilter
    ) { scans, query, filter ->
        val trimmedQuery = query.trim()
        scans.filter { item ->
            val matchesFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.CREATED -> item.source == com.example.data.ScanSource.GENERATED.name
                HistoryFilter.URL -> item.contentType in setOf(
                    ScanContentType.URL.name,
                    ScanContentType.EMAIL.name,
                    ScanContentType.PHONE.name,
                    ScanContentType.GEO.name
                )
                HistoryFilter.BARCODE -> item.contentType == ScanContentType.BARCODE.name
                HistoryFilter.TEXT -> item.contentType in setOf(
                    ScanContentType.TEXT.name,
                    ScanContentType.WIFI.name
                )
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                item.rawValue.contains(trimmedQuery, ignoreCase = true) ||
                item.formatName.contains(trimmedQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: HistoryFilter) {
        _activeFilter.value = filter
    }

    fun deleteScan(id: Long) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearAll()
        }
    }

    fun setAllowLockScreenScan(enabled: Boolean) {
        preferences.setAllowLockScreenScan(enabled)
    }

    fun setSoundEnabled(enabled: Boolean) {
        preferences.setSoundEnabled(enabled)
    }

    fun setVibrationEnabled(enabled: Boolean) {
        preferences.setVibrationEnabled(enabled)
    }

    fun setAutoSaveHistory(enabled: Boolean) {
        preferences.setAutoSaveHistory(enabled)
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    fun setLanguage(language: AppLanguage) {
        preferences.setLanguage(language)
    }

    class Factory(
        private val repository: ScanHistoryRepository,
        private val preferences: AppPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, preferences) as T
        }
    }
}
