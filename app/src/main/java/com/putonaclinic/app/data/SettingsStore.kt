package com.putonaclinic.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ClinicSettings(
    val doctorName: String = "",
    val clinicName: String = "",
    /** Doctor's own WhatsApp number. Phase 2: the backend notifies this number about new bookings. */
    val doctorWhatsApp: String = "",
    /** Country calling code used to normalise local numbers, without '+'. */
    val defaultCountryCode: String = "91",
    val currencySymbol: String = "₹",
    val reminderTemplate: String = DEFAULT_TEMPLATE,
) {
    companion object {
        const val DEFAULT_TEMPLATE =
            "Hello {patient}, this is a reminder of your appointment at {clinic} on {date} at {time}. Reply to this message if you need to reschedule."
    }
}

/** Tiny SharedPreferences-backed settings store exposed as a StateFlow. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("clinic_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ClinicSettings> = _settings.asStateFlow()

    private fun load() = ClinicSettings(
        doctorName = prefs.getString("doctorName", "") ?: "",
        clinicName = prefs.getString("clinicName", "") ?: "",
        doctorWhatsApp = prefs.getString("doctorWhatsApp", "") ?: "",
        defaultCountryCode = prefs.getString("defaultCountryCode", "91") ?: "91",
        currencySymbol = prefs.getString("currencySymbol", "₹") ?: "₹",
        reminderTemplate = prefs.getString("reminderTemplate", ClinicSettings.DEFAULT_TEMPLATE)
            ?: ClinicSettings.DEFAULT_TEMPLATE,
    )

    fun save(s: ClinicSettings) {
        prefs.edit()
            .putString("doctorName", s.doctorName)
            .putString("clinicName", s.clinicName)
            .putString("doctorWhatsApp", s.doctorWhatsApp)
            .putString("defaultCountryCode", s.defaultCountryCode)
            .putString("currencySymbol", s.currencySymbol)
            .putString("reminderTemplate", s.reminderTemplate)
            .apply()
        _settings.value = s
    }
}
