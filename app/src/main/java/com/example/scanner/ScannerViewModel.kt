package com.example.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppPreferences
import com.example.data.ScanHistoryEntity
import com.example.data.ScanHistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScannerUiState(
    val detectedCode: DetectedCode? = null,
    val isSavedToHistory: Boolean = false,
    val isTorchEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val isScanningImage: Boolean = false,
    val isCameraUnavailable: Boolean = false,
    val isDeviceLocked: Boolean = false,
    val statusMessageRes: Int? = null
)

class ScannerViewModel(
    private val repository: ScanHistoryRepository,
    private val preferences: AppPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun updateLockState(isLocked: Boolean) {
        _uiState.update { it.copy(isDeviceLocked = isLocked) }
    }

    fun updateFlashAvailability(hasFlash: Boolean) {
        _uiState.update { it.copy(hasFlashUnit = hasFlash) }
    }

    fun setTorchEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isTorchEnabled = enabled) }
    }

    fun setScanningImage(scanning: Boolean) {
        _uiState.update { it.copy(isScanningImage = scanning) }
    }

    fun setCameraUnavailable(unavailable: Boolean) {
        _uiState.update { it.copy(isCameraUnavailable = unavailable) }
    }

    fun showMessage(messageRes: Int?) {
        _uiState.update { it.copy(statusMessageRes = messageRes) }
    }

    fun onCodeDetected(code: DetectedCode, isDeviceLocked: Boolean) {
        val shouldAutoSave = preferences.autoSaveHistory && !isDeviceLocked
        _uiState.update {
            it.copy(
                detectedCode = code,
                isSavedToHistory = shouldAutoSave,
                isDeviceLocked = isDeviceLocked,
                isScanningImage = false,
                statusMessageRes = null
            )
        }
        if (shouldAutoSave) {
            persistCode(code)
        }
    }

    fun saveCurrentCodeManually() {
        val code = _uiState.value.detectedCode ?: return
        if (_uiState.value.isSavedToHistory) return
        _uiState.update { it.copy(isSavedToHistory = true) }
        persistCode(code)
    }

    fun clearDetectedCode() {
        _uiState.update {
            it.copy(
                detectedCode = null,
                isSavedToHistory = false,
                statusMessageRes = null
            )
        }
    }

    private fun persistCode(code: DetectedCode) {
        viewModelScope.launch {
            repository.insert(
                ScanHistoryEntity(
                    rawValue = code.rawValue,
                    formatName = code.formatName,
                    contentType = code.contentType.name,
                    source = code.source.name,
                    timestamp = code.timestamp
                )
            )
        }
    }

    class Factory(
        private val repository: ScanHistoryRepository,
        private val preferences: AppPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(repository, preferences) as T
        }
    }
}
