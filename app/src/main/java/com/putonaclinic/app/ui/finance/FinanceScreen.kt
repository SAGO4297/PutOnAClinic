package com.putonaclinic.app.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.data.Expense
import com.putonaclinic.app.data.Income
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.components.AmountField
import com.putonaclinic.app.ui.components.DateField
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
import com.putonaclinic.app.ui.theme.ExpenseRed
import com.putonaclinic.app.ui.theme.IncomeGreen
import com.putonaclinic.app.util.Dates
import java.time.LocalDate

/** Shared shape for the add/edit dialog so income and expenses reuse one form. */
private data class Entry(
    val id: Long,
    val label: String,
    val patientName: String,
    val description: String,
    val amountMinor: Long,
    val dateEpochDay: Long,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen() {
    val container = appContainer()
    val vm: FinanceViewModel = viewModel { FinanceViewModel(container) }
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val cur = clinicSettings().currencySymbol
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Entry?>(null) }
    val isIncome = tab == 0

    Scaffold(
        topBar = { TopAppBar(title = { Text("Finance") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editing = Entry(0, if (isIncome) "Consultation" else "Supplies", "", "", 0, LocalDate.now().toEpochDay())
            }) { Icon(Icons.Filled.Add, contentDescription = if (isIncome) "Add income" else "Add expense") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Income") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Expenses") })
            }
            val rows: List<Entry> = if (isIncome) {
                incomes.map { Entry(it.id, it.source, it.patientName, it.description, it.amountMinor, it.dateEpochDay) }
            } else {
                expenses.map { Entry(it.id, it.category, "", it.description, it.amountMinor, it.dateEpochDay) }
            }
            if (rows.isEmpty()) {
                EmptyState(if (isIncome) "No income recorded yet." else "No expenses recorded yet.\nLab invoices are tracked under Labs.")
            } else {
                LazyColumn {
                    items(rows, key = { it.id }) { e ->
                        ListItem(
                            headlineContent = { Text(e.label) },
                            supportingContent = {
                                Text(listOf(Dates.formatEpochDay(e.dateEpochDay), e.patientName, e.description).filter { it.isNotBlank() }.joinToString(" · "))
                            },
                            trailingContent = {
                                Text(
                                    Money.format(e.amountMinor, cur),
                                    color = if (isIncome) IncomeGreen else ExpenseRed,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            },
                            modifier = Modifier.clickable { editing = e },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    editing?.let { entry ->
        EntryDialog(
            initial = entry,
            isIncome = isIncome,
            currency = cur,
            onDismiss = { editing = null },
            onSave = { e ->
                if (isIncome) vm.saveIncome(Income(e.id, e.label, e.patientName, e.description, e.amountMinor, e.dateEpochDay))
                else vm.saveExpense(Expense(e.id, e.label, e.description, e.amountMinor, e.dateEpochDay))
                editing = null
            },
            onDelete = if (entry.id == 0L) null else {
                {
                    if (isIncome) incomes.find { it.id == entry.id }?.let { vm.deleteIncome(it) }
                    else expenses.find { it.id == entry.id }?.let { vm.deleteExpense(it) }
                    editing = null
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryDialog(
    initial: Entry,
    isIncome: Boolean,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Entry) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var category by remember { mutableStateOf(initial.label) }
    var amount by remember { mutableStateOf(if (initial.amountMinor > 0) Money.toInput(initial.amountMinor) else "") }
    var day by remember { mutableStateOf(initial.dateEpochDay) }
    var patient by remember { mutableStateOf(initial.patientName) }
    var description by remember { mutableStateOf(initial.description) }
    val parsed = Money.parseToMinor(amount)
    val presets = if (isIncome) FinanceViewModel.INCOME_SOURCES else FinanceViewModel.EXPENSE_CATEGORIES

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text((if (initial.id == 0L) "New " else "Edit ") + if (isIncome) "income" else "expense") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField(amount, { amount = it }, "Amount", currency)
                DateField(day, { day = it }, "Date")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { p -> FilterChip(selected = category == p, onClick = { category = p }, label = { Text(p) }) }
                }
                OutlinedTextField(
                    category, { category = it },
                    label = { Text(if (isIncome) "Source" else "Category") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (isIncome) {
                    OutlinedTextField(patient, { patient = it }, label = { Text("Patient (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(description, { description = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null && parsed > 0 && category.isNotBlank(),
                onClick = {
                    onSave(initial.copy(label = category.trim(), amountMinor = parsed ?: 0, dateEpochDay = day, patientName = patient.trim(), description = description.trim()))
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                onDelete?.let { TextButton(onClick = it) { Text("Delete", color = MaterialTheme.colorScheme.error) } }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
