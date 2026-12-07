package com.putonaclinic.app.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.putonaclinic.app.data.CloudSync
import com.putonaclinic.app.domain.PhoneNumbers
import com.putonaclinic.app.ui.components.PhoneField
import com.putonaclinic.app.ui.components.appContainer
import com.putonaclinic.app.ui.components.clinicSettings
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
                    Text("Signed in as ${s.account}", style = MaterialTheme.typography.bodyMedium)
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
private fun ColumnScope.SignInForm(sync: CloudSync) {
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current.findActivity()
    val countryCode = clinicSettings().defaultCountryCode
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Hint("Sign in once to see WhatsApp bookings in the calendar. Use the same account on a new phone to connect it again.")

    Button(
        enabled = !busy && activity != null,
        onClick = {
            busy = true
            error = null
            scope.launch {
                error = sync.signInWithGoogle(activity!!)
                busy = false
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Continue with Google") }

    Text("or", style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally))

    if (verificationId == null) {
        PhoneField(phone, { phone = it }, label = "Mobile number", modifier = Modifier.fillMaxWidth())
        OutlinedButton(
            enabled = !busy && activity != null,
            onClick = {
                val normalized = PhoneNumbers.normalize(phone, countryCode)
                if (normalized == null) {
                    error = "Enter a valid mobile number"
                    return@OutlinedButton
                }
                busy = true
                error = null
                sync.sendCode(
                    activity!!, normalized,
                    codeSent = { id -> verificationId = id; busy = false },
                    onError = { msg -> error = msg; busy = false },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Sending code…" else "Send code by SMS") }
    } else {
        OutlinedTextField(
            code, { v -> code = v.filter { it.isDigit() }.take(6) }, label = { Text("6-digit code") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                error = null
                scope.launch {
                    error = sync.confirmCode(verificationId!!, code)
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Checking…" else "Verify and sign in") }
        TextButton(onClick = { verificationId = null; code = "" }) { Text("Use a different number") }
    }
    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
