package com.example.qr

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.ScanActionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CreateQrScreen(
    viewModel: CreateQrViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var isExporting by remember { mutableStateOf(false) }

    // OpenDocument launcher for SVG / PNG / JPG logo selection (zero storage permissions)
    val logoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    QrLogoAssets.loadFromUri(context, uri)
                }
                when (result) {
                    is LogoLoadResult.Success -> viewModel.setLogo(result.source)
                    is LogoLoadResult.Error -> {
                        Toast.makeText(context, result.messageRes, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // Helper for SAF "Save As" callback
    fun writeToChosenUri(uri: Uri?, format: QrExportFormat) {
        if (uri == null) return
        scope.launch {
            isExporting = true
            val ok = try {
                if (format == QrExportFormat.SVG) {
                    val svg = viewModel.buildExportSvg()
                    if (svg != null) {
                        withContext(Dispatchers.IO) {
                            QrExportHelper.writePayloadToUri(context, uri, format, svgContent = svg)
                        }
                    } else false
                } else {
                    val bmp = viewModel.buildExportBitmap(format)
                    if (bmp != null) {
                        withContext(Dispatchers.IO) {
                            QrExportHelper.writePayloadToUri(context, uri, format, bitmap = bmp)
                        }
                    } else false
                }
            } finally {
                isExporting = false
            }
            Toast.makeText(
                context,
                if (ok) R.string.qr_saved_as_ok else R.string.qr_saved_as_fail,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Typed CreateDocument launchers so each format advertises the exact MIME type
    val saveAsPngLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(QrExportFormat.PNG.mimeType)
    ) { uri -> writeToChosenUri(uri, QrExportFormat.PNG) }

    val saveAsJpgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(QrExportFormat.JPG.mimeType)
    ) { uri -> writeToChosenUri(uri, QrExportFormat.JPG) }

    val saveAsSvgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(QrExportFormat.SVG.mimeType)
    ) { uri -> writeToChosenUri(uri, QrExportFormat.SVG) }

    val contrast = remember(
        state.style.foregroundArgb,
        state.style.secondaryForegroundArgb,
        state.style.gradientMode,
        state.style.backgroundArgb,
        state.style.transparentBackground
    ) {
        QrCustomRenderer.contrastRatio(state.style)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.qr_screen_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.qr_screen_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Horizontal QR Type selector chips (all 14 formats)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QrType.entries.forEach { qrType ->
                        FilterChip(
                            selected = state.selectedType == qrType,
                            onClick = { viewModel.selectType(qrType) },
                            leadingIcon = {
                                Icon(
                                    imageVector = qrType.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(stringResource(qrType.labelRes)) },
                            modifier = Modifier.testTag("qr_type_${qrType.name.lowercase()}")
                        )
                    }
                }
            }

            // Dynamic form fields card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QrDynamicFormFields(
                            type = state.selectedType,
                            form = state.form,
                            onFormChange = viewModel::updateForm
                        )

                        when (val result = state.buildResult) {
                            is QrBuildResult.Empty -> {
                                Text(
                                    text = stringResource(result.hintRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            is QrBuildResult.Invalid -> {
                                Text(
                                    text = stringResource(result.errorRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            is QrBuildResult.Success -> Unit
                        }
                    }
                }
            }

            // Live QR preview & export actions
            item {
                val success = state.buildResult as? QrBuildResult.Success
                val activeFormat = state.style.exportFormat
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Preview box with subtle checkerboard when transparent background is active
                        val hasCaption = state.style.caption.isNotBlank()
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (success != null && !state.style.transparentBackground) {
                                Color(state.style.backgroundArgb)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .aspectRatio(if (hasCaption) 0.90f else 1f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (success != null && state.style.transparentBackground) {
                                    CheckerboardBackdrop(modifier = Modifier.fillMaxSize())
                                }
                                val bmp = state.previewBitmap
                                when {
                                    state.isGenerating && bmp == null -> CircularProgressIndicator()
                                    bmp != null && success != null -> {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = stringResource(R.string.qr_screen_title),
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(8.dp)
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            imageVector = Icons.Filled.QrCode2,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                            modifier = Modifier.size(72.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Contrast warning if low
                        if (contrast < 3.5) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.qr_low_contrast_warn),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Export buttons: Quick Save (MediaStore) + Share + Save As + Save to History
                        if (success != null && state.previewBitmap != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    enabled = !isExporting,
                                    onClick = {
                                        scope.launch {
                                            isExporting = true
                                            val saved = try {
                                                if (activeFormat == QrExportFormat.SVG) {
                                                    val svg = viewModel.buildExportSvg()
                                                    if (svg != null) {
                                                        withContext(Dispatchers.IO) {
                                                            QrExportHelper.saveToMediaStore(
                                                                context = context,
                                                                format = activeFormat,
                                                                fileTag = success.fileTag,
                                                                svgContent = svg
                                                            )
                                                        }
                                                    } else false
                                                } else {
                                                    val bmp = viewModel.buildExportBitmap(activeFormat)
                                                    if (bmp != null) {
                                                        withContext(Dispatchers.IO) {
                                                            QrExportHelper.saveToMediaStore(
                                                                context = context,
                                                                format = activeFormat,
                                                                fileTag = success.fileTag,
                                                                bitmap = bmp
                                                            )
                                                        }
                                                    } else false
                                                }
                                            } finally {
                                                isExporting = false
                                            }
                                            val okRes = when (activeFormat) {
                                                QrExportFormat.PNG -> R.string.qr_saved_png_ok
                                                QrExportFormat.JPG -> R.string.qr_saved_jpg_ok
                                                QrExportFormat.SVG -> R.string.qr_saved_svg_ok
                                            }
                                            Toast.makeText(
                                                context,
                                                if (saved) okRes else R.string.qr_saved_gallery_fail,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("qr_save_gallery_button")
                                ) {
                                    if (isExporting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.qr_action_save_format, activeFormat.label), maxLines = 1)
                                }

                                FilledTonalButton(
                                    enabled = !isExporting,
                                    onClick = {
                                        scope.launch {
                                            isExporting = true
                                            val ok = try {
                                                if (activeFormat == QrExportFormat.SVG) {
                                                    val svg = viewModel.buildExportSvg()
                                                    if (svg != null) {
                                                        withContext(Dispatchers.IO) {
                                                            QrExportHelper.shareExport(
                                                                context = context,
                                                                format = activeFormat,
                                                                fileTag = success.fileTag,
                                                                svgContent = svg
                                                            )
                                                        }
                                                    } else false
                                                } else {
                                                    val bmp = viewModel.buildExportBitmap(activeFormat)
                                                    if (bmp != null) {
                                                        withContext(Dispatchers.IO) {
                                                            QrExportHelper.shareExport(
                                                                context = context,
                                                                format = activeFormat,
                                                                fileTag = success.fileTag,
                                                                bitmap = bmp
                                                            )
                                                        }
                                                    } else false
                                                }
                                            } finally {
                                                isExporting = false
                                            }
                                            if (!ok) {
                                                Toast.makeText(context, R.string.qr_share_fail, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("qr_share_button")
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.qr_action_share), maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    enabled = !isExporting,
                                    onClick = {
                                        val suggested = QrExportHelper.suggestedFileName(success.fileTag, activeFormat)
                                        when (activeFormat) {
                                            QrExportFormat.PNG -> saveAsPngLauncher.launch(suggested)
                                            QrExportFormat.JPG -> saveAsJpgLauncher.launch(suggested)
                                            QrExportFormat.SVG -> saveAsSvgLauncher.launch(suggested)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("qr_save_as_button")
                                ) {
                                    Icon(Icons.Filled.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.qr_action_save_as), maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = {
                                        viewModel.saveCurrentToHistory()
                                        Toast.makeText(context, R.string.result_saved_toast, Toast.LENGTH_SHORT).show()
                                    },
                                    enabled = !state.isSavedToHistory,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("qr_save_history_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.isSavedToHistory) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        stringResource(
                                            if (state.isSavedToHistory) R.string.qr_action_saved_history
                                            else R.string.qr_action_save_history
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Full tabbed customization editor (Shapes, Colors, Frame, Logo, Export)
            item {
                QrStyleEditor(
                    style = state.style,
                    logo = state.logo,
                    onStyleChange = viewModel::updateStyle,
                    onSelectBuiltInIcon = { icon -> viewModel.setLogo(QrLogoSource.BuiltIn(icon)) },
                    onUploadLogoClick = {
                        logoPicker.launch(arrayOf("image/svg+xml", "image/png", "image/jpeg"))
                    },
                    onRemoveLogo = { viewModel.setLogo(QrLogoSource.None) }
                )
            }

            // Encoded payload preview card
            val successPayload = (state.buildResult as? QrBuildResult.Success)?.payload
            if (successPayload != null) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.qr_preview_payload),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                IconButton(
                                    onClick = { ScanActionHelper.copyToClipboard(context, successPayload) },
                                    modifier = Modifier.testTag("qr_copy_payload_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = stringResource(R.string.result_action_copy),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            SelectionContainer {
                                Text(
                                    text = successPayload,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CheckerboardBackdrop(modifier: Modifier = Modifier) {
    val light = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    val dark = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    Canvas(modifier = modifier) {
        val cell = 12.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}
