package com.putonaclinic.app.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.putonaclinic.app.data.ClinicSettings
import com.putonaclinic.app.domain.PhoneNumbers
import com.putonaclinic.app.ui.components.FormColumn
import com.putonaclinic.app.ui.components.appContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val store = appContainer().settings
    val current = remember { store.settings.value }
    var doctor by remember { mutableStateOf(current.doctorName) }
    var clinic by remember { mutableStateOf(current.clinicName) }
    var whatsapp by remember { mutableStateOf(current.doctorWhatsApp) }
    var cc by remember { mutableStateOf(current.defaultCountryCode) }
    var currency by remember { mutableStateOf(current.currencySymbol) }
    var template by remember { mutableStateOf(current.reminderTemplate) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        FormColumn(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            OutlinedTextField(doctor, { doctor = it }, label = { Text("Doctor name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(clinic, { clinic = it }, label = { Text("Clinic name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                whatsapp, { whatsapp = it }, label = { Text("Doctor's WhatsApp number") }, singleLine = true,
                supportingText = { Text("New WhatsApp bookings will be announced to this number (needs the Phase 2 server)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                cc, { v -> cc = v.filter { it.isDigit() }.take(4) }, label = { Text("Default country code") }, prefix = { Text("+") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(currency, { currency = it.take(4) }, label = { Text("Currency symbol") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                template, { template = it }, label = { Text("Reminder message") }, minLines = 4,
                supportingText = { Text("Placeholders: {patient} {doctor} {clinic} {date} {time}") },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "All data is stored only on this phone for now.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = {
                    store.save(
                        ClinicSettings(
                            doctorName = doctor.trim(),
                            clinicName = clinic.trim(),
                            doctorWhatsApp = PhoneNumbers.normalize(whatsapp, cc) ?: whatsapp.trim(),
                            defaultCountryCode = cc.ifBlank { "91" },
                            currencySymbol = currency.ifBlank { "₹" },
                            reminderTemplate = template.ifBlank { ClinicSettings.DEFAULT_TEMPLATE },
                        ),
                    )
                    onBack()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
    }
}
