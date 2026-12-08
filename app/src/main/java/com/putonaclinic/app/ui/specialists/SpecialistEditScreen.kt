package com.putonaclinic.app.ui.specialists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.components.AmountField
import com.putonaclinic.app.ui.components.FormColumn
import com.putonaclinic.app.ui.components.PhoneField
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpecialistEditScreen(specialistId: Long, onDone: () -> Unit) {
    val container = appContainer()
    val vm: SpecialistsViewModel = viewModel { SpecialistsViewModel(container) }
    val existing by remember(specialistId) { if (specialistId > 0) vm.specialist(specialistId) else flowOf(null) }
        .collectAsState(initial = null)
    val cur = clinicSettings().currencySymbol
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var specialty by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var fee by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(existing) {
        existing?.let {
            name = it.name; specialty = it.specialty; phone = it.phone; email = it.email; notes = it.notes
            fee = if (it.defaultFeeMinor > 0) Money.toInput(it.defaultFeeMinor) else ""
        }
    }
    val feeMinor = if (fee.isBlank()) 0L else Money.parseToMinor(fee)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (specialistId > 0) "Edit visiting doctor" else "New visiting doctor") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        FormColumn(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            OutlinedTextField(name, { name = it }, label = { Text("Doctor's name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(specialty, { specialty = it }, label = { Text("Speciality") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SpecialistsViewModel.SPECIALTIES.forEach { s ->
                    FilterChip(selected = specialty == s, onClick = { specialty = s }, label = { Text(s) })
                }
            }
            PhoneField(phone, { phone = it }, "Mobile number")
            OutlinedTextField(
                email, { email = it }, label = { Text("Email (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
            )
            AmountField(fee, { fee = it }, "Usual fee per visit", cur)
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes (e.g. visits every Saturday)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                enabled = name.isNotBlank() && feeMinor != null,
                onClick = {
                    scope.launch {
                        error = vm.save(existing, name, specialty, phone, email, feeMinor ?: 0, notes)
                        if (error == null) onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
    }
}
