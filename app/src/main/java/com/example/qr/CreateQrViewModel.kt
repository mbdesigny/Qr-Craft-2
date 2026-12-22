package com.example.qr

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ScanHistoryEntity
import com.example.data.ScanHistoryRepository
import com.example.data.ScanSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CreateQrUiState(
    val selectedType: QrType = QrType.URL,
    val form: QrFormState = QrFormState(),
    val style: QrStyleOptions = QrStyleOptions(),
    val buildResult: QrBuildResult = QrPayloadBuilder.build(QrType.URL, QrFormState()),
    val previewBitmap: Bitmap? = null,
    val logoBitmap: Bitmap? = null,
    val isGenerating: Boolean = false,
    val isSavedToHistory: Boolean = false
)

class CreateQrViewModel(
    private val repository: ScanHistoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateQrUiState())
    val uiState: StateFlow<CreateQrUiState> = _uiState.asStateFlow()

    private var generateJob: Job? = null

    fun selectType(type: QrType) {
        _uiState.update { state ->
            val result = QrPayloadBuilder.build(type, state.form)
            state.copy(
                selectedType = type,
                buildResult = result,
                isSavedToHistory = false
            )
        }
        regeneratePreview()
    }

    fun updateForm(transform: (QrFormState) -> QrFormState) {
        _uiState.update { state ->
            val updatedForm = transform(state.form)
            val result = QrPayloadBuilder.build(state.selectedType, updatedForm)
            state.copy(
                form = updatedForm,
                buildResult = result,
                isSavedToHistory = false
            )
        }
        regeneratePreview()
    }

    fun updateStyle(transform: (QrStyleOptions) -> QrStyleOptions) {
        _uiState.update { state ->
            state.copy(style = transform(state.style))
        }
        regeneratePreview()
    }

    fun setLogoBitmap(bitmap: Bitmap?) {
        _uiState.update { state ->
            state.copy(
                logoBitmap = bitmap,
                style = state.style.copy(hasLogo = bitmap != null)
            )
        }
        regeneratePreview()
    }

    fun saveCurrentToHistory() {
        val state = _uiState.value
        val success = state.buildResult as? QrBuildResult.Success ?: return
        if (state.isSavedToHistory) return

        _uiState.update { it.copy(isSavedToHistory = true) }
        viewModelScope.launch {
            repository.insert(
                ScanHistoryEntity(
                    rawValue = success.payload,
                    formatName = "QR CODE",
                    contentType = success.contentType.name,
                    source = ScanSource.GENERATED.name,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    private fun regeneratePreview() {
        generateJob?.cancel()
        val snapshot = _uiState.value
        val success = snapshot.buildResult as? QrBuildResult.Success

        if (success == null) {
            _uiState.update { it.copy(previewBitmap = null, isGenerating = false) }
            return
        }

        _uiState.update { it.copy(isGenerating = true) }
        generateJob = viewModelScope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                QrGenerator.generateBitmap(
                    payload = success.payload,
                    options = snapshot.style,
                    centerLogo = snapshot.logoBitmap
                )
            }
            _uiState.update { it.copy(previewBitmap = bitmap, isGenerating = false) }
        }
    }

    class Factory(
        private val repository: ScanHistoryRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CreateQrViewModel(repository) as T
        }
    }
}
