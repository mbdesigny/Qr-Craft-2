package com.example.qr

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.R
import java.io.File
import java.io.FileOutputStream

/**
 * Handles MediaStore saving (Pictures/QrCraft for PNG/JPG, Downloads/QrCraft for SVG),
 * CreateDocument "Save As" URI writing, and FileProvider sharing across all 3 export formats.
 */
object QrExportHelper {

    fun suggestedFileName(fileTag: String, format: QrExportFormat): String =
        "QrCraft_${fileTag}_${System.currentTimeMillis()}.${format.extension}"

    fun saveToMediaStore(
        context: Context,
        format: QrExportFormat,
        fileTag: String,
        bitmap: Bitmap? = null,
        svgContent: String? = null
    ): Boolean {
        val fileName = suggestedFileName(fileTag, format)
        val resolver = context.contentResolver

        val (collection, relativePath) = if (format == QrExportFormat.SVG) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/QrCraft"
            } else {
                // Legacy API 24-28 fallback: save into app external files dir (no legacy storage perm needed)
                return saveLegacyFile(context, fileName, svgContent?.toByteArray(Charsets.UTF_8) ?: return false)
            }
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/QrCraft"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, format.mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val uri = runCatching { resolver.insert(collection, values) }.getOrNull() ?: return false
        return runCatching {
            val wrote = writePayloadToUri(context, uri, format, bitmap, svgContent)
            if (!wrote) throw IllegalStateException("Export write failed")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
            true
        }.getOrElse {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    fun writePayloadToUri(
        context: Context,
        uri: Uri,
        format: QrExportFormat,
        bitmap: Bitmap? = null,
        svgContent: String? = null
    ): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                when (format) {
                    QrExportFormat.PNG -> {
                        val bmp = bitmap ?: return false
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    QrExportFormat.JPG -> {
                        val bmp = bitmap ?: return false
                        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                    QrExportFormat.SVG -> {
                        val svg = svgContent ?: return false
                        out.write(svg.toByteArray(Charsets.UTF_8))
                        out.flush()
                        true
                    }
                }
            } ?: false
        }.getOrDefault(false)
    }

    fun shareExport(
        context: Context,
        format: QrExportFormat,
        fileTag: String,
        bitmap: Bitmap? = null,
        svgContent: String? = null
    ): Boolean {
        return runCatching {
            val shareDir = File(context.cacheDir, "qr_share").apply { mkdirs() }
            shareDir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 3600_000L) old.delete()
            }
            val file = File(shareDir, "QrCraft_${fileTag}.${format.extension}")
            FileOutputStream(file).use { out ->
                when (format) {
                    QrExportFormat.PNG -> {
                        val bmp = bitmap ?: return false
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    QrExportFormat.JPG -> {
                        val bmp = bitmap ?: return false
                        bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                    QrExportFormat.SVG -> {
                        val svg = svgContent ?: return false
                        out.write(svg.toByteArray(Charsets.UTF_8))
                    }
                }
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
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

    private fun saveLegacyFile(context: Context, fileName: String, bytes: ByteArray): Boolean {
        return runCatching {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "QrCraft").apply { mkdirs() }
            File(dir, fileName).writeBytes(bytes)
            true
        }.getOrDefault(false)
    }
}
