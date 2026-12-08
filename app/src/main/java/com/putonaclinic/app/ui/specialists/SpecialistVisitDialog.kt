package com.putonaclinic.app.ui.specialists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.putonaclinic.app.data.Specialist
import com.putonaclinic.app.data.SpecialistVisit
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.components.AmountField
import com.putonaclinic.app.ui.components.DateField
import com.putonaclinic.app.util.Dates
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Add or edit a specialist's visit. [specialists] lists who can be picked; when it has a single
 * entry (opened from a specialist's page) the picker is hidden.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpecialistVisitDialog(
    specialists: List<Specialist>,
    existing: SpecialistVisit?,
    defaultDate: LocalDate,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (SpecialistVisit) -> Unit,
    onDelete: ((SpecialistVisit) -> Unit)?,
) {
    val zone = ZoneId.systemDefault()
    val start = existing?.let { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDateTime() }
    var specialistId by remember { mutableStateOf(existing?.specialistId ?: specialists.singleOrNull()?.id) }
    var day by remember { mutableStateOf(start?.toLocalDate()?.toEpochDay() ?: defaultDate.toEpochDay()) }
    var time by remember { mutableStateOf(start?.toLocalTime() ?: LocalTime.of(10, 0)) }
    var hours by remember { mutableIntStateOf((existing?.durationMinutes ?: 120) / 60) }
    var fee by remember {
        mutableStateOf(
            (existing?.feeMinor ?: specialists.singleOrNull()?.defaultFeeMinor ?: 0L).let { if (it > 0) Money.toInput(it) else "" },
        )
    }
    var paid by remember { mutableStateOf(existing?.paid ?: false) }
    var cancelled by remember { mutableStateOf(existing?.cancelled ?: false) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var pickTime by remember { mutableStateOf(false) }
    val feeMinor = if (fee.isBlank()) 0L else Money.parseToMinor(fee)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Specialist visit" else "Edit visit") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (specialists.isEmpty()) {
                    Text("Add a visiting doctor first under Partners → Visiting doctors.", color = MaterialTheme.colorScheme.error)
                } else if (specialists.size > 1) {
                    Text("Doctor", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        specialists.forEach { s ->
                            FilterChip(
                                selected = specialistId == s.id,
                                onClick = {
                                    specialistId = s.id
                                    if (existing == null && s.defaultFeeMinor > 0) fee = Money.toInput(s.defaultFeeMinor)
                                },
                                label = { Text(if (s.specialty.isBlank()) s.name else "${s.name} · ${s.specialty}") },
                            )
                        }
                    }
                }
                DateField(day, { day = it }, "Date")
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = time.format(Dates.timeFmt), onValueChange = {}, readOnly = true, label = { Text("Arrives at") },
                        trailingIcon = { Icon(Icons.Filled.Schedule, null) }, modifier = Modifier.fillMaxWidth(),
                    )
                    Box(Modifier.matchParentSize().clickable { pickTime = true })
                }
                Text("Hours at clinic", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3, 4, 6, 8).forEach { h ->
                        FilterChip(selected = hours == h, onClick = { hours = h }, label = { Text("${h}h") })
                    }
                }
                AmountField(fee, { fee = it }, "Fee paid to doctor", currency)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = paid, onCheckedChange = { paid = it })
                    Text("Fee paid")
                }
                if (existing != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = cancelled, onCheckedChange = { cancelled = it })
                        Text("Visit cancelled (fee not counted)")
                    }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = specialistId != null && feeMinor != null,
                onClick = {
                    val id = specialistId ?: return@TextButton
                    val startMillis = LocalDate.ofEpochDay(day).atTime(time).atZone(zone).toInstant().toEpochMilli()
                    onSave(
                        (existing ?: SpecialistVisit(specialistId = id, startMillis = startMillis)).copy(
                            specialistId = id, startMillis = startMillis, durationMinutes = hours * 60,
                            feeMinor = feeMinor ?: 0, paid = paid, cancelled = cancelled, notes = notes.trim(),
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(onClick = { onDelete(existing) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )

    if (pickTime) {
        val state = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = { TextButton(onClick = { time = LocalTime.of(state.hour, state.minute); pickTime = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}
