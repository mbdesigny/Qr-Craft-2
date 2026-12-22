package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Patterns
import android.widget.Toast
import com.example.R
import com.example.data.ScanContentType
import com.google.mlkit.vision.barcode.common.Barcode
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object ScanActionHelper {

    fun formatDisplayName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR CODE"
        Barcode.FORMAT_AZTEC -> "AZTEC"
        Barcode.FORMAT_CODABAR -> "CODABAR"
        Barcode.FORMAT_CODE_39 -> "CODE 39"
        Barcode.FORMAT_CODE_93 -> "CODE 93"
        Barcode.FORMAT_CODE_128 -> "CODE 128"
        Barcode.FORMAT_DATA_MATRIX -> "DATA MATRIX"
        Barcode.FORMAT_EAN_8 -> "EAN-8"
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_ITF -> "ITF"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_UPC_A -> "UPC-A"
        Barcode.FORMAT_UPC_E -> "UPC-E"
        else -> "BARCODE"
    }

    fun classifyContentType(barcode: Barcode): ScanContentType = when (barcode.valueType) {
        Barcode.TYPE_URL -> ScanContentType.URL
        Barcode.TYPE_EMAIL -> ScanContentType.EMAIL
        Barcode.TYPE_PHONE -> ScanContentType.PHONE
        Barcode.TYPE_WIFI -> ScanContentType.WIFI
        Barcode.TYPE_GEO -> ScanContentType.GEO
        else -> classifyRawText(barcode.rawValue.orEmpty(), barcode.format)
    }

    fun classifyRawText(raw: String, format: Int): ScanContentType {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                Patterns.WEB_URL.matcher(trimmed).matches() -> ScanContentType.URL
            trimmed.startsWith("mailto:", ignoreCase = true) -> ScanContentType.EMAIL
            trimmed.startsWith("tel:", ignoreCase = true) -> ScanContentType.PHONE
            trimmed.startsWith("WIFI:", ignoreCase = true) -> ScanContentType.WIFI
            trimmed.startsWith("geo:", ignoreCase = true) -> ScanContentType.GEO
            format != Barcode.FORMAT_QR_CODE -> ScanContentType.BARCODE
            else -> ScanContentType.TEXT
        }
    }

    fun isOpenableAction(contentType: ScanContentType, rawValue: String): Boolean {
        val trimmed = rawValue.trim()
        return when (contentType) {
            ScanContentType.URL, ScanContentType.EMAIL, ScanContentType.PHONE, ScanContentType.GEO -> true
            else -> trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
        }
    }

    fun buildOpenIntent(contentType: ScanContentType, rawValue: String): Intent? {
        val trimmed = rawValue.trim()
        val uriString = when (contentType) {
            ScanContentType.URL -> {
                if (trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)
                ) {
                    trimmed
                } else {
                    "https://$trimmed"
                }
            }
            ScanContentType.EMAIL -> {
                if (trimmed.startsWith("mailto:", ignoreCase = true)) trimmed else "mailto:$trimmed"
            }
            ScanContentType.PHONE -> {
                if (trimmed.startsWith("tel:", ignoreCase = true)) trimmed else "tel:$trimmed"
            }
            ScanContentType.GEO -> {
                if (trimmed.startsWith("geo:", ignoreCase = true)) trimmed else "geo:$trimmed"
            }
            else -> {
                if (trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)
                ) {
                    trimmed
                } else {
                    return null
                }
            }
        }

        val parsed = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme !in setOf("http", "https", "mailto", "tel", "geo")) return null

        return Intent(Intent.ACTION_VIEW, parsed).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openContent(context: Context, contentType: ScanContentType, rawValue: String): Boolean {
        val intent = buildOpenIntent(contentType, rawValue)
        if (intent == null) {
            Toast.makeText(context, R.string.result_open_error, Toast.LENGTH_SHORT).show()
            return false
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            Toast.makeText(context, R.string.result_open_error, Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("QuickScan", text))
        Toast.makeText(context, R.string.result_copied, Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, context.getString(R.string.result_action_share)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    fun formatTimestamp(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        val formatter = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
        return formatter.format(Date(timestamp))
    }
}
