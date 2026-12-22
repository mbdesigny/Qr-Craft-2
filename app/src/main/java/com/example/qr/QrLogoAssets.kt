package com.example.qr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.caverock.androidsvg.SVG
import com.example.R
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Built-in crisp 24x24 vector icons available offline for instant embedding
 * in Canvas previews, PNG/JPG exports, AND pure vector SVG exports.
 */
enum class QrBuiltInIcon(
    val id: String,
    @StringRes val labelRes: Int,
    val composeIcon: ImageVector,
    val svgPathData: String,
    val defaultTintArgb: Int
) {
    LINK(
        id = "link",
        labelRes = R.string.qr_type_url,
        composeIcon = Icons.Filled.Link,
        svgPathData = "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z",
        defaultTintArgb = 0xFF059669.toInt()
    ),
    WIFI(
        id = "wifi",
        labelRes = R.string.qr_type_wifi,
        composeIcon = Icons.Filled.Wifi,
        svgPathData = "M1 9l2 2c4.97-4.97 13.03-4.97 18 0l2-2C16.93 2.93 7.08 2.93 1 9zm8 8l3 3 3-3c-1.65-1.66-4.34-1.66-6 0zm-4-4l2 2c2.76-2.76 7.24-2.76 10 0l2-2C15.14 9.14 8.87 9.14 5 13z",
        defaultTintArgb = 0xFF0284C7.toInt()
    ),
    WHATSAPP(
        id = "whatsapp",
        labelRes = R.string.qr_type_whatsapp,
        composeIcon = Icons.Filled.Chat,
        svgPathData = "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-3 11h-2v2h-2v-2h-2v-2h2V9h2v2h2v2z",
        defaultTintArgb = 0xFF16A34A.toInt()
    ),
    PHONE(
        id = "phone",
        labelRes = R.string.qr_type_phone,
        composeIcon = Icons.Filled.Phone,
        svgPathData = "M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z",
        defaultTintArgb = 0xFF0F2942.toInt()
    ),
    EMAIL(
        id = "email",
        labelRes = R.string.qr_type_email,
        composeIcon = Icons.Filled.Email,
        svgPathData = "M20 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z",
        defaultTintArgb = 0xFF312E81.toInt()
    ),
    LOCATION(
        id = "location",
        labelRes = R.string.qr_type_geo,
        composeIcon = Icons.Filled.LocationOn,
        svgPathData = "M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 9.5c-1.38 0-2.5-1.12-2.5-2.5s1.12-2.5 2.5-2.5 2.5 1.12 2.5 2.5-1.12 2.5-2.5 2.5z",
        defaultTintArgb = 0xFFDC2626.toInt()
    )
}

sealed interface QrLogoSource {
    data object None : QrLogoSource
    data class BuiltIn(val icon: QrBuiltInIcon, val tintArgb: Int = icon.defaultTintArgb) : QrLogoSource
    data class UploadedSvg(
        val rawSvg: String,
        val renderedBitmap: Bitmap,
        val fileName: String
    ) : QrLogoSource
    data class UploadedRaster(
        val bitmap: Bitmap,
        val mimeType: String,
        val pngBytes: ByteArray,
        val fileName: String
    ) : QrLogoSource
}

sealed interface LogoLoadResult {
    data class Success(val source: QrLogoSource) : LogoLoadResult
    data class Error(@StringRes val messageRes: Int) : LogoLoadResult
}

object QrLogoAssets {

    private const val MAX_SVG_BYTES = 2 * 1024 * 1024 // 2 MB cap to prevent parser stalls
    private const val MAX_RASTER_BYTES = 12 * 1024 * 1024 // 12 MB cap
    private const val RENDER_SIZE_PX = 256

    /**
     * Loads a user-selected SVG, PNG, or JPG logo via OpenDocument URI with zero legacy storage perms.
     * Validates SVG structure, viewBox, and file size before rendering cleanly via AndroidSVG.
     */
    fun loadFromUri(context: Context, uri: Uri): LogoLoadResult {
        val resolver = context.contentResolver
        val fileName = queryDisplayName(context, uri) ?: "logo"
        val mimeType = resolver.getType(uri)?.lowercase().orEmpty()

        val isSvg = mimeType == "image/svg+xml" || fileName.endsWith(".svg", ignoreCase = true)
        return if (isSvg) {
            loadSvg(context, uri, fileName)
        } else {
            loadRaster(context, uri, mimeType.ifEmpty { "image/png" }, fileName)
        }
    }

    private fun loadSvg(context: Context, uri: Uri, fileName: String): LogoLoadResult {
        val bytes = readBytesLimited(context, uri, MAX_SVG_BYTES)
            ?: return LogoLoadResult.Error(R.string.qr_logo_too_large)

        val raw = runCatching { bytes.toString(Charsets.UTF_8).trim() }.getOrNull()
            ?: return LogoLoadResult.Error(R.string.qr_logo_load_fail)

        if (!raw.contains("<svg", ignoreCase = true)) {
            return LogoLoadResult.Error(R.string.qr_logo_invalid_svg)
        }

        val sanitized = sanitizeSvg(raw)
        val parsed = runCatching { SVG.getFromString(sanitized) }.getOrNull()
            ?: return LogoLoadResult.Error(R.string.qr_logo_invalid_svg)

        // Ensure viewBox/dimensions exist so AndroidSVG scales crisply
        if (parsed.documentViewBox == null) {
            val w = parsed.documentWidth.takeIf { it > 0f } ?: 100f
            val h = parsed.documentHeight.takeIf { it > 0f } ?: 100f
            parsed.setDocumentViewBox(0f, 0f, w, h)
        }
        parsed.setDocumentWidth(RENDER_SIZE_PX.toFloat())
        parsed.setDocumentHeight(RENDER_SIZE_PX.toFloat())

        val bitmap = runCatching {
            val out = Bitmap.createBitmap(RENDER_SIZE_PX, RENDER_SIZE_PX, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            parsed.renderToCanvas(canvas, RectF(0f, 0f, RENDER_SIZE_PX.toFloat(), RENDER_SIZE_PX.toFloat()))
            out
        }.getOrNull() ?: return LogoLoadResult.Error(R.string.qr_logo_invalid_svg)

        return LogoLoadResult.Success(
            QrLogoSource.UploadedSvg(
                rawSvg = sanitized,
                renderedBitmap = bitmap,
                fileName = fileName
            )
        )
    }

    private fun loadRaster(
        context: Context,
        uri: Uri,
        mimeType: String,
        fileName: String
    ): LogoLoadResult {
        val rawBytes = readBytesLimited(context, uri, MAX_RASTER_BYTES)
            ?: return LogoLoadResult.Error(R.string.qr_logo_too_large)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return LogoLoadResult.Error(R.string.qr_logo_load_fail)
        }

        var sample = 1
        while (bounds.outWidth / sample > RENDER_SIZE_PX * 2 ||
            bounds.outHeight / sample > RENDER_SIZE_PX * 2
        ) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return LogoLoadResult.Error(R.string.qr_logo_load_fail)

        val scale = RENDER_SIZE_PX.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
        val finalBitmap = if (scale < 1f) {
            val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val normalizedPng = ByteArrayOutputStream().use { bos ->
            finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, bos)
            bos.toByteArray()
        }

        return LogoLoadResult.Success(
            QrLogoSource.UploadedRaster(
                bitmap = finalBitmap,
                mimeType = "image/png",
                pngBytes = normalizedPng,
                fileName = fileName
            )
        )
    }

    /**
     * Strips dangerous scripts/event handlers and XML prolog so embedded SVGs are safe and editable.
     */
    fun sanitizeSvg(rawSvg: String): String {
        return rawSvg
            .replace(Regex("(?s)<\\?xml.*?\\?>"), "")
            .replace(Regex("(?is)<!DOCTYPE.*?>"), "")
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?i)\\son[a-z]+\\s*=\\s*\"[^\"]*\""), "")
            .replace(Regex("(?i)\\son[a-z]+\\s*=\\s*'[^']*'"), "")
            .trim()
    }

    private fun readBytesLimited(context: Context, uri: Uri, maxBytes: Int): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) return null
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            }
        }.getOrNull()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
