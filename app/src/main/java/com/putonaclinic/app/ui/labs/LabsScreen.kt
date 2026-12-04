package com.putonaclinic.app.ui.labs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
import com.putonaclinic.app.ui.specialists.SpecialistsViewModel
import com.putonaclinic.app.ui.theme.ExpenseRed

/** "Partners" tab: labs the clinic works with, and visiting specialist doctors. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabsScreen(
    onAddLab: () -> Unit,
    onOpenLab: (Long) -> Unit,
    onAddSpecialist: () -> Unit,
    onOpenSpecialist: (Long) -> Unit,
) {
    val container = appContainer()
    val labsVm: LabsViewModel = viewModel { LabsViewModel(container) }
    val specialistsVm: SpecialistsViewModel = viewModel { SpecialistsViewModel(container) }
    val labs by labsVm.labs.collectAsStateWithLifecycle()
    val specialists by specialistsVm.specialists.collectAsStateWithLifecycle()
    val cur = clinicSettings().currencySymbol
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Labs & visiting doctors") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = if (tab == 0) onAddLab else onAddSpecialist) {
                Icon(Icons.Filled.Add, contentDescription = if (tab == 0) "Add lab" else "Add visiting doctor")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Labs") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Visiting doctors") })
            }
            if (tab == 0) {
                if (labs.isEmpty()) {
                    EmptyState("No labs yet.\nAdd the labs you work with to track their invoices.")
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(labs, key = { it.id }) { lab ->
                            ListItem(
                                headlineContent = { Text(lab.name) },
                                supportingContent = {
                                    Text(listOf(lab.contactPerson, lab.phone).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No contact details" })
                                },
                                trailingContent = { AmountWithDue(lab.totalMinor, lab.unpaidMinor, cur) },
                                modifier = Modifier.clickable { onOpenLab(lab.id) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            } else {
                if (specialists.isEmpty()) {
                    EmptyState("No visiting doctors yet.\nAdd specialists who visit your clinic to schedule their visits and track their fees.")
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(specialists, key = { it.id }) { s ->
                            ListItem(
                                headlineContent = { Text(s.name) },
                                supportingContent = {
                                    Text(listOf(s.specialty, "${s.visitCount} visit(s)").filter { it.isNotBlank() }.joinToString(" · "))
                                },
                                trailingContent = { AmountWithDue(s.totalFeeMinor, s.unpaidMinor, cur) },
                                modifier = Modifier.clickable { onOpenSpecialist(s.id) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmountWithDue(total: Long, due: Long, cur: String) {
    Column {
        Text(Money.format(total, cur), style = MaterialTheme.typography.bodyMedium)
        if (due > 0) Text("Due ${Money.format(due, cur)}", color = ExpenseRed, style = MaterialTheme.typography.bodySmall)
    }
}
