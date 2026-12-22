package com.example.qr

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import com.example.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Pure offline ZXing Core QR code generator with ECC auto-upgrade when embedding a logo,
 * contrast checking, MediaStore Gallery save (Android 12/API 31 compatible, no storage perms),
 * and secure FileProvider sharing.
 */
object QrGenerator {

    fun effectiveEcc(requested: QrEccLevel, hasLogo: Boolean): QrEccLevel =
        if (hasLogo) QrEccLevel.H else requested

    fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Double =
        ColorUtils.calculateContrast(foregroundArgb, backgroundArgb)

    fun generateBitmap(
        payload: String,
        options: QrStyleOptions,
        centerLogo: Bitmap? = null
    ): Bitmap? {
        if (payload.isBlank()) return null

        val targetSize = options.sizePx.coerceIn(256, 2048)
        val ecc = effectiveEcc(options.eccLevel, hasLogo = centerLogo != null)
        val margin = options.quietZoneModules.coerceIn(1, 6)

        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ecc.zxingLevel,
            EncodeHintType.MARGIN to margin
        )

        val bitMatrix = runCatching {
            QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, targetSize, targetSize, hints)
        }.getOrNull() ?: return null

        val width = bitMatrix.width
        val height = bitMatrix.height
        val fg = options.colorPreset.foregroundArgb
        val bg = options.colorPreset.backgroundArgb

        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix[x, y]) fg else bg
            }
        }

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)

        if (centerLogo != null) {
            drawCenterLogo(bitmap, centerLogo, bg)
        }
        return bitmap
    }

    private fun drawCenterLogo(qrBitmap: Bitmap, logo: Bitmap, backgroundColor: Int) {
        val canvas = Canvas(qrBitmap)
        val qrSize = qrBitmap.width.toFloat()
        val logoBoxSize = qrSize * 0.20f
        val padding = logoBoxSize * 0.14f
        val left = (qrSize - logoBoxSize) / 2f
        val top = (qrSize - logoBoxSize) / 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = backgroundColor
            style = Paint.Style.FILL
        }
        val outerRect = RectF(left - padding, top - padding, left + logoBoxSize + padding, top + logoBoxSize + padding)
        val cornerRadius = logoBoxSize * 0.22f
        canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, bgPaint)

        val destRect = RectF(left, top, left + logoBoxSize, top + logoBoxSize)
        val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(logo, null, destRect, logoPaint)
    }

    fun decodeLogoFromUri(context: Context, uri: Uri, maxDimPx: Int = 256): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimPx * 2 ||
                bounds.outHeight / sampleSize > maxDimPx * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val scale = maxDimPx.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            if (scale < 1f) {
                val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
        }.getOrNull()
    }

    /**
     * Saves the generated QR PNG to the device Gallery using MediaStore.
     * Requires zero storage permissions on Android 10–16+ (including Android 12 / MIUI 14).
     */
    fun saveToGallery(context: Context, bitmap: Bitmap, fileTag: String): Boolean {
        val fileName = "QrCraft_${fileTag}_${System.currentTimeMillis()}.png"
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/QrCraft")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = runCatching {
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return false

        return runCatching {
            resolver.openOutputStream(uri)?.use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw IllegalStateException("PNG compression failed")
                }
            } ?: throw IllegalStateException("Could not open MediaStore output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val completeValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, completeValues, null, null)
            }
            true
        }.getOrElse {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    /**
     * Writes a temporary PNG to cacheDir/qr_share/ and shares it cleanly through FileProvider.
     */
    fun shareBitmap(context: Context, bitmap: Bitmap, fileTag: String): Boolean {
        return runCatching {
            val shareDir = File(context.cacheDir, "qr_share").apply { mkdirs() }
            // Remove older temp files to keep cache clean
            shareDir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 3600_000L) {
                    old.delete()
                }
            }

            val file = File(shareDir, "QrCraft_${fileTag}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, context.getString(R.string.qr_share_title)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
