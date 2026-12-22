package com.example.qr

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.roundToInt

private enum class StyleEditorTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    SHAPES(R.string.qr_tab_shapes, Icons.Filled.GridView),
    COLORS(R.string.qr_tab_colors, Icons.Filled.Palette),
    FRAME(R.string.qr_tab_frame, Icons.Filled.CropFree),
    LOGO(R.string.qr_tab_logo, Icons.Filled.Stars),
    EXPORT(R.string.qr_tab_export, Icons.Filled.Download)
}

@Composable
fun QrStyleEditor(
    style: QrStyleConfig,
    logo: QrLogoSource,
    onStyleChange: ((QrStyleConfig) -> QrStyleConfig) -> Unit,
    onSelectBuiltInIcon: (QrBuiltInIcon) -> Unit,
    onUploadLogoClick: () -> Unit,
    onRemoveLogo: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(StyleEditorTab.SHAPES) }
    val hasLogo = logo !is QrLogoSource.None
    val effectiveEcc = style.effectiveEcc(hasLogo)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.qr_customize_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Tab selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StyleEditorTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        leadingIcon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(stringResource(tab.labelRes)) },
                        modifier = Modifier.testTag("qr_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (activeTab) {
                StyleEditorTab.SHAPES -> ShapesSection(style = style, onStyleChange = onStyleChange)
                StyleEditorTab.COLORS -> ColorsSection(style = style, onStyleChange = onStyleChange)
                StyleEditorTab.FRAME -> FrameSection(style = style, onStyleChange = onStyleChange)
                StyleEditorTab.LOGO -> LogoSection(
                    style = style,
                    logo = logo,
                    onStyleChange = onStyleChange,
                    onSelectBuiltInIcon = onSelectBuiltInIcon,
                    onUploadLogoClick = onUploadLogoClick,
                    onRemoveLogo = onRemoveLogo
                )
                StyleEditorTab.EXPORT -> ExportSection(
                    style = style,
                    hasLogo = hasLogo,
                    effectiveEcc = effectiveEcc,
                    onStyleChange = onStyleChange
                )
            }
        }
    }
}

@Composable
private fun ShapesSection(
    style: QrStyleConfig,
    onStyleChange: ((QrStyleConfig) -> QrStyleConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionLabel(R.string.qr_module_shape_label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QrModuleShape.entries.forEach { shape ->
                FilterChip(
                    selected = style.moduleShape == shape,
                    onClick = { onStyleChange { it.copy(moduleShape = shape) } },
                    label = { Text(stringResource(shape.labelRes)) },
                    modifier = Modifier.testTag("qr_module_${shape.name.lowercase()}")
                )
            }
        }

        SectionLabel(R.string.qr_finder_frame_label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QrFinderFrameShape.entries.forEach { frame ->
                FilterChip(
                    selected = style.finderFrameShape == frame,
                    onClick = { onStyleChange { it.copy(finderFrameShape = frame) } },
                    label = { Text(stringResource(frame.labelRes)) },
                    modifier = Modifier.testTag("qr_finder_frame_${frame.name.lowercase()}")
                )
            }
        }

        SectionLabel(R.string.qr_finder_pupil_label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QrFinderPupilShape.entries.forEach { pupil ->
                FilterChip(
                    selected = style.finderPupilShape == pupil,
                    onClick = { onStyleChange { it.copy(finderPupilShape = pupil) } },
                    label = { Text(stringResource(pupil.labelRes)) },
                    modifier = Modifier.testTag("qr_finder_pupil_${pupil.name.lowercase()}")
                )
            }
        }

        ToggleRow(
            title = stringResource(R.string.qr_alignment_follow_label),
            subtitle = stringResource(R.string.qr_alignment_follow_desc),
            checked = style.alignmentFollowsModule,
            testTag = "qr_alignment_follow_switch",
            onCheckedChange = { checked -> onStyleChange { it.copy(alignmentFollowsModule = checked) } }
        )

        ToggleRow(
            title = stringResource(R.string.qr_timing_dots_label),
            subtitle = stringResource(R.string.qr_timing_dots_desc),
            checked = style.timingAsDots,
            testTag = "qr_timing_dots_switch",
            onCheckedChange = { checked -> onStyleChange { it.copy(timingAsDots = checked) } }
        )
    }
}

@Composable
private fun ColorsSection(
    style: QrStyleConfig,
    onStyleChange: ((QrStyleConfig) -> QrStyleConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionLabel(R.string.qr_grad_mode_label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QrGradientMode.entries.forEach { mode ->
                FilterChip(
                    selected = style.gradientMode == mode,
                    onClick = { onStyleChange { it.copy(gradientMode = mode) } },
                    label = { Text(stringResource(mode.labelRes)) },
                    modifier = Modifier.testTag("qr_grad_${mode.name.lowercase()}")
                )
            }
        }

        SectionLabel(R.string.qr_fg_color_label)
        SwatchRow(
            swatches = QrSwatch.FOREGROUNDS,
            selectedArgb = style.foregroundArgb,
            tagPrefix = "qr_fg",
            onSelect = { argb -> onStyleChange { it.copy(foregroundArgb = argb) } }
        )

        if (style.gradientMode != QrGradientMode.SOLID) {
            SectionLabel(R.string.qr_grad_secondary_label)
            SwatchRow(
                swatches = QrSwatch.FOREGROUNDS,
                selectedArgb = style.secondaryForegroundArgb,
                tagPrefix = "qr_fg2",
                onSelect = { argb -> onStyleChange { it.copy(secondaryForegroundArgb = argb) } }
            )

            if (style.gradientMode == QrGradientMode.LINEAR) {
                LabeledSlider(
                    label = stringResource(R.string.qr_grad_angle_label),
                    valueText = "${style.gradientAngleDeg.roundToInt()}°",
                    value = style.gradientAngleDeg,
                    valueRange = 0f..360f,
                    onValueChange = { deg -> onStyleChange { it.copy(gradientAngleDeg = deg) } }
                )
            }
        }

        ToggleRow(
            title = stringResource(R.string.qr_custom_finder_colors),
            subtitle = stringResource(R.string.qr_custom_finder_colors_desc),
            checked = style.customFinderColorEnabled,
            testTag = "qr_custom_finder_switch",
            onCheckedChange = { checked -> onStyleChange { it.copy(customFinderColorEnabled = checked) } }
        )

        if (style.customFinderColorEnabled) {
            SectionLabel(R.string.qr_finder_frame_color_label)
            SwatchRow(
                swatches = QrSwatch.FOREGROUNDS,
                selectedArgb = style.finderFrameArgb,
                tagPrefix = "qr_ff_color",
                onSelect = { argb -> onStyleChange { it.copy(finderFrameArgb = argb) } }
            )
            SectionLabel(R.string.qr_finder_pupil_color_label)
            SwatchRow(
                swatches = QrSwatch.FOREGROUNDS,
                selectedArgb = style.finderPupilArgb,
                tagPrefix = "qr_fp_color",
                onSelect = { argb -> onStyleChange { it.copy(finderPupilArgb = argb) } }
            )
        }

        ToggleRow(
            title = stringResource(R.string.qr_transparent_bg_label),
            subtitle = stringResource(R.string.qr_transparent_bg_desc),
            checked = style.transparentBackground,
            testTag = "qr_transparent_bg_switch",
            onCheckedChange = { checked -> onStyleChange { it.copy(transparentBackground = checked) } }
        )

        if (style.transparentBackground && style.exportFormat == QrExportFormat.JPG) {
            Text(
                text = stringResource(R.string.qr_transparent_jpg_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        if (!style.transparentBackground) {
            SectionLabel(R.string.qr_bg_color_label)
            SwatchRow(
                swatches = QrSwatch.BACKGROUNDS,
                selectedArgb = style.backgroundArgb,
                tagPrefix = "qr_bg",
                onSelect = { argb -> onStyleChange { it.copy(backgroundArgb = argb) } }
            )
        }
    }
}

@Composable
private fun FrameSection(
    style: QrStyleConfig,
    onStyleChange: ((QrStyleConfig) -> QrStyleConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ToggleRow(
            title = stringResource(R.string.qr_outer_frame_label),
            subtitle = stringResource(R.string.qr_outer_frame_desc),
            checked = style.showOuterFrame,
            testTag = "qr_outer_frame_switch",
            onCheckedChange = { checked -> onStyleChange { it.copy(showOuterFrame = checked) } }
        )

        if (style.showOuterFrame) {
            SectionLabel(R.string.qr_outer_frame_color_label)
            SwatchRow(
                swatches = QrSwatch.FOREGROUNDS,
                selectedArgb = style.outerFrameColorArgb,
                tagPrefix = "qr_frame_color",
                onSelect = { argb -> onStyleChange { it.copy(outerFrameColorArgb = argb) } }
            )
        }

        Column {
            LabeledSlider(
                label = stringResource(R.string.qr_margin_label),
                valueText = "${style.safeQuietZone}",
                value = style.safeQuietZone.toFloat(),
                valueRange = 4f..8f,
                steps = 3,
                onValueChange = { v -> onStyleChange { it.copy(quietZoneModules = v.roundToInt()) } }
            )
            Text(
                text = stringResource(R.string.qr_quiet_zone_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OutlinedTextField(
            value = style.caption,
            onValueChange = { text -> onStyleChange { it.copy(caption = text.take(36)) } },
            label = { Text(stringResource(R.string.qr_caption_label)) },
            placeholder = { Text(stringResource(R.string.qr_caption_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("qr_caption_input")
        )
    }
}

@Composable
private fun LogoSection(
    style: QrStyleConfig,
    logo: QrLogoSource,
    onStyleChange: ((QrStyleConfig) -> QrStyleConfig) -> Unit,
    onSelectBuiltInIcon: (QrBuiltInIcon) -> Unit,
    onUploadLogoClick: () -> Unit,
    onRemoveLogo: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionLabel(R.string.qr_logo_builtin_label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QrBuiltInIcon.entries.forEach { builtIn ->
                val selected = (logo as? QrLogoSource.BuiltIn)?.icon == builtIn
                FilterChip(
                    selected = selected,
                    onClick = { onSelectBuiltInIcon(builtIn) },
                    leadingIcon = {
                        Icon(
                            imageVector = builtIn.composeIcon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text(stringResource(builtIn.labelRes)) },
                    modifier = Modifier.testTag("qr_builtin_${builtIn.id}")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onUploadLogoClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("qr_pick_logo_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.qr_logo_upload_button), maxLines = 1)
            }
            if (logo !is QrLogoSource.None) {
                IconButton(
                    onClick = onRemoveLogo,
                    modifier = Modifier.testTag("qr_remove_logo_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.qr_logo_remove),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (logo !is QrLogoSource.None) {
            val activeName = when (logo) {
                is QrLogoSource.BuiltIn -> stringResource(logo.icon.labelRes)
                is QrLogoSource.UploadedSvg -> logo.fileName
                is QrLogoSource.UploadedRaster -> logo.fileName
                is QrLogoSource.None -> ""
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            ) {
                Text(
                    text = stringResource(R.string.qr_logo_active_label, activeName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            SectionLabel(R.string.qr_logo_mask_label)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QrLogoMaskShape.entries.forEach { mask ->
                    FilterChip(
                        selected = style.logoMaskShape == mask,
                        onClick = { onStyleChange { it.copy(logoMaskShape = mask) } },
                        label = { Text(stringResource(mask.labelRes)) },
                        modifier = Modifier.testTag("qr_logo_mask_${mask.name.lowercase()}")
                    )
                }
            }

            LabeledSlider(
                label = stringResource(R.string.qr_logo_size_label),
                valueText = "${(style.logoSizeRatio * 100).roundToInt()}%",
                value = style.logoSizeRatio,
                valueRange = 0.12f..0.22f,
                onValueChange = { ratio -> onStyleChange { it.copy(logoSizeRatio = ratio) } }
            )

            LabeledSlider(
                label = stringResource(R.string.qr_logo_padding_label),
                valueText = "${(style.logoPaddingRatio * 100).roundToInt()}%",
                value = style.logoPaddingRatio,
                valueRange = 0.08f..0.28f,
                onValueChange = { ratio -> onStyleChange { it.copy(logoPaddingRatio = ratio) } }
            )
        }
    }
}

@Composable
private fun ExportSection(
    style: QrStyleConfig,
    hasLogo: Boolean,
    effectiveEcc: QrEccLevel,
    onStyleChange: ((QrStyleConfig) -> QrStyleConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionLabel(R.string.qr_export_format_label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QrExportFormat.entries.forEach { format ->
                FilterChip(
                    selected = style.exportFormat == format,
                    onClick = { onStyleChange { it.copy(exportFormat = format) } },
                    label = { Text(format.label) },
                    modifier = Modifier.testTag("qr_format_${format.extension}")
                )
            }
        }
        val hintRes = when (style.exportFormat) {
            QrExportFormat.PNG -> R.string.qr_export_format_png_hint
            QrExportFormat.JPG -> R.string.qr_export_format_jpg_hint
            QrExportFormat.SVG -> R.string.qr_export_format_svg_hint
        }
        Text(
            text = stringResource(hintRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SectionLabel(R.string.qr_size_label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(512, 1024, 2048).forEach { size ->
                FilterChip(
                    selected = style.sizePx == size,
                    onClick = { onStyleChange { it.copy(sizePx = size) } },
                    label = { Text("${size}px") },
                    modifier = Modifier.testTag("qr_size_$size")
                )
            }
        }

        SectionLabel(R.string.qr_ecc_label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QrEccLevel.entries.forEach { level ->
                FilterChip(
                    selected = effectiveEcc == level,
                    enabled = !hasLogo || level == QrEccLevel.H,
                    onClick = { onStyleChange { it.copy(eccLevel = level) } },
                    label = { Text(level.label) },
                    modifier = Modifier.testTag("qr_ecc_${level.name.lowercase()}")
                )
            }
        }
        if (hasLogo) {
            Text(
                text = stringResource(R.string.qr_ecc_auto_logo),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SectionLabel(@StringRes labelRes: Int) {
    Text(
        text = stringResource(labelRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SwatchRow(
    swatches: List<QrSwatch>,
    selectedArgb: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        swatches.forEach { swatch ->
            val selected = selectedArgb == swatch.argb
            val checkTint = if (swatch.color.luminance() > 0.5f) Color.Black else Color.White
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(swatch.color)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = CircleShape
                        )
                        .clickable { onSelect(swatch.argb) }
                        .testTag("${tagPrefix}_${swatch.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(swatch.labelRes),
                            tint = checkTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(swatch.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps
        )
    }
}
