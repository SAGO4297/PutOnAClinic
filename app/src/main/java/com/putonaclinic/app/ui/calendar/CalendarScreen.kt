package com.putonaclinic.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.data.Appointment
import com.putonaclinic.app.data.SpecialistVisit
import com.putonaclinic.app.data.VisitWithSpecialist
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.domain.PhoneNumbers
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
import com.putonaclinic.app.ui.specialists.SpecialistVisitDialog
import com.putonaclinic.app.util.Dates
import com.putonaclinic.app.util.Messaging
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

private enum class Channel { SMS, WHATSAPP }

/** One row of the day agenda: a patient appointment or a visiting doctor's visit. */
private sealed interface AgendaItem {
    val startMillis: Long
    val key: String

    data class Appt(val a: Appointment) : AgendaItem {
        override val startMillis get() = a.startMillis
        override val key get() = "a${a.id}"
    }

    data class Visit(val v: VisitWithSpecialist) : AgendaItem {
        override val startMillis get() = v.visit.startMillis
        override val key get() = "v${v.visit.id}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen() {
    val container = appContainer()
    val vm: CalendarViewModel = viewModel { CalendarViewModel(container) }
    val month by vm.month.collectAsStateWithLifecycle()
    val selected by vm.selectedDate.collectAsStateWithLifecycle()
    val monthAppts by vm.monthAppointments.collectAsStateWithLifecycle()
    val monthVisits by vm.monthVisits.collectAsStateWithLifecycle()
    val specialists by vm.specialists.collectAsStateWithLifecycle()
    val cur = clinicSettings().currencySymbol
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Appointment?>(null) }
    var creating by remember { mutableStateOf(false) }
    var editingVisit by remember { mutableStateOf<SpecialistVisit?>(null) }
    var creatingVisit by remember { mutableStateOf(false) }
    var pendingReminder by remember { mutableStateOf<Pair<Appointment, Channel>?>(null) }

    val apptDays = remember(monthAppts) {
        monthAppts.filter { it.status != Appointment.STATUS_CANCELLED }.groupBy { CalendarViewModel.dateOf(it.startMillis) }.keys
    }
    val visitDays = remember(monthVisits) {
        monthVisits.filter { !it.visit.cancelled }.map { CalendarViewModel.dateOf(it.visit.startMillis) }.toSet()
    }
    val dayItems: List<AgendaItem> = remember(monthAppts, monthVisits, selected) {
        (monthAppts.filter { CalendarViewModel.dateOf(it.startMillis) == selected }.map { AgendaItem.Appt(it) } +
            monthVisits.filter { CalendarViewModel.dateOf(it.visit.startMillis) == selected }.map { AgendaItem.Visit(it) })
            .sortedBy { it.startMillis }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calendar") },
                actions = {
                    IconButton(onClick = { vm.select(LocalDate.now()) }) { Icon(Icons.Filled.Today, contentDescription = "Today") }
                },
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SmallFloatingActionButton(
                    onClick = { creatingVisit = true },
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ) { Icon(Icons.Filled.MedicalServices, contentDescription = "New visiting doctor visit") }
                FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, contentDescription = "New appointment") }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            MonthHeader(month, onPrev = { vm.changeMonth(-1) }, onNext = { vm.changeMonth(1) })
            MonthGrid(month, selected, apptDays, visitDays, onSelect = vm::select)
            Legend()
            HorizontalDivider(Modifier.padding(top = 4.dp))
            Text(
                selected.format(Dates.dayFmt),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp),
            )
            if (dayItems.isEmpty()) {
                EmptyState("Nothing booked. Tap + for a patient, or the doctor's bag icon for a visiting doctor.")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 140.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(dayItems, key = { it.key }) { item ->
                        when (item) {
                            is AgendaItem.Appt -> AppointmentCard(
                                item.a,
                                onClick = { editing = item.a },
                                onSms = { pendingReminder = item.a to Channel.SMS },
                                onWhatsApp = { pendingReminder = item.a to Channel.WHATSAPP },
                            )
                            is AgendaItem.Visit -> VisitCard(item.v, cur, onClick = { editingVisit = item.v.visit })
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        AppointmentDialog(vm = vm, existing = editing, defaultDate = selected, onDismiss = { creating = false; editing = null })
    }

    if (creatingVisit || editingVisit != null) {
        SpecialistVisitDialog(
            specialists = specialists,
            existing = editingVisit,
            defaultDate = selected,
            currency = cur,
            onDismiss = { creatingVisit = false; editingVisit = null },
            onSave = { vm.saveVisit(it); creatingVisit = false; editingVisit = null },
            onDelete = { vm.deleteVisit(it); editingVisit = null },
        )
    }

    pendingReminder?.let { (appt, channel) ->
        ReminderConfirmDialog(
            appointment = appt,
            channel = channel,
            message = vm.reminderText(appt),
            onDismiss = { pendingReminder = null },
            onSend = {
                val opened = when (channel) {
                    Channel.SMS -> Messaging.openSms(context, appt.patientPhone, vm.reminderText(appt))
                    Channel.WHATSAPP -> Messaging.openWhatsApp(context, appt.patientPhone, vm.reminderText(appt))
                }
                if (opened) vm.markReminderSent(appt)
                pendingReminder = null
            },
        )
    }
}

/** Shows exactly who and which number the reminder goes to before leaving the app. */
@Composable
private fun ReminderConfirmDialog(
    appointment: Appointment,
    channel: Channel,
    message: String,
    onDismiss: () -> Unit,
    onSend: () -> Unit,
) {
    val valid = PhoneNumbers.isValid(appointment.patientPhone)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (channel == Channel.SMS) "Send SMS reminder" else "Send WhatsApp reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("To ${appointment.patientName}", fontWeight = FontWeight.SemiBold)
                Text(appointment.patientPhone, style = MaterialTheme.typography.titleMedium)
                if (!valid) {
                    Text(
                        "This number doesn't look valid. Edit the patient's number in Patients before sending.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = onSend, enabled = valid || channel == Channel.SMS) {
                Text(if (channel == Channel.SMS) "Open SMS" else "Open WhatsApp")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MonthHeader(month: YearMonth, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month") }
        Text(
            month.format(Dates.monthFmt),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month") }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    selected: LocalDate,
    apptDays: Set<LocalDate>,
    visitDays: Set<LocalDate>,
    onSelect: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    // Monday-first grid.
    val leading = month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
    val cells = leading + month.lengthOfMonth()
    val rows = (cells + 6) / 7
    Column(Modifier.padding(horizontal = 8.dp)) {
        Row {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(
                    it,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        for (r in 0 until rows) {
            Row {
                for (c in 0 until 7) {
                    val dayNum = r * 7 + c - leading + 1
                    Box(Modifier.weight(1f).aspectRatio(1.2f), contentAlignment = Alignment.Center) {
                        if (dayNum in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayNum)
                            DayCell(date, date == selected, date == today, date in apptDays, date in visitDays) { onSelect(date) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, isSelected: Boolean, isToday: Boolean, hasAppts: Boolean, hasVisit: Boolean, onClick: () -> Unit) {
    val bg = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }
    val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.size(42.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(date.dayOfMonth.toString(), color = fg, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (hasAppts) {
                Box(
                    Modifier.size(5.dp).clip(CircleShape)
                        .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary),
                )
            }
            if (hasVisit) VisitMarker(onSelected = isSelected)
        }
    }
}

/** Visiting-doctor marker: a short bar in the tertiary (slate blue) tone, so it differs by shape and colour. */
@Composable
private fun VisitMarker(onSelected: Boolean = false) {
    Box(
        Modifier.width(10.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
            .background(if (onSelected) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.tertiary),
    )
}

@Composable
private fun Legend() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            Spacer(Modifier.width(6.dp))
            Text("Patients", style = MaterialTheme.typography.labelSmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            VisitMarker()
            Spacer(Modifier.width(6.dp))
            Text("Visiting doctor", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VisitCard(item: VisitWithSpecialist, currency: String, onClick: () -> Unit) {
    val v = item.visit
    val endMillis = v.startMillis + v.durationMinutes * 60_000L
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(MaterialTheme.colorScheme.tertiary))
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.MedicalServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "VISITING DOCTOR · ${Dates.formatTime(v.startMillis)}–${Dates.formatTime(endMillis)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Text(
                    item.specialistName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (v.cancelled) TextDecoration.LineThrough else null,
                )
                Text(
                    listOf(
                        item.specialty,
                        if (v.cancelled) "Cancelled" else "Fee ${Money.format(v.feeMinor, currency)} · ${if (v.paid) "paid" else "due"}",
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (v.notes.isNotBlank()) Text(v.notes, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppointmentCard(a: Appointment, onClick: () -> Unit, onSms: () -> Unit, onWhatsApp: () -> Unit) {
    val cancelled = a.status == Appointment.STATUS_CANCELLED
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${Dates.formatTime(a.startMillis)} · ${a.durationMinutes} min",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (a.source == "WHATSAPP") Text("via WhatsApp", style = MaterialTheme.typography.labelSmall)
                if (a.status != Appointment.STATUS_SCHEDULED) {
                    Text(" ${a.status.lowercase().replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                a.patientName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textDecoration = if (cancelled) TextDecoration.LineThrough else null,
            )
            Text(a.patientPhone, style = MaterialTheme.typography.bodySmall)
            if (a.notes.isNotBlank()) Text(a.notes, style = MaterialTheme.typography.bodySmall)
            if (!cancelled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    AssistChip(onClick = onSms, label = { Text("SMS reminder") }, leadingIcon = { Icon(Icons.Filled.Sms, null) })
                    AssistChip(onClick = onWhatsApp, label = { Text("WhatsApp") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, null) })
                }
                a.reminderSentAt?.let {
                    Text(
                        "Reminder opened ${CalendarViewModel.dateOf(it).format(Dates.dayFmt)} ${Dates.formatTime(it)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
