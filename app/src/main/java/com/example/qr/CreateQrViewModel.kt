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
    val style: QrStyleConfig = QrStyleConfig(),
    val logo: QrLogoSource = QrLogoSource.None,
    val buildResult: QrBuildResult = QrPayloadBuilder.build(QrType.URL, QrFormState()),
    val previewBitmap: Bitmap? = null,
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

    fun updateStyle(transform: (QrStyleConfig) -> QrStyleConfig) {
        _uiState.update { state ->
            state.copy(
                style = transform(state.style),
                isSavedToHistory = false
            )
        }
        regeneratePreview()
    }

    fun setLogo(source: QrLogoSource) {
        _uiState.update { state ->
            state.copy(
                logo = source,
                isSavedToHistory = false
            )
        }
        regeneratePreview()
    }

    fun saveCurrentToHistory() {
        val state = _uiState.value
        val success = state.buildResult as? QrBuildResult.Success ?: return
        if (state.isSavedToHistory) return

        val styleSummary = state.style.summaryLabel(hasLogo = state.logo !is QrLogoSource.None)
        _uiState.update { it.copy(isSavedToHistory = true) }
        viewModelScope.launch {
            repository.insert(
                ScanHistoryEntity(
                    rawValue = success.payload,
                    formatName = "QR CODE",
                    contentType = success.contentType.name,
                    source = ScanSource.GENERATED.name,
                    timestamp = System.currentTimeMillis(),
                    styleSummary = styleSummary
                )
            )
        }
    }

    /**
     * Renders full-resolution export bitmap (512px / 1024px / 2048px) on a background thread.
     * Forces an opaque background automatically when exporting JPG.
     */
    suspend fun buildExportBitmap(format: QrExportFormat): Bitmap? {
        val snapshot = _uiState.value
        val success = snapshot.buildResult as? QrBuildResult.Success ?: return null
        return withContext(Dispatchers.Default) {
            QrCustomRenderer.renderBitmap(
                payload = success.payload,
                config = snapshot.style,
                logo = snapshot.logo,
                forceOpaqueForJpg = (format == QrExportFormat.JPG)
            )
        }
    }

    /**
     * Generates pure editable SVG vector output directly from ZXing's ByteMatrix.
     */
    suspend fun buildExportSvg(): String? {
        val snapshot = _uiState.value
        val success = snapshot.buildResult as? QrBuildResult.Success ?: return null
        return withContext(Dispatchers.Default) {
            QrSvgExporter.generateSvg(
                payload = success.payload,
                config = snapshot.style,
                logo = snapshot.logo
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
            // Cap interactive preview bitmap to 768px for snappy responsiveness while keeping full export size
            val previewConfig = snapshot.style.copy(sizePx = snapshot.style.sizePx.coerceAtMost(768))
            val bitmap = withContext(Dispatchers.Default) {
                QrCustomRenderer.renderBitmap(
                    payload = success.payload,
                    config = previewConfig,
                    logo = snapshot.logo,
                    forceOpaqueForJpg = false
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
