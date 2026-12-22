package com.example.qr

import android.util.Patterns
import androidx.annotation.StringRes
import com.example.R
import com.example.data.ScanContentType
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

sealed interface QrBuildResult {
    data class Empty(@StringRes val hintRes: Int) : QrBuildResult
    data class Invalid(@StringRes val errorRes: Int) : QrBuildResult
    data class Success(
        val payload: String,
        val contentType: ScanContentType,
        val fileTag: String
    ) : QrBuildResult
}

/**
 * Unified, pure-Kotlin payload builder and validator supporting all 14 QR code types.
 * Performs strict escaping for Wi-Fi, vCard 3.0, and iCalendar VEVENT payloads.
 */
object QrPayloadBuilder {

    fun build(type: QrType, form: QrFormState): QrBuildResult = when (type) {
        QrType.TEXT -> buildText(form.text)
        QrType.URL -> buildUrl(form.url)
        QrType.PHONE -> buildPhone(form.phone)
        QrType.SMS -> buildSms(form.phone, form.smsMessage)
        QrType.EMAIL -> buildEmail(form.email, form.emailSubject, form.emailBody)
        QrType.WIFI -> buildWifi(form.wifiSsid, form.wifiPassword, form.wifiEncryption, form.wifiHidden)
        QrType.WHATSAPP -> buildWhatsApp(form.whatsappPhone, form.whatsappMessage)
        QrType.VCARD -> buildVCard(form.vcardName, form.vcardPhone, form.vcardEmail, form.vcardCompany)
        QrType.GEO -> buildGeo(form.latitude, form.longitude)
        QrType.EVENT -> buildEvent(form.eventTitle, form.eventStart, form.eventEnd, form.eventLocation, form.eventNotes)
        QrType.TELEGRAM -> buildSocial("telegram", form.socialHandle, "https://t.me/")
        QrType.YOUTUBE -> buildYouTube(form.socialHandle)
        QrType.INSTAGRAM -> buildSocial("instagram", form.socialHandle, "https://instagram.com/")
        QrType.LINKEDIN -> buildLinkedIn(form.socialHandle)
    }

    private fun buildText(raw: String): QrBuildResult {
        val value = raw.trim()
        if (value.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        return QrBuildResult.Success(value, ScanContentType.TEXT, "text")
    }

    private fun buildUrl(raw: String): QrBuildResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        val normalized = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val valid = Patterns.WEB_URL.matcher(normalized).matches() ||
            (normalized.contains('.') && !normalized.contains(' '))
        if (!valid) return QrBuildResult.Invalid(R.string.qr_err_invalid_url)
        return QrBuildResult.Success(normalized, ScanContentType.URL, "url")
    }

    private fun buildPhone(raw: String): QrBuildResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        val sanitized = trimmed.filter { it.isDigit() || it == '+' }
        val digitCount = sanitized.count { it.isDigit() }
        if (digitCount < 3) return QrBuildResult.Invalid(R.string.qr_err_invalid_phone)
        return QrBuildResult.Success("tel:$sanitized", ScanContentType.PHONE, "phone")
    }

    private fun buildSms(rawPhone: String, rawMessage: String): QrBuildResult {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        val sanitized = trimmed.filter { it.isDigit() || it == '+' }
        if (sanitized.count { it.isDigit() } < 3) return QrBuildResult.Invalid(R.string.qr_err_invalid_phone)
        val msg = rawMessage.trim()
        val payload = if (msg.isEmpty()) "SMSTO:$sanitized" else "SMSTO:$sanitized:$msg"
        return QrBuildResult.Success(payload, ScanContentType.TEXT, "sms")
    }

    private fun buildEmail(rawEmail: String, rawSubject: String, rawBody: String): QrBuildResult {
        val email = rawEmail.trim()
        if (email.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            return QrBuildResult.Invalid(R.string.qr_err_invalid_email)
        }
        val params = mutableListOf<String>()
        val subject = rawSubject.trim()
        val body = rawBody.trim()
        if (subject.isNotEmpty()) params.add("subject=${urlEncode(subject)}")
        if (body.isNotEmpty()) params.add("body=${urlEncode(body)}")
        val payload = if (params.isEmpty()) "mailto:$email" else "mailto:$email?${params.joinToString("&")}"
        return QrBuildResult.Success(payload, ScanContentType.EMAIL, "email")
    }

    private fun buildWifi(
        rawSsid: String,
        rawPassword: String,
        encryption: WifiEncryption,
        hidden: Boolean
    ): QrBuildResult {
        val ssid = rawSsid.trim()
        if (ssid.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        if (encryption != WifiEncryption.NONE && rawPassword.isEmpty()) {
            return QrBuildResult.Invalid(R.string.qr_err_wifi_password_required)
        }
        val escapedSsid = escapeWifiField(ssid)
        val escapedPass = if (encryption == WifiEncryption.NONE) "" else escapeWifiField(rawPassword)
        val payload = "WIFI:T:${encryption.code};S:$escapedSsid;P:$escapedPass;H:$hidden;;"
        return QrBuildResult.Success(payload, ScanContentType.WIFI, "wifi")
    }

    private fun buildWhatsApp(rawPhone: String, rawMessage: String): QrBuildResult {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        // Remove all non-digits (+, spaces, dashes, brackets) and international leading zeros ("00")
        var digits = trimmed.filter { it.isDigit() }
        while (digits.startsWith("00")) {
            digits = digits.removePrefix("00")
        }
        if (digits.startsWith("0")) {
            digits = digits.trimStart('0')
        }
        if (digits.length < 7 || digits.length > 15) {
            return QrBuildResult.Invalid(R.string.qr_err_invalid_whatsapp)
        }
        val message = rawMessage.trim()
        val payload = if (message.isEmpty()) {
            "https://wa.me/$digits"
        } else {
            "https://wa.me/$digits?text=${urlEncode(message)}"
        }
        return QrBuildResult.Success(payload, ScanContentType.URL, "whatsapp")
    }

    private fun buildVCard(
        rawName: String,
        rawPhone: String,
        rawEmail: String,
        rawCompany: String
    ): QrBuildResult {
        val name = rawName.trim()
        val phone = rawPhone.trim()
        val email = rawEmail.trim()
        val company = rawCompany.trim()
        if (name.isEmpty() && phone.isEmpty() && email.isEmpty()) {
            return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        }
        if (name.isEmpty()) return QrBuildResult.Invalid(R.string.qr_err_vcard_name_required)
        if (email.isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            return QrBuildResult.Invalid(R.string.qr_err_invalid_email)
        }
        val lines = mutableListOf(
            "BEGIN:VCARD",
            "VERSION:3.0",
            "FN:${escapeVCard(name)}",
            "N:${escapeVCard(name)};;;;"
        )
        if (company.isNotEmpty()) lines.add("ORG:${escapeVCard(company)}")
        if (phone.isNotEmpty()) lines.add("TEL;TYPE=CELL:${phone.filter { it.isDigit() || it == '+' }}")
        if (email.isNotEmpty()) lines.add("EMAIL:$email")
        lines.add("END:VCARD")
        return QrBuildResult.Success(lines.joinToString("\n"), ScanContentType.TEXT, "vcard")
    }

    private fun buildGeo(rawLat: String, rawLng: String): QrBuildResult {
        val latStr = rawLat.trim().replace(',', '.')
        val lngStr = rawLng.trim().replace(',', '.')
        if (latStr.isEmpty() || lngStr.isEmpty()) {
            return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        }
        val lat = latStr.toDoubleOrNull()
        val lng = lngStr.toDoubleOrNull()
        if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            return QrBuildResult.Invalid(R.string.qr_err_invalid_geo)
        }
        return QrBuildResult.Success("geo:$lat,$lng", ScanContentType.GEO, "geo")
    }

    private fun buildEvent(
        rawTitle: String,
        rawStart: String,
        rawEnd: String,
        rawLocation: String,
        rawNotes: String
    ): QrBuildResult {
        val title = rawTitle.trim()
        val startInput = rawStart.trim()
        val endInput = rawEnd.trim()
        if (title.isEmpty() || startInput.isEmpty()) {
            return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        }
        val dtStart = formatICalDate(startInput) ?: return QrBuildResult.Invalid(R.string.qr_err_invalid_event_date)
        val dtEnd = if (endInput.isEmpty()) {
            dtStart
        } else {
            formatICalDate(endInput) ?: return QrBuildResult.Invalid(R.string.qr_err_invalid_event_date)
        }

        val lines = mutableListOf(
            "BEGIN:VEVENT",
            "SUMMARY:${escapeVCard(title)}",
            "DTSTART:$dtStart",
            "DTEND:$dtEnd"
        )
        if (rawLocation.isNotBlank()) lines.add("LOCATION:${escapeVCard(rawLocation.trim())}")
        if (rawNotes.isNotBlank()) lines.add("DESCRIPTION:${escapeVCard(rawNotes.trim())}")
        lines.add("END:VEVENT")
        return QrBuildResult.Success(lines.joinToString("\n"), ScanContentType.TEXT, "event")
    }

    private fun buildSocial(tag: String, raw: String, prefix: String): QrBuildResult {
        val input = raw.trim()
        if (input.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        if (input.startsWith("http://", ignoreCase = true) || input.startsWith("https://", ignoreCase = true)) {
            return QrBuildResult.Success(input, ScanContentType.URL, tag)
        }
        val handle = input.removePrefix("@").trim('/').replace(" ", "")
        if (handle.isEmpty()) return QrBuildResult.Invalid(R.string.qr_err_invalid_handle)
        return QrBuildResult.Success("$prefix$handle", ScanContentType.URL, tag)
    }

    private fun buildYouTube(raw: String): QrBuildResult {
        val input = raw.trim()
        if (input.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        if (input.startsWith("http://", ignoreCase = true) || input.startsWith("https://", ignoreCase = true)) {
            return QrBuildResult.Success(input, ScanContentType.URL, "youtube")
        }
        val cleaned = input.trim('/').replace(" ", "")
        val payload = if (cleaned.startsWith("@")) {
            "https://www.youtube.com/$cleaned"
        } else {
            "https://www.youtube.com/@$cleaned"
        }
        return QrBuildResult.Success(payload, ScanContentType.URL, "youtube")
    }

    private fun buildLinkedIn(raw: String): QrBuildResult {
        val input = raw.trim()
        if (input.isEmpty()) return QrBuildResult.Empty(R.string.qr_hint_enter_fields)
        if (input.startsWith("http://", ignoreCase = true) || input.startsWith("https://", ignoreCase = true)) {
            return QrBuildResult.Success(input, ScanContentType.URL, "linkedin")
        }
        val cleaned = input.removePrefix("@").removePrefix("in/").trim('/').replace(" ", "")
        if (cleaned.isEmpty()) return QrBuildResult.Invalid(R.string.qr_err_invalid_handle)
        return QrBuildResult.Success("https://www.linkedin.com/in/$cleaned", ScanContentType.URL, "linkedin")
    }

    private fun escapeWifiField(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace(":", "\\:")
            .replace("\"", "\\\"")

    private fun escapeVCard(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace("\n", "\\n")

    private fun urlEncode(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8").replace("+", "%20") }.getOrDefault(value)

    private fun formatICalDate(raw: String): String? {
        val trimmed = raw.trim()
        // Accept already formatted iCal timestamp: YYYYMMDDTHHMMSSZ or YYYYMMDD
        val compactRegex = Regex("^\\d{8}(T\\d{6}Z?)?$")
        if (compactRegex.matches(trimmed)) return trimmed

        val patterns = listOf(
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = runCatching { sdf.parse(trimmed) }.getOrNull() ?: continue
            val outPattern = if (pattern == "yyyy-MM-dd") "yyyyMMdd" else "yyyyMMdd'T'HHmmss'Z'"
            val outFormat = SimpleDateFormat(outPattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return outFormat.format(parsed)
        }
        return null
    }
}
