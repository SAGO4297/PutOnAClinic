package com.putonaclinic.app

import android.content.Context
import com.putonaclinic.app.data.ClinicDatabase
import com.putonaclinic.app.data.CloudSync
import com.putonaclinic.app.data.ContactsImporter
import com.putonaclinic.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Simple manual dependency container; avoids a DI framework while the app is small. */
class AppContainer(context: Context) {
    val database: ClinicDatabase = ClinicDatabase.create(context)
    val settings = SettingsStore(context)
    val contactsImporter = ContactsImporter(context)

    /**
     * App-wide scope for database writes, so a save is not cancelled when the user
     * navigates away and the screen's ViewModel is cleared.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Syncs the calendar with WhatsApp bookings in the cloud once the doctor signs in (Settings). */
    val cloudSync = CloudSync(context, database, appScope) {
        settings.settings.value.let { it.clinicName to it.doctorName }
    }
}
