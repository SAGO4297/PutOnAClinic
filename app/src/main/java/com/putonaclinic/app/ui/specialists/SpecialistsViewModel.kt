package com.putonaclinic.app.ui.specialists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.putonaclinic.app.AppContainer
import com.putonaclinic.app.data.Specialist
import com.putonaclinic.app.data.SpecialistVisit
import com.putonaclinic.app.data.SpecialistWithTotals
import com.putonaclinic.app.data.VisitWithSpecialist
import com.putonaclinic.app.domain.PhoneNumbers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SpecialistsViewModel(private val container: AppContainer) : ViewModel() {
    private val dao = container.database.specialistDao()

    val specialists: StateFlow<List<SpecialistWithTotals>> =
        dao.observeWithTotals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun specialist(id: Long): Flow<Specialist?> = dao.observe(id)
    fun visits(id: Long): Flow<List<VisitWithSpecialist>> = dao.observeVisitsFor(id)

    /** Returns an error message, or null when saved. Phone is optional but must be valid if given. */
    suspend fun save(existing: Specialist?, name: String, specialty: String, phone: String, email: String, feeMinor: Long, notes: String): String? {
        if (name.isBlank()) return "Name is required"
        val normalized = if (phone.isBlank()) "" else PhoneNumbers.normalize(phone, container.settings.settings.value.defaultCountryCode)
            ?: return "Enter a valid phone number"
        val s = (existing ?: Specialist(name = name)).copy(
            name = name.trim(), specialty = specialty.trim(), phone = normalized, email = email.trim(),
            defaultFeeMinor = feeMinor, notes = notes.trim(),
        )
        dao.upsert(s)
        return null
    }

    fun delete(s: Specialist) = container.appScope.launch { dao.delete(s) }
    fun saveVisit(v: SpecialistVisit) = container.appScope.launch { dao.upsertVisit(v) }
    fun deleteVisit(v: SpecialistVisit) = container.appScope.launch { dao.deleteVisit(v) }
    fun togglePaid(v: SpecialistVisit) = container.appScope.launch { dao.upsertVisit(v.copy(paid = !v.paid)) }

    companion object {
        val SPECIALTIES = listOf("Dermatology", "Orthopaedics", "Gynaecology", "Paediatrics", "ENT", "Cardiology", "Physiotherapy")
    }
}
