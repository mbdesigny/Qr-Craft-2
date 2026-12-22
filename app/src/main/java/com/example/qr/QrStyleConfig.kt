package com.example.qr

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.example.R

enum class QrModuleShape(@StringRes val labelRes: Int) {
    SQUARE(R.string.qr_shape_square),
    CIRCLE(R.string.qr_shape_circle),
    ROUNDED(R.string.qr_shape_rounded),
    HORIZONTAL_PILL(R.string.qr_shape_h_pill),
    VERTICAL_PILL(R.string.qr_shape_v_pill),
    DIAMOND(R.string.qr_shape_diamond)
}

enum class QrFinderFrameShape(@StringRes val labelRes: Int) {
    SQUARE(R.string.qr_finder_square),
    CIRCLE(R.string.qr_finder_circle),
    ROUNDED(R.string.qr_finder_rounded),
    LEAF(R.string.qr_finder_leaf)
}

enum class QrFinderPupilShape(@StringRes val labelRes: Int) {
    SQUARE(R.string.qr_pupil_square),
    CIRCLE(R.string.qr_pupil_circle),
    ROUNDED_DOT(R.string.qr_pupil_rounded)
}

enum class QrGradientMode(@StringRes val labelRes: Int) {
    SOLID(R.string.qr_grad_solid),
    LINEAR(R.string.qr_grad_linear),
    RADIAL(R.string.qr_grad_radial)
}

enum class QrLogoMaskShape(@StringRes val labelRes: Int) {
    ROUNDED_SQUARE(R.string.qr_mask_rounded),
    CIRCLE(R.string.qr_mask_circle),
    NONE(R.string.qr_mask_none)
}

enum class QrExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String
) {
    PNG("png", "image/png", "PNG"),
    JPG("jpg", "image/jpeg", "JPG"),
    SVG("svg", "image/svg+xml", "SVG")
}

data class QrSwatch(
    val id: String,
    val argb: Int,
    @StringRes val labelRes: Int
) {
    val color: Color get() = Color(argb)

    companion object {
        val FOREGROUNDS = listOf(
            QrSwatch("black", 0xFF000000.toInt(), R.string.qr_swatch_black),
            QrSwatch("emerald", 0xFF059669.toInt(), R.string.qr_swatch_emerald),
            QrSwatch("deep_emerald", 0xFF064E3B.toInt(), R.string.qr_swatch_deep_emerald),
            QrSwatch("navy", 0xFF0F2942.toInt(), R.string.qr_swatch_navy),
            QrSwatch("indigo", 0xFF312E81.toInt(), R.string.qr_swatch_indigo),
            QrSwatch("cyan", 0xFF0284C7.toInt(), R.string.qr_swatch_cyan),
            QrSwatch("crimson", 0xFF991B1B.toInt(), R.string.qr_swatch_crimson),
            QrSwatch("white", 0xFFFFFFFF.toInt(), R.string.qr_swatch_white)
        )

        val BACKGROUNDS = listOf(
            QrSwatch("white", 0xFFFFFFFF.toInt(), R.string.qr_swatch_white),
            QrSwatch("ivory", 0xFFF8FAFC.toInt(), R.string.qr_swatch_ivory),
            QrSwatch("mint_bg", 0xFFECFDF5.toInt(), R.string.qr_swatch_mint_bg),
            QrSwatch("obsidian", 0xFF0B0F14.toInt(), R.string.qr_swatch_obsidian),
            QrSwatch("navy_bg", 0xFF0F172A.toInt(), R.string.qr_swatch_navy)
        )
    }
}

/**
 * Full visual customization specification shared across Canvas preview,
 * PNG/JPG raster export, and pure-vector SVG export.
 */
data class QrStyleConfig(
    val moduleShape: QrModuleShape = QrModuleShape.SQUARE,
    val finderFrameShape: QrFinderFrameShape = QrFinderFrameShape.SQUARE,
    val finderPupilShape: QrFinderPupilShape = QrFinderPupilShape.SQUARE,
    val alignmentFollowsModule: Boolean = true,
    val timingAsDots: Boolean = false,
    val foregroundArgb: Int = 0xFF000000.toInt(),
    val secondaryForegroundArgb: Int = 0xFF059669.toInt(),
    val gradientMode: QrGradientMode = QrGradientMode.SOLID,
    val gradientAngleDeg: Float = 45f,
    val customFinderColorEnabled: Boolean = false,
    val finderFrameArgb: Int = 0xFF065F46.toInt(),
    val finderPupilArgb: Int = 0xFF000000.toInt(),
    val backgroundArgb: Int = 0xFFFFFFFF.toInt(),
    val transparentBackground: Boolean = false,
    val quietZoneModules: Int = 4,
    val showOuterFrame: Boolean = false,
    val outerFrameColorArgb: Int = 0xFF059669.toInt(),
    val caption: String = "",
    val sizePx: Int = 1024,
    val eccLevel: QrEccLevel = QrEccLevel.M,
    val logoSizeRatio: Float = 0.18f,
    val logoPaddingRatio: Float = 0.16f,
    val logoMaskShape: QrLogoMaskShape = QrLogoMaskShape.ROUNDED_SQUARE,
    val exportFormat: QrExportFormat = QrExportFormat.PNG
) {
    /**
     * Enforces minimum quiet zone of 4 modules for dependable scanning across devices.
     */
    val safeQuietZone: Int get() = quietZoneModules.coerceIn(4, 8)

    fun effectiveEcc(hasLogo: Boolean): QrEccLevel {
        val denseDecorative = moduleShape in setOf(
            QrModuleShape.DIAMOND,
            QrModuleShape.CIRCLE
        ) && hasLogo
        return when {
            hasLogo || denseDecorative -> QrEccLevel.H
            else -> eccLevel
        }
    }

    fun summaryLabel(hasLogo: Boolean): String {
        val parts = mutableListOf(moduleShape.name.lowercase().replaceFirstChar { it.uppercase() })
        if (gradientMode != QrGradientMode.SOLID) parts.add(gradientMode.name.lowercase().replaceFirstChar { it.uppercase() })
        if (finderFrameShape != QrFinderFrameShape.SQUARE) parts.add("Finder:${finderFrameShape.name.lowercase()}")
        if (hasLogo) parts.add("Logo")
        if (showOuterFrame || caption.isNotBlank()) parts.add("Frame")
        if (transparentBackground) parts.add("Transparent")
        return parts.joinToString(" • ")
    }
}
