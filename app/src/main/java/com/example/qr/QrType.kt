package com.example.qr

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class QrType(
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    TEXT(R.string.qr_type_text, Icons.Filled.TextFields),
    URL(R.string.qr_type_url, Icons.Filled.Link),
    WIFI(R.string.qr_type_wifi, Icons.Filled.Wifi),
    WHATSAPP(R.string.qr_type_whatsapp, Icons.Filled.Chat),
    PHONE(R.string.qr_type_phone, Icons.Filled.Phone),
    SMS(R.string.qr_type_sms, Icons.Filled.Sms),
    EMAIL(R.string.qr_type_email, Icons.Filled.Email),
    VCARD(R.string.qr_type_vcard, Icons.Filled.ContactPhone),
    GEO(R.string.qr_type_geo, Icons.Filled.LocationOn),
    EVENT(R.string.qr_type_event, Icons.Filled.Event),
    TELEGRAM(R.string.qr_type_telegram, Icons.Filled.Send),
    YOUTUBE(R.string.qr_type_youtube, Icons.Filled.PlayCircle),
    INSTAGRAM(R.string.qr_type_instagram, Icons.Filled.AlternateEmail),
    LINKEDIN(R.string.qr_type_linkedin, Icons.Filled.Business)
}

enum class WifiEncryption(val code: String, @StringRes val labelRes: Int) {
    WPA("WPA", R.string.qr_wifi_wpa),
    WEP("WEP", R.string.qr_wifi_wep),
    NONE("nopass", R.string.qr_wifi_open)
}

enum class QrEccLevel(val label: String, val zxingLevel: ErrorCorrectionLevel) {
    L("L (7%)", ErrorCorrectionLevel.L),
    M("M (15%)", ErrorCorrectionLevel.M),
    Q("Q (25%)", ErrorCorrectionLevel.Q),
    H("H (30%)", ErrorCorrectionLevel.H)
}

data class QrColorPreset(
    val id: String,
    @StringRes val labelRes: Int,
    val foregroundArgb: Int,
    val backgroundArgb: Int
) {
    val foregroundColor: Color get() = Color(foregroundArgb)
    val backgroundColor: Color get() = Color(backgroundArgb)

    companion object {
        val ALL = listOf(
            QrColorPreset("classic", R.string.qr_color_classic, 0xFF000000.toInt(), 0xFFFFFFFF.toInt()),
            QrColorPreset("emerald", R.string.qr_color_emerald, 0xFF065F46.toInt(), 0xFFFFFFFF.toInt()),
            QrColorPreset("navy", R.string.qr_color_navy, 0xFF0F2942.toInt(), 0xFFFFFFFF.toInt()),
            QrColorPreset("crimson", R.string.qr_color_crimson, 0xFF7F1D1D.toInt(), 0xFFFFFFFF.toInt()),
            QrColorPreset("dark", R.string.qr_color_dark, 0xFFFFFFFF.toInt(), 0xFF0B0F14.toInt()),
            QrColorPreset("mint_dark", R.string.qr_color_mint_dark, 0xFF34D399.toInt(), 0xFF0B0F14.toInt())
        )
    }
}

data class QrFormState(
    val text: String = "",
    val url: String = "",
    val phone: String = "",
    val smsMessage: String = "",
    val email: String = "",
    val emailSubject: String = "",
    val emailBody: String = "",
    val wifiSsid: String = "",
    val wifiPassword: String = "",
    val wifiEncryption: WifiEncryption = WifiEncryption.WPA,
    val wifiHidden: Boolean = false,
    val whatsappPhone: String = "",
    val whatsappMessage: String = "",
    val vcardName: String = "",
    val vcardPhone: String = "",
    val vcardEmail: String = "",
    val vcardCompany: String = "",
    val latitude: String = "",
    val longitude: String = "",
    val eventTitle: String = "",
    val eventStart: String = "",
    val eventEnd: String = "",
    val eventLocation: String = "",
    val eventNotes: String = "",
    val socialHandle: String = ""
)

data class QrStyleOptions(
    val sizePx: Int = 1024,
    val quietZoneModules: Int = 3,
    val eccLevel: QrEccLevel = QrEccLevel.M,
    val colorPreset: QrColorPreset = QrColorPreset.ALL.first(),
    val hasLogo: Boolean = false
)
