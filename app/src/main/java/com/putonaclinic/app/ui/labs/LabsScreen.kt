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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
import com.putonaclinic.app.ui.theme.ExpenseRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabsScreen(onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val container = appContainer()
    val vm: LabsViewModel = viewModel { LabsViewModel(container) }
    val labs by vm.labs.collectAsStateWithLifecycle()
    val cur = clinicSettings().currencySymbol

    Scaffold(
        topBar = { TopAppBar(title = { Text("Labs") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add lab") }
        },
    ) { padding ->
        if (labs.isEmpty()) {
            EmptyState("No labs yet.\nAdd the labs you work with to track their invoices.", Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(labs, key = { it.id }) { lab ->
                    ListItem(
                        headlineContent = { Text(lab.name) },
                        supportingContent = {
                            Text(listOf(lab.contactPerson, lab.phone).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No contact details" })
                        },
                        trailingContent = {
                            Column {
                                Text(Money.format(lab.totalMinor, cur), style = MaterialTheme.typography.bodyMedium)
                                if (lab.unpaidMinor > 0) {
                                    Text("Due ${Money.format(lab.unpaidMinor, cur)}", color = ExpenseRed, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        },
                        modifier = Modifier.clickable { onOpen(lab.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
