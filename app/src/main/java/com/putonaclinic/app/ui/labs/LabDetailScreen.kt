package com.putonaclinic.app.ui.labs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.data.LabInvoice
import com.putonaclinic.app.domain.Money
import com.putonaclinic.app.ui.components.AmountField
import com.putonaclinic.app.ui.components.DateField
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
fun LabDetailScreen(labId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val container = appContainer()
    val vm: LabsViewModel = viewModel { LabsViewModel(container) }
    val lab by remember(labId) { vm.lab(labId) }.collectAsState(initial = null)
    val invoices by remember(labId) { vm.invoices(labId) }.collectAsState(initial = emptyList())
    val cur = clinicSettings().currencySymbol
    val context = LocalContext.current
    var editing by remember { mutableStateOf<LabInvoice?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(lab?.name ?: "Lab") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    lab?.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                        IconButton(onClick = { Messaging.dial(context, phone) }) { Icon(Icons.Filled.Call, contentDescription = "Call lab") }
                    }
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit lab") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete lab") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                editing = LabInvoice(labId = labId, amountMinor = 0, dateEpochDay = LocalDate.now().toEpochDay())
            }) { Icon(Icons.Filled.Add, contentDescription = "Add invoice") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val total = invoices.sumOf { it.amountMinor }
            val due = invoices.filter { !it.paid }.sumOf { it.amountMinor }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Total invoiced", style = MaterialTheme.typography.labelMedium)
                    Text(Money.format(total, cur), style = MaterialTheme.typography.titleMedium)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Unpaid", style = MaterialTheme.typography.labelMedium)
                    Text(Money.format(due, cur), style = MaterialTheme.typography.titleMedium, color = if (due > 0) ExpenseRed else IncomeGreen)
                }
            }
            HorizontalDivider()
            if (invoices.isEmpty()) {
                EmptyState("No invoices yet. Tap + to record one.")
            } else {
                LazyColumn {
                    items(invoices, key = { it.id }) { inv ->
                        ListItem(
                            headlineContent = { Text(Money.format(inv.amountMinor, cur)) },
                            supportingContent = {
                                Text(
                                    listOf(
                                        Dates.formatEpochDay(inv.dateEpochDay),
                                        inv.invoiceNumber.takeIf { it.isNotBlank() }?.let { "#$it" },
                                        inv.patientName.takeIf { it.isNotBlank() },
                                        inv.description.takeIf { it.isNotBlank() },
                                    ).filterNotNull().joinToString(" · "),
                                )
                            },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (inv.paid) "Paid" else "Due", style = MaterialTheme.typography.labelMedium)
                                    Checkbox(checked = inv.paid, onCheckedChange = { vm.togglePaid(inv) })
                                }
                            },
                            modifier = Modifier.clickable { editing = inv },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    editing?.let { inv ->
        InvoiceDialog(
            initial = inv,
            currency = cur,
            onDismiss = { editing = null },
            onSave = { vm.saveInvoice(it); editing = null },
            onDelete = if (inv.id != 0L) ({ vm.deleteInvoice(inv); editing = null }) else null,
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete lab?") },
            text = { Text("This also deletes all of this lab's invoices.") },
            confirmButton = {
                TextButton(onClick = {
                    lab?.let { vm.deleteLab(it) }
                    confirmDelete = false
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun InvoiceDialog(
    initial: LabInvoice,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (LabInvoice) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var amount by remember { mutableStateOf(if (initial.amountMinor > 0) Money.toInput(initial.amountMinor) else "") }
    var day by remember { mutableStateOf(initial.dateEpochDay) }
    var number by remember { mutableStateOf(initial.invoiceNumber) }
    var patient by remember { mutableStateOf(initial.patientName) }
    var description by remember { mutableStateOf(initial.description) }
    var paid by remember { mutableStateOf(initial.paid) }
    val parsed = Money.parseToMinor(amount)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New invoice" else "Edit invoice") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField(amount, { amount = it }, "Amount", currency)
                DateField(day, { day = it }, "Invoice date")
                OutlinedTextField(number, { number = it }, label = { Text("Invoice number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(patient, { patient = it }, label = { Text("Patient (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Work / description") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = paid, onCheckedChange = { paid = it })
                    Text("Paid")
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null && parsed > 0,
                onClick = {
                    onSave(
                        initial.copy(
                            amountMinor = parsed ?: 0, dateEpochDay = day, invoiceNumber = number.trim(),
                            patientName = patient.trim(), description = description.trim(), paid = paid,
                        ),
                    )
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
