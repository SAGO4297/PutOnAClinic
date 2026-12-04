package com.putonaclinic.app.ui.patients

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.data.Patient
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.util.Messaging

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientsScreen(onAdd: () -> Unit, onEdit: (Long) -> Unit, onImport: () -> Unit) {
    val container = appContainer()
    val vm: PatientsViewModel = viewModel { PatientsViewModel(container) }
    val patients by vm.patients.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Patients") },
                actions = {
                    IconButton(onClick = onImport) {
                        Icon(Icons.Filled.ContactPhone, contentDescription = "Import from phone contacts")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add patient") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search name or number") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (patients.isEmpty()) {
                EmptyState(
                    if (query.isBlank()) "No patients yet.\nAdd one with + or import from your phone contacts."
                    else "No matches",
                )
            } else {
                LazyColumn {
                    items(patients, key = { it.id }) { p ->
                        PatientRow(
                            p,
                            onClick = { onEdit(p.id) },
                            onCall = { Messaging.dial(context, p.phone) },
                            onWhatsApp = { Messaging.openWhatsApp(context, p.phone, "") },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun PatientRow(p: Patient, onClick: () -> Unit, onCall: () -> Unit, onWhatsApp: () -> Unit) {
    ListItem(
        headlineContent = { Text(p.name) },
        supportingContent = { Text(p.phone) },
        trailingContent = {
            Row {
                IconButton(onClick = onCall) { Icon(Icons.Filled.Call, contentDescription = "Call") }
                IconButton(onClick = onWhatsApp) { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "WhatsApp") }
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
