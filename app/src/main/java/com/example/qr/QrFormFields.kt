package com.example.qr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun QrDynamicFormFields(
    type: QrType,
    form: QrFormState,
    onFormChange: ((QrFormState) -> QrFormState) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (type) {
            QrType.TEXT -> {
                QrTextField(
                    value = form.text,
                    onValueChange = { v -> onFormChange { it.copy(text = v) } },
                    label = stringResource(R.string.qr_field_text),
                    singleLine = false,
                    minLines = 3
                )
            }

            QrType.URL -> {
                QrTextField(
                    value = form.url,
                    onValueChange = { v -> onFormChange { it.copy(url = v) } },
                    label = stringResource(R.string.qr_field_url),
                    keyboardType = KeyboardType.Uri
                )
            }

            QrType.PHONE -> {
                QrTextField(
                    value = form.phone,
                    onValueChange = { v -> onFormChange { it.copy(phone = v) } },
                    label = stringResource(R.string.qr_field_phone),
                    keyboardType = KeyboardType.Phone
                )
            }

            QrType.SMS -> {
                QrTextField(
                    value = form.phone,
                    onValueChange = { v -> onFormChange { it.copy(phone = v) } },
                    label = stringResource(R.string.qr_field_phone),
                    keyboardType = KeyboardType.Phone
                )
                QrTextField(
                    value = form.smsMessage,
                    onValueChange = { v -> onFormChange { it.copy(smsMessage = v) } },
                    label = stringResource(R.string.qr_field_sms_msg),
                    singleLine = false,
                    minLines = 2
                )
            }

            QrType.EMAIL -> {
                QrTextField(
                    value = form.email,
                    onValueChange = { v -> onFormChange { it.copy(email = v) } },
                    label = stringResource(R.string.qr_field_email),
                    keyboardType = KeyboardType.Email
                )
                QrTextField(
                    value = form.emailSubject,
                    onValueChange = { v -> onFormChange { it.copy(emailSubject = v) } },
                    label = stringResource(R.string.qr_field_email_subject)
                )
                QrTextField(
                    value = form.emailBody,
                    onValueChange = { v -> onFormChange { it.copy(emailBody = v) } },
                    label = stringResource(R.string.qr_field_email_body),
                    singleLine = false,
                    minLines = 2
                )
            }

            QrType.WIFI -> {
                QrTextField(
                    value = form.wifiSsid,
                    onValueChange = { v -> onFormChange { it.copy(wifiSsid = v) } },
                    label = stringResource(R.string.qr_field_wifi_ssid)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WifiEncryption.entries.forEach { enc ->
                        FilterChip(
                            selected = form.wifiEncryption == enc,
                            onClick = { onFormChange { it.copy(wifiEncryption = enc) } },
                            label = { Text(stringResource(enc.labelRes)) }
                        )
                    }
                }
                if (form.wifiEncryption != WifiEncryption.NONE) {
                    OutlinedTextField(
                        value = form.wifiPassword,
                        onValueChange = { v -> onFormChange { it.copy(wifiPassword = v) } },
                        label = { Text(stringResource(R.string.qr_field_wifi_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = stringResource(R.string.qr_field_wifi_hidden))
                    Switch(
                        checked = form.wifiHidden,
                        onCheckedChange = { checked -> onFormChange { it.copy(wifiHidden = checked) } }
                    )
                }
            }

            QrType.WHATSAPP -> {
                QrTextField(
                    value = form.whatsappPhone,
                    onValueChange = { v -> onFormChange { it.copy(whatsappPhone = v) } },
                    label = stringResource(R.string.qr_field_wa_phone),
                    keyboardType = KeyboardType.Phone
                )
                QrTextField(
                    value = form.whatsappMessage,
                    onValueChange = { v -> onFormChange { it.copy(whatsappMessage = v) } },
                    label = stringResource(R.string.qr_field_wa_msg),
                    singleLine = false,
                    minLines = 2
                )
            }

            QrType.VCARD -> {
                QrTextField(
                    value = form.vcardName,
                    onValueChange = { v -> onFormChange { it.copy(vcardName = v) } },
                    label = stringResource(R.string.qr_field_vcard_name)
                )
                QrTextField(
                    value = form.vcardPhone,
                    onValueChange = { v -> onFormChange { it.copy(vcardPhone = v) } },
                    label = stringResource(R.string.qr_field_vcard_phone),
                    keyboardType = KeyboardType.Phone
                )
                QrTextField(
                    value = form.vcardEmail,
                    onValueChange = { v -> onFormChange { it.copy(vcardEmail = v) } },
                    label = stringResource(R.string.qr_field_vcard_email),
                    keyboardType = KeyboardType.Email
                )
                QrTextField(
                    value = form.vcardCompany,
                    onValueChange = { v -> onFormChange { it.copy(vcardCompany = v) } },
                    label = stringResource(R.string.qr_field_vcard_company)
                )
            }

            QrType.GEO -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QrTextField(
                        value = form.latitude,
                        onValueChange = { v -> onFormChange { it.copy(latitude = v) } },
                        label = stringResource(R.string.qr_field_geo_lat),
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.weight(1f)
                    )
                    QrTextField(
                        value = form.longitude,
                        onValueChange = { v -> onFormChange { it.copy(longitude = v) } },
                        label = stringResource(R.string.qr_field_geo_lng),
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            QrType.EVENT -> {
                QrTextField(
                    value = form.eventTitle,
                    onValueChange = { v -> onFormChange { it.copy(eventTitle = v) } },
                    label = stringResource(R.string.qr_field_event_title)
                )
                QrTextField(
                    value = form.eventStart,
                    onValueChange = { v -> onFormChange { it.copy(eventStart = v) } },
                    label = stringResource(R.string.qr_field_event_start)
                )
                QrTextField(
                    value = form.eventEnd,
                    onValueChange = { v -> onFormChange { it.copy(eventEnd = v) } },
                    label = stringResource(R.string.qr_field_event_end)
                )
                QrTextField(
                    value = form.eventLocation,
                    onValueChange = { v -> onFormChange { it.copy(eventLocation = v) } },
                    label = stringResource(R.string.qr_field_event_location)
                )
                QrTextField(
                    value = form.eventNotes,
                    onValueChange = { v -> onFormChange { it.copy(eventNotes = v) } },
                    label = stringResource(R.string.qr_field_event_notes),
                    singleLine = false,
                    minLines = 2
                )
            }

            QrType.TELEGRAM, QrType.YOUTUBE, QrType.INSTAGRAM, QrType.LINKEDIN -> {
                QrTextField(
                    value = form.socialHandle,
                    onValueChange = { v -> onFormChange { it.copy(socialHandle = v) } },
                    label = stringResource(R.string.qr_field_social),
                    keyboardType = KeyboardType.Uri
                )
            }
        }
    }
}

@Composable
private fun QrTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    )
}
