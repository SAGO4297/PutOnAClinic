package com.putonaclinic.app.ui.patients

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.putonaclinic.app.ui.components.EmptyState
import com.putonaclinic.app.ui.components.appContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportContactsScreen(onDone: () -> Unit) {
    val container = appContainer()
    val vm: PatientsViewModel = viewModel { PatientsViewModel(container) }
    val state by vm.importState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var denied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
    }

    LaunchedEffect(granted) {
        if (granted) vm.loadContacts() else launcher.launch(Manifest.permission.READ_CONTACTS)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import contacts") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (state.contacts.isNotEmpty()) {
                        val selectable = state.contacts.count { it.phone !in state.alreadySaved }
                        val allSelected = selectable > 0 && state.selected.size == selectable
                        TextButton(onClick = { vm.selectAll(!allSelected) }) { Text(if (allSelected) "Clear" else "Select all") }
                    }
                },
            )
        },
        bottomBar = {
            if (state.contacts.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    state.importedCount?.let {
                        Text("Imported $it patient(s).", color = MaterialTheme.colorScheme.primary)
                    }
                    Button(
                        onClick = { vm.importSelected() },
                        enabled = state.selected.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Import ${state.selected.size} selected") }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                denied && !granted -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "Contacts permission is needed to import patients from your phone. " +
                            "Your contacts stay on this device.",
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = { launcher.launch(Manifest.permission.READ_CONTACTS) }, Modifier.padding(top = 16.dp)) {
                        Text("Allow access")
                    }
                }
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                granted && state.contacts.isEmpty() -> EmptyState("No contacts with phone numbers found")
                else -> LazyColumn {
                    items(state.contacts, key = { it.phone }) { c ->
                        val saved = c.phone in state.alreadySaved
                        ListItem(
                            headlineContent = { Text(c.name) },
                            supportingContent = { Text(if (saved) "${c.phone} · already in patients" else c.phone) },
                            trailingContent = {
                                Checkbox(checked = saved || c.phone in state.selected, onCheckedChange = { vm.toggle(c.phone) }, enabled = !saved)
                            },
                            modifier = Modifier.clickable(enabled = !saved) { vm.toggle(c.phone) },
                        )
                    }
                }
            }
        }
    }
}
