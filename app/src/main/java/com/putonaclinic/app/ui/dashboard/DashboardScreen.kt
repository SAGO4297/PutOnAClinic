package com.putonaclinic.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.domain.ChartRange
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
import com.putonaclinic.app.ui.theme.ExpenseRed
import com.putonaclinic.app.ui.theme.IncomeGreen
import com.putonaclinic.app.util.Dates

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(onOpenSettings: () -> Unit, onOpenCalendar: () -> Unit) {
    val container = appContainer()
    val vm: DashboardViewModel = viewModel { DashboardViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings = clinicSettings()
    val cur = settings.currencySymbol

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(settings.clinicName.ifBlank { "PutOnAClinic" }) },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(onClick = onOpenCalendar, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Today", style = MaterialTheme.typography.titleMedium)
                    state.todaysVisits.forEach {
                        Text(
                            "Visiting: ${it.specialistName}" + (if (it.specialty.isNotBlank()) " (${it.specialty})" else "") +
                                " from ${Dates.formatTime(it.visit.startMillis)}",
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (state.todaysAppointments.isEmpty()) {
                        Text("No appointments today", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text("${state.todaysAppointments.size} appointment(s)", fontWeight = FontWeight.SemiBold)
                        state.todaysAppointments.take(4).forEach {
                            Text("${Dates.formatTime(it.startMillis)}  ${it.patientName}")
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChartRange.entries.forEach { r ->
                    FilterChip(selected = state.range == r, onClick = { vm.setRange(r) }, label = { Text(r.label) })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard("Income", Money.format(state.summary.totalIncomeMinor, cur), IncomeGreen, Modifier.weight(1f))
                StatCard("Expenses", Money.format(state.summary.totalExpenseMinor, cur), ExpenseRed, Modifier.weight(1f))
            }
            StatCard(
                "Net",
                Money.format(state.summary.netMinor, cur),
                if (state.summary.netMinor >= 0) IncomeGreen else ExpenseRed,
                Modifier.fillMaxWidth(),
            )

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Income vs expenses", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Expenses include lab invoices and visiting doctors\u2019 fees",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IncomeExpenseChart(state.summary.buckets, Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
        }
    }
}
