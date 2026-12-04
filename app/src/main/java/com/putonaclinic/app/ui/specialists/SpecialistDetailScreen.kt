package com.putonaclinic.app.ui.specialists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.data.SpecialistVisit
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.calendar.CalendarViewModel
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
import com.putonaclinic.app.ui.theme.ExpenseRed
import com.putonaclinic.app.ui.theme.IncomeGreen
import com.putonaclinic.app.util.Dates
import com.putonaclinic.app.util.Messaging
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpecialistDetailScreen(specialistId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val container = appContainer()
    val vm: SpecialistsViewModel = viewModel { SpecialistsViewModel(container) }
    val specialist by remember(specialistId) { vm.specialist(specialistId) }.collectAsState(initial = null)
    val visits by remember(specialistId) { vm.visits(specialistId) }.collectAsState(initial = emptyList())
    val cur = clinicSettings().currencySymbol
    val context = LocalContext.current
    var editing by remember { mutableStateOf<SpecialistVisit?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(specialist?.name ?: "Visiting doctor")
                        specialist?.specialty?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    specialist?.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                        IconButton(onClick = { Messaging.dial(context, phone) }) { Icon(Icons.Filled.Call, contentDescription = "Call") }
                        IconButton(onClick = { Messaging.openWhatsApp(context, phone, "") }) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "WhatsApp")
                        }
                    }
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Filled.Add, contentDescription = "Add visit") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val counted = visits.filter { !it.visit.cancelled }
            val total = counted.sumOf { it.visit.feeMinor }
            val due = counted.filter { !it.visit.paid }.sumOf { it.visit.feeMinor }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("${counted.size} visit(s) · fees", style = MaterialTheme.typography.labelMedium)
                    Text(Money.format(total, cur), style = MaterialTheme.typography.titleMedium)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Unpaid", style = MaterialTheme.typography.labelMedium)
                    Text(Money.format(due, cur), style = MaterialTheme.typography.titleMedium, color = if (due > 0) ExpenseRed else IncomeGreen)
                }
            }
            HorizontalDivider()
            if (visits.isEmpty()) {
                EmptyState("No visits yet. Tap + to schedule one. Visits also appear on the calendar.")
            } else {
                LazyColumn {
                    items(visits, key = { it.visit.id }) { item ->
                        val v = item.visit
                        val date = CalendarViewModel.dateOf(v.startMillis)
                        ListItem(
                            headlineContent = {
                                Text(
                                    "${date.format(Dates.dayFmt)} · ${Dates.formatTime(v.startMillis)}",
                                    textDecoration = if (v.cancelled) TextDecoration.LineThrough else null,
                                )
                            },
                            supportingContent = {
                                Text(
                                    listOf(
                                        if (v.cancelled) "Cancelled" else Money.format(v.feeMinor, cur),
                                        "${v.durationMinutes / 60}h",
                                        v.notes,
                                    ).filter { it.isNotBlank() }.joinToString(" · "),
                                )
                            },
                            trailingContent = {
                                if (!v.cancelled) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (v.paid) "Paid" else "Due", style = MaterialTheme.typography.labelMedium)
                                        Checkbox(checked = v.paid, onCheckedChange = { vm.togglePaid(v) })
                                    }
                                }
                            },
                            modifier = Modifier.clickable { editing = v },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    val s = specialist
    if (s != null && (adding || editing != null)) {
        SpecialistVisitDialog(
            specialists = listOf(s),
            existing = editing,
            defaultDate = LocalDate.now(),
            currency = cur,
            onDismiss = { adding = false; editing = null },
            onSave = { vm.saveVisit(it); adding = false; editing = null },
            onDelete = { vm.deleteVisit(it); editing = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete visiting doctor?") },
            text = { Text("This also deletes their visits and fee records.") },
            confirmButton = {
                TextButton(onClick = {
                    specialist?.let { vm.delete(it) }
                    confirmDelete = false
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
