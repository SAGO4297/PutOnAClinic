package com.putonaclinic.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.putonaclinic.app.data.CloudSync
import com.putonaclinic.app.ui.components.appContainer
import kotlinx.coroutines.launch

/** Sign-in for syncing the calendar with WhatsApp bookings. */
@Composable
fun CloudSyncSection() {
    val sync = appContainer().cloudSync
    val state by sync.state.collectAsState()

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("WhatsApp bookings sync", style = MaterialTheme.typography.titleMedium)
            when (val s = state) {
                CloudSync.State.NotConfigured -> Hint(
                    "Cloud sync isn't set up in this version of the app. All data stays on this phone.",
                )
                CloudSync.State.SignedOut -> SignInForm(sync)
                is CloudSync.State.SignedIn -> {
                    Text("Signed in as ${s.email}", style = MaterialTheme.typography.bodyMedium)
                    if (s.problem == null) {
                        Hint("Bookings made on WhatsApp appear in the calendar automatically, and appointments you add here block those slots for WhatsApp.")
                    } else {
                        Text(s.problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    SelectionContainer { Hint("Account ID: ${s.uid}") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (s.problem != null) OutlinedButton(onClick = { sync.retry() }) { Text("Try again") }
                        TextButton(onClick = { sync.signOut() }) { Text("Sign out") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignInForm(sync: CloudSync) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Hint("Sign in with the clinic account created in Firebase to see WhatsApp bookings in the calendar.")
    OutlinedTextField(
        email, { email = it }, label = { Text("Email") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        password, { password = it }, label = { Text("Password") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
    )
    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    OutlinedButton(
        enabled = !busy,
        onClick = {
            busy = true
            scope.launch {
                error = sync.signIn(email, password)
                busy = false
                if (error == null) password = ""
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (busy) "Signing in…" else "Sign in") }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
