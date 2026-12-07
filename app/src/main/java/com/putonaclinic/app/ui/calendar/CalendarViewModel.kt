package com.putonaclinic.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.putonaclinic.app.AppContainer
import com.putonaclinic.app.data.Appointment
import com.putonaclinic.app.data.Patient
import com.putonaclinic.app.data.Specialist
import com.putonaclinic.app.data.SpecialistVisit
import com.putonaclinic.app.data.VisitWithSpecialist
import com.putonaclinic.app.domain.PhoneNumbers
import com.putonaclinic.app.domain.ReminderMessage
import com.putonaclinic.app.util.Dates
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class CalendarViewModel(private val container: AppContainer) : ViewModel() {
    private val apptDao = container.database.appointmentDao()
    private val patientDao = container.database.patientDao()
    private val specialistDao = container.database.specialistDao()

    val month = MutableStateFlow(YearMonth.now())
    val selectedDate = MutableStateFlow(LocalDate.now())

    /** All appointments in the visible month (plus a little slack for time zones). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val monthAppointments: StateFlow<List<Appointment>> = month.flatMapLatest { m ->
        apptDao.observeBetween(Dates.startOfDayMillis(m.atDay(1)), Dates.startOfDayMillis(m.plusMonths(1).atDay(1)))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val monthVisits: StateFlow<List<VisitWithSpecialist>> = month.flatMapLatest { m ->
        specialistDao.observeVisitsBetween(Dates.startOfDayMillis(m.atDay(1)), Dates.startOfDayMillis(m.plusMonths(1).atDay(1)))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val specialists: StateFlow<List<Specialist>> =
        specialistDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveVisit(v: SpecialistVisit) = container.appScope.launch { specialistDao.upsertVisit(v) }
    fun deleteVisit(v: SpecialistVisit) = container.appScope.launch { specialistDao.deleteVisit(v) }

    val patients: StateFlow<List<Patient>> =
        patientDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun select(date: LocalDate) {
        selectedDate.value = date
        month.value = YearMonth.from(date)
    }

    fun changeMonth(delta: Long) {
        val m = month.value.plusMonths(delta)
        month.value = m
        selectedDate.value = if (m == YearMonth.now()) LocalDate.now() else m.atDay(1)
    }

    /**
     * Saves an appointment. If no existing patient was chosen, the patient is looked up by phone
     * and created if new, which is the same flow a WhatsApp booking will use in Phase 2.
     * Returns an error message or null.
     */
    suspend fun save(
        existing: Appointment?,
        patient: Patient?,
        name: String,
        phone: String,
        startMillis: Long,
        durationMinutes: Int,
        notes: String,
    ): String? {
        val resolved = patient ?: run {
            if (name.isBlank()) return "Choose a patient or enter a name"
            val normalized = PhoneNumbers.normalize(phone, container.settings.settings.value.defaultCountryCode)
                ?: return "Enter a valid phone number"
            patientDao.findByPhone(normalized) ?: Patient(name = name.trim(), phone = normalized).let {
                it.copy(id = patientDao.upsert(it))
            }
        }
        val appt = (existing?.let { withLatestRemoteId(it) } ?: Appointment(patientId = resolved.id, patientName = resolved.name, patientPhone = resolved.phone, startMillis = startMillis))
            .copy(
                patientId = resolved.id,
                patientName = resolved.name,
                patientPhone = resolved.phone,
                startMillis = startMillis,
                durationMinutes = durationMinutes,
                notes = notes.trim(),
            )
        val newId = apptDao.upsert(appt)
        container.cloudSync.push(if (appt.id == 0L) appt.copy(id = newId) else appt)
        return null
    }

    fun setStatus(a: Appointment, status: String) = container.appScope.launch {
        val updated = withLatestRemoteId(a).copy(status = status)
        apptDao.upsert(updated)
        container.cloudSync.push(updated)
    }

    fun delete(a: Appointment) = container.appScope.launch {
        val linked = withLatestRemoteId(a)
        apptDao.delete(linked)
        container.cloudSync.cancelRemote(linked)
    }

    fun markReminderSent(a: Appointment) = container.appScope.launch {
        val at = System.currentTimeMillis()
        apptDao.markReminderSent(a.id, at)
        // Tells the server a reminder already went out, so it doesn't send a second one.
        container.cloudSync.push(withLatestRemoteId(a).copy(reminderSentAt = at))
    }

    /** The screen may hold a copy from before sync linked it to the cloud; never drop that link. */
    private suspend fun withLatestRemoteId(a: Appointment): Appointment =
        if (a.remoteId != null || a.id == 0L) a else a.copy(remoteId = apptDao.get(a.id)?.remoteId)

    fun reminderText(a: Appointment): String {
        val s = container.settings.settings.value
        return ReminderMessage.build(s.reminderTemplate, a.patientName, s.doctorName, s.clinicName, a.startMillis)
    }

    companion object {
        fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    }
}
