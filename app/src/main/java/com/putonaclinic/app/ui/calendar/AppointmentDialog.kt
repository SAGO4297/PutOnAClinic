package com.putonaclinic.app.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.putonaclinic.app.data.Appointment
import com.putonaclinic.app.data.Patient
import com.putonaclinic.app.ui.components.DateField
import com.putonaclinic.app.util.Dates
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppointmentDialog(vm: CalendarViewModel, existing: Appointment?, defaultDate: LocalDate, onDismiss: () -> Unit) {
    val patients by vm.patients.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    val initialDateTime = existing?.let { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDateTime() }

    var day by remember { mutableStateOf(initialDateTime?.toLocalDate()?.toEpochDay() ?: defaultDate.toEpochDay()) }
    var time by remember { mutableStateOf(initialDateTime?.toLocalTime() ?: LocalTime.of(10, 0)) }
    var duration by remember { mutableIntStateOf(existing?.durationMinutes ?: 15) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var chosen by remember { mutableStateOf<Patient?>(null) }
    var name by remember { mutableStateOf(existing?.patientName ?: "") }
    var phone by remember { mutableStateOf(existing?.patientPhone ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var pickTime by remember { mutableStateOf(false) }

    LaunchedEffect(patients, existing) {
        if (chosen == null && existing?.patientId != null) chosen = patients.find { it.id == existing.patientId }
    }

    val suggestions = remember(name, patients, chosen) {
        if (chosen != null || name.length < 2) emptyList()
        else patients.filter { it.name.contains(name, true) || it.phone.contains(name) }.take(5)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New appointment" else "Edit appointment") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val c = chosen
                if (c != null) {
                    OutlinedTextField(
                        value = "${c.name} (${c.phone})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Patient") },
                        trailingIcon = {
                            IconButton(onClick = { chosen = null; name = ""; phone = "" }) { Icon(Icons.Filled.Close, "Change patient") }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        name, { name = it }, label = { Text("Patient name (search or new)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(Modifier.heightIn(max = 220.dp)) {
                        suggestions.forEach { p ->
                            DropdownMenuItem(text = { Text("${p.name} · ${p.phone}") }, onClick = { chosen = p })
                        }
                    }
                    OutlinedTextField(
                        phone, { phone = it }, label = { Text("Mobile (new patients are saved automatically)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                DateField(day, { day = it }, "Date")
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = time.format(Dates.timeFmt), onValueChange = {}, readOnly = true, label = { Text("Time") },
                        trailingIcon = { Icon(Icons.Filled.Schedule, null) }, modifier = Modifier.fillMaxWidth(),
                    )
                    Box(Modifier.matchParentSize().clickable { pickTime = true })
                }
                Text("Duration", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 15, 20, 30, 45, 60).forEach { m ->
                        FilterChip(selected = duration == m, onClick = { duration = m }, label = { Text("$m min") })
                    }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val start = LocalDate.ofEpochDay(day).atTime(time).atZone(zone).toInstant().toEpochMilli()
                    error = vm.save(existing, chosen, name, phone, start, duration, notes)
                    if (error == null) onDismiss()
                }
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    if (existing.status == Appointment.STATUS_SCHEDULED) {
                        TextButton(onClick = { vm.setStatus(existing, Appointment.STATUS_COMPLETED); onDismiss() }) { Text("Done") }
                        TextButton(onClick = { vm.setStatus(existing, Appointment.STATUS_CANCELLED); onDismiss() }) {
                            Text("Cancel appt", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        TextButton(onClick = { vm.delete(existing); onDismiss() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )

    if (pickTime) {
        val state = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = { time = LocalTime.of(state.hour, state.minute); pickTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}
