package com.putonaclinic.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.util.Dates
import com.putonaclinic.app.util.Messaging
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen() {
    val container = appContainer()
    val vm: CalendarViewModel = viewModel { CalendarViewModel(container) }
    val month by vm.month.collectAsStateWithLifecycle()
    val selected by vm.selectedDate.collectAsStateWithLifecycle()
    val monthAppts by vm.monthAppointments.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Appointment?>(null) }
    var creating by remember { mutableStateOf(false) }

    val byDay = remember(monthAppts) {
        monthAppts.filter { it.status != Appointment.STATUS_CANCELLED }.groupBy { CalendarViewModel.dateOf(it.startMillis) }
    }
    val dayAppts = monthAppts.filter { CalendarViewModel.dateOf(it.startMillis) == selected }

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
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, contentDescription = "New appointment") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            MonthHeader(month, onPrev = { vm.changeMonth(-1) }, onNext = { vm.changeMonth(1) })
            MonthGrid(month, selected, byDay.mapValues { it.value.size }, onSelect = vm::select)
            HorizontalDivider(Modifier.padding(top = 8.dp))
            Text(
                selected.format(Dates.dayFmt),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp),
            )
            if (dayAppts.isEmpty()) {
                EmptyState("No appointments. Tap + to book one.")
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 4.dp, 16.dp, 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(dayAppts, key = { it.id }) { a ->
                        AppointmentCard(
                            a,
                            onClick = { editing = a },
                            onSms = {
                                if (Messaging.openSms(context, a.patientPhone, vm.reminderText(a))) vm.markReminderSent(a)
                            },
                            onWhatsApp = {
                                if (Messaging.openWhatsApp(context, a.patientPhone, vm.reminderText(a))) vm.markReminderSent(a)
                            },
                        )
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        AppointmentDialog(
            vm = vm,
            existing = editing,
            defaultDate = selected,
            onDismiss = { creating = false; editing = null },
        )
    }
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
private fun MonthGrid(month: YearMonth, selected: LocalDate, counts: Map<LocalDate, Int>, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    // Monday-first grid.
    val leading = (month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value)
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
                            DayCell(date, date == selected, date == today, counts[date] ?: 0) { onSelect(date) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, isSelected: Boolean, isToday: Boolean, count: Int, onClick: () -> Unit) {
    val bg = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }
    val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.size(40.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(date.dayOfMonth.toString(), color = fg, style = MaterialTheme.typography.bodyMedium)
        if (count > 0) {
            Box(
                Modifier.size(5.dp).clip(CircleShape)
                    .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary),
            )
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
