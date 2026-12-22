package com.example.qr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PathParser
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.encoder.ByteMatrix
import com.google.zxing.qrcode.encoder.Encoder
import com.google.zxing.qrcode.encoder.QRCode
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class EncodedQrMatrix(
    val matrix: ByteMatrix,
    val moduleCount: Int,
    val alignmentCenters: IntArray
)

/**
 * Shared geometry helper + high-resolution Canvas renderer supporting all module shapes,
 * finder frame/pupil shapes, alignment & timing styling, linear/radial gradients,
 * transparency, outer frame, caption, and embedded SVG/vector/raster logos.
 */
object QrCustomRenderer {

    fun encode(
        payload: String,
        config: QrStyleConfig,
        hasLogo: Boolean
    ): EncodedQrMatrix? {
        if (payload.isBlank()) return null
        val ecc = config.effectiveEcc(hasLogo).zxingLevel
        val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
        val qrCode: QRCode = runCatching {
            Encoder.encode(payload, ecc, hints)
        }.getOrNull() ?: return null
        val matrix = qrCode.matrix ?: return null
        val version = qrCode.version
        val centers = version?.alignmentPatternCenters ?: IntArray(0)
        return EncodedQrMatrix(
            matrix = matrix,
            moduleCount = matrix.width,
            alignmentCenters = centers
        )
    }

    fun contrastRatio(config: QrStyleConfig): Double {
        val bg = if (config.transparentBackground) 0xFFFFFFFF.toInt() else config.backgroundArgb
        val c1 = ColorUtils.calculateContrast(config.foregroundArgb, bg)
        return if (config.gradientMode == QrGradientMode.SOLID) {
            c1
        } else {
            minOf(c1, ColorUtils.calculateContrast(config.secondaryForegroundArgb, bg))
        }
    }

    fun isInFinderZone(x: Int, y: Int, n: Int): Boolean {
        val tl = x in 0..6 && y in 0..6
        val tr = x in (n - 7) until n && y in 0..6
        val bl = x in 0..6 && y in (n - 7) until n
        return tl || tr || bl
    }

    fun isInTimingZone(x: Int, y: Int, n: Int): Boolean {
        return (y == 6 && x in 8 until (n - 8)) || (x == 6 && y in 8 until (n - 8))
    }

    fun isInAlignmentZone(x: Int, y: Int, n: Int, centers: IntArray): Boolean {
        if (centers.isEmpty()) return false
        for (cy in centers) {
            for (cx in centers) {
                if ((cx <= 8 && cy <= 8) || (cx >= n - 9 && cy <= 8) || (cx <= 8 && cy >= n - 9)) {
                    continue
                }
                if (x in (cx - 2)..(cx + 2) && y in (cy - 2)..(cy + 2)) {
                    return true
                }
            }
        }
        return false
    }

    fun isInsideLogoExclusion(
        x: Int,
        y: Int,
        n: Int,
        config: QrStyleConfig,
        hasLogo: Boolean
    ): Boolean {
        if (!hasLogo) return false
        val logoModules = n * config.logoSizeRatio.coerceIn(0.12f, 0.22f)
        val padModules = logoModules * config.logoPaddingRatio.coerceIn(0.08f, 0.28f)
        val halfSpan = (logoModules + padModules * 2f) / 2f
        val center = n / 2f
        val mx = x + 0.5f
        val my = y + 0.5f
        return mx in (center - halfSpan)..(center + halfSpan) &&
            my in (center - halfSpan)..(center + halfSpan)
    }

    fun renderBitmap(
        payload: String,
        config: QrStyleConfig,
        logo: QrLogoSource,
        forceOpaqueForJpg: Boolean = false
    ): Bitmap? {
        val hasLogo = logo !is QrLogoSource.None
        val encoded = encode(payload, config, hasLogo) ?: return null
        val n = encoded.moduleCount
        val quiet = config.safeQuietZone
        val widthPx = config.sizePx.coerceIn(256, 2048)

        val captionExtraPx = if (config.caption.isNotBlank()) (widthPx * 0.11f).toInt() else 0
        val heightPx = widthPx + captionExtraPx

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val isTransparent = config.transparentBackground && !forceOpaqueForJpg
        val effectiveBg = when {
            isTransparent -> Color.TRANSPARENT
            forceOpaqueForJpg && config.transparentBackground -> Color.WHITE
            else -> config.backgroundArgb
        }

        if (!isTransparent) {
            canvas.drawColor(effectiveBg)
        }

        val frameInsetPx = if (config.showOuterFrame) widthPx * 0.03f else 0f
        val drawableSize = widthPx - frameInsetPx * 2f
        val totalModules = n + quiet * 2f
        val modulePx = drawableSize / totalModules
        val qrOriginX = frameInsetPx + quiet * modulePx
        val qrOriginY = frameInsetPx + quiet * modulePx

        // Optional outer border frame
        if (config.showOuterFrame) {
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (widthPx * 0.016f).coerceAtLeast(3f)
                color = config.outerFrameColorArgb
            }
            val halfStroke = framePaint.strokeWidth / 2f
            val frameRect = RectF(
                halfStroke + widthPx * 0.012f,
                halfStroke + widthPx * 0.012f,
                widthPx - halfStroke - widthPx * 0.012f,
                heightPx - halfStroke - widthPx * 0.012f
            )
            val corner = widthPx * 0.055f
            canvas.drawRoundRect(frameRect, corner, corner, framePaint)
        }

        // Foreground paint (solid or linear/radial gradient across QR body)
        val dataPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = buildShader(
                config = config,
                left = qrOriginX,
                top = qrOriginY,
                size = n * modulePx
            )
            if (config.gradientMode == QrGradientMode.SOLID) {
                color = config.foregroundArgb
            }
        }

        // Draw non-finder modules
        val path = Path()
        val matrix = encoded.matrix
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (matrix[x, y].toInt() != 1) continue
                if (isInFinderZone(x, y, n)) continue
                if (isInsideLogoExclusion(x, y, n, config, hasLogo)) continue

                val left = qrOriginX + x * modulePx
                val top = qrOriginY + y * modulePx
                val isTiming = isInTimingZone(x, y, n)
                val isAlignment = isInAlignmentZone(x, y, n, encoded.alignmentCenters)

                val effectiveShape = when {
                    isTiming && config.timingAsDots -> QrModuleShape.CIRCLE
                    isAlignment && !config.alignmentFollowsModule -> QrModuleShape.SQUARE
                    else -> config.moduleShape
                }

                val connectLeft = x > 0 && matrix[x - 1, y].toInt() == 1 && !isInFinderZone(x - 1, y, n)
                val connectRight = x < n - 1 && matrix[x + 1, y].toInt() == 1 && !isInFinderZone(x + 1, y, n)
                val connectUp = y > 0 && matrix[x, y - 1].toInt() == 1 && !isInFinderZone(x, y - 1, n)
                val connectDown = y < n - 1 && matrix[x, y + 1].toInt() == 1 && !isInFinderZone(x, y + 1, n)

                appendModuleToPath(
                    path = path,
                    shape = effectiveShape,
                    left = left,
                    top = top,
                    size = modulePx,
                    connectLeft = connectLeft,
                    connectRight = connectRight,
                    connectUp = connectUp,
                    connectDown = connectDown
                )
            }
        }
        canvas.drawPath(path, dataPaint)

        // Draw the 3 Finder Patterns independently
        val finderFramePaint = if (config.customFinderColorEnabled) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = config.finderFrameArgb
            }
        } else {
            dataPaint
        }
        val finderPupilPaint = if (config.customFinderColorEnabled) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = config.finderPupilArgb
            }
        } else {
            dataPaint
        }

        val finderOrigins = listOf(
            0 to 0,
            (n - 7) to 0,
            0 to (n - 7)
        )
        for ((fx, fy) in finderOrigins) {
            val fLeft = qrOriginX + fx * modulePx
            val fTop = qrOriginY + fy * modulePx
            drawFinderPattern(
                canvas = canvas,
                left = fLeft,
                top = fTop,
                moduleSize = modulePx,
                frameShape = config.finderFrameShape,
                pupilShape = config.finderPupilShape,
                framePaint = finderFramePaint,
                pupilPaint = finderPupilPaint
            )
        }

        // Draw center logo (built-in vector, SVG rendered bitmap, or raster PNG/JPG)
        if (hasLogo) {
            val logoSizePx = n * modulePx * config.logoSizeRatio.coerceIn(0.12f, 0.22f)
            val padPx = logoSizePx * config.logoPaddingRatio.coerceIn(0.08f, 0.28f)
            val centerX = qrOriginX + (n * modulePx) / 2f
            val centerY = qrOriginY + (n * modulePx) / 2f
            val maskBg = if (isTransparent) Color.WHITE else effectiveBg

            drawLogoMaskAndContent(
                canvas = canvas,
                logo = logo,
                centerX = centerX,
                centerY = centerY,
                logoSizePx = logoSizePx,
                padPx = padPx,
                maskShape = config.logoMaskShape,
                maskColor = maskBg
            )
        }

        // Optional caption label below QR
        if (config.caption.isNotBlank()) {
            val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (config.customFinderColorEnabled) config.finderFrameArgb else config.foregroundArgb
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = (widthPx * 0.048f).coerceIn(18f, 88f)
            }
            val textY = widthPx + captionExtraPx * 0.52f
            canvas.drawText(config.caption.trim().take(36), widthPx / 2f, textY, captionPaint)
        }

        return bitmap
    }

    private fun buildShader(config: QrStyleConfig, left: Float, top: Float, size: Float): Shader? {
        return when (config.gradientMode) {
            QrGradientMode.SOLID -> null
            QrGradientMode.LINEAR -> {
                val rad = Math.toRadians(config.gradientAngleDeg.toDouble())
                val cx = left + size / 2f
                val cy = top + size / 2f
                val halfDiag = hypot(size / 2f, size / 2f)
                val dx = (cos(rad) * halfDiag).toFloat()
                val dy = (sin(rad) * halfDiag).toFloat()
                LinearGradient(
                    cx - dx, cy - dy, cx + dx, cy + dy,
                    config.foregroundArgb,
                    config.secondaryForegroundArgb,
                    Shader.TileMode.CLAMP
                )
            }
            QrGradientMode.RADIAL -> {
                val cx = left + size / 2f
                val cy = top + size / 2f
                RadialGradient(
                    cx, cy, size * 0.72f,
                    config.foregroundArgb,
                    config.secondaryForegroundArgb,
                    Shader.TileMode.CLAMP
                )
            }
        }
    }

    private fun appendModuleToPath(
        path: Path,
        shape: QrModuleShape,
        left: Float,
        top: Float,
        size: Float,
        connectLeft: Boolean,
        connectRight: Boolean,
        connectUp: Boolean,
        connectDown: Boolean
    ) {
        val gap = size * 0.06f
        val r = size * 0.30f
        when (shape) {
            QrModuleShape.SQUARE -> {
                path.addRect(left, top, left + size + 0.3f, top + size + 0.3f, Path.Direction.CW)
            }
            QrModuleShape.CIRCLE -> {
                val cx = left + size / 2f
                val cy = top + size / 2f
                path.addCircle(cx, cy, size * 0.44f, Path.Direction.CW)
            }
            QrModuleShape.ROUNDED -> {
                val rect = RectF(left + gap, top + gap, left + size - gap, top + size - gap)
                path.addRoundRect(rect, r, r, Path.Direction.CW)
            }
            QrModuleShape.HORIZONTAL_PILL -> {
                val l = if (connectLeft) left - 0.3f else left + gap
                val ri = if (connectRight) left + size + 0.3f else left + size - gap
                val rect = RectF(l, top + gap, ri, top + size - gap)
                val radii = floatArrayOf(
                    if (connectLeft) 0f else size * 0.45f, if (connectLeft) 0f else size * 0.45f,
                    if (connectRight) 0f else size * 0.45f, if (connectRight) 0f else size * 0.45f,
                    if (connectRight) 0f else size * 0.45f, if (connectRight) 0f else size * 0.45f,
                    if (connectLeft) 0f else size * 0.45f, if (connectLeft) 0f else size * 0.45f
                )
                path.addRoundRect(rect, radii, Path.Direction.CW)
            }
            QrModuleShape.VERTICAL_PILL -> {
                val t = if (connectUp) top - 0.3f else top + gap
                val b = if (connectDown) top + size + 0.3f else top + size - gap
                val rect = RectF(left + gap, t, left + size - gap, b)
                val radii = floatArrayOf(
                    if (connectUp) 0f else size * 0.45f, if (connectUp) 0f else size * 0.45f,
                    if (connectUp) 0f else size * 0.45f, if (connectUp) 0f else size * 0.45f,
                    if (connectDown) 0f else size * 0.45f, if (connectDown) 0f else size * 0.45f,
                    if (connectDown) 0f else size * 0.45f, if (connectDown) 0f else size * 0.45f
                )
                path.addRoundRect(rect, radii, Path.Direction.CW)
            }
            QrModuleShape.DIAMOND -> {
                val cx = left + size / 2f
                val cy = top + size / 2f
                val half = size * 0.48f
                path.moveTo(cx, cy - half)
                path.lineTo(cx + half, cy)
                path.lineTo(cx, cy + half)
                path.lineTo(cx - half, cy)
                path.close()
            }
        }
    }

    private fun drawFinderPattern(
        canvas: Canvas,
        left: Float,
        top: Float,
        moduleSize: Float,
        frameShape: QrFinderFrameShape,
        pupilShape: QrFinderPupilShape,
        framePaint: Paint,
        pupilPaint: Paint
    ) {
        val outerSize = 7f * moduleSize
        val innerCut = 5f * moduleSize
        val innerLeft = left + moduleSize
        val innerTop = top + moduleSize

        val ringPath = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addFinderOuterContour(this, left, top, outerSize, frameShape)
            addFinderOuterContour(this, innerLeft, innerTop, innerCut, frameShape)
        }
        canvas.drawPath(ringPath, framePaint)

        val pupilLeft = left + 2f * moduleSize
        val pupilTop = top + 2f * moduleSize
        val pupilSize = 3f * moduleSize
        val pupilPath = Path()
        when (pupilShape) {
            QrFinderPupilShape.SQUARE -> pupilPath.addRect(
                pupilLeft, pupilTop, pupilLeft + pupilSize, pupilTop + pupilSize, Path.Direction.CW
            )
            QrFinderPupilShape.CIRCLE -> pupilPath.addCircle(
                pupilLeft + pupilSize / 2f, pupilTop + pupilSize / 2f, pupilSize / 2f, Path.Direction.CW
            )
            QrFinderPupilShape.ROUNDED_DOT -> pupilPath.addRoundRect(
                RectF(pupilLeft, pupilTop, pupilLeft + pupilSize, pupilTop + pupilSize),
                pupilSize * 0.30f, pupilSize * 0.30f, Path.Direction.CW
            )
        }
        canvas.drawPath(pupilPath, pupilPaint)
    }

    private fun addFinderOuterContour(
        path: Path,
        left: Float,
        top: Float,
        size: Float,
        shape: QrFinderFrameShape
    ) {
        val rect = RectF(left, top, left + size, top + size)
        when (shape) {
            QrFinderFrameShape.SQUARE -> path.addRect(rect, Path.Direction.CW)
            QrFinderFrameShape.CIRCLE -> path.addOval(rect, Path.Direction.CW)
            QrFinderFrameShape.ROUNDED -> {
                val r = size * 0.25f
                path.addRoundRect(rect, r, r, Path.Direction.CW)
            }
            QrFinderFrameShape.LEAF -> {
                val r = size * 0.36f
                val sharp = size * 0.06f
                val radii = floatArrayOf(r, r, sharp, sharp, r, r, sharp, sharp)
                path.addRoundRect(rect, radii, Path.Direction.CW)
            }
        }
    }

    private fun drawLogoMaskAndContent(
        canvas: Canvas,
        logo: QrLogoSource,
        centerX: Float,
        centerY: Float,
        logoSizePx: Float,
        padPx: Float,
        maskShape: QrLogoMaskShape,
        maskColor: Int
    ) {
        val halfBox = logoSizePx / 2f + padPx
        val maskRect = RectF(centerX - halfBox, centerY - halfBox, centerX + halfBox, centerY + halfBox)

        if (maskShape != QrLogoMaskShape.NONE) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = maskColor
                style = Paint.Style.FILL
            }
            when (maskShape) {
                QrLogoMaskShape.CIRCLE -> canvas.drawOval(maskRect, bgPaint)
                QrLogoMaskShape.ROUNDED_SQUARE -> {
                    val corner = (halfBox * 2f) * 0.22f
                    canvas.drawRoundRect(maskRect, corner, corner, bgPaint)
                }
                QrLogoMaskShape.NONE -> Unit
            }
        }

        val destRect = RectF(
            centerX - logoSizePx / 2f,
            centerY - logoSizePx / 2f,
            centerX + logoSizePx / 2f,
            centerY + logoSizePx / 2f
        )

        when (logo) {
            is QrLogoSource.None -> Unit
            is QrLogoSource.BuiltIn -> {
                val iconPath = runCatching { PathParser.createPathFromPathData(logo.icon.svgPathData) }.getOrNull()
                if (iconPath != null) {
                    canvas.save()
                    val scale = logoSizePx / 24f
                    canvas.translate(destRect.left, destRect.top)
                    canvas.scale(scale, scale)
                    val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = logo.tintArgb
                        style = Paint.Style.FILL
                    }
                    canvas.drawPath(iconPath, iconPaint)
                    canvas.restore()
                }
            }
            is QrLogoSource.UploadedSvg -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(logo.renderedBitmap, null, destRect, paint)
            }
            is QrLogoSource.UploadedRaster -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(logo.bitmap, null, destRect, paint)
            }
        }
    }
}
