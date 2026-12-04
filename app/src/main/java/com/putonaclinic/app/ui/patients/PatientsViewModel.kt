package com.putonaclinic.app.ui.patients

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.putonaclinic.app.AppContainer
import com.putonaclinic.app.data.Patient
import com.putonaclinic.app.data.PhoneContact
import com.putonaclinic.app.domain.PhoneNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PatientsViewModel(private val container: AppContainer) : ViewModel() {
    private val dao = container.database.patientDao()
    val query = MutableStateFlow("")

    val patients: StateFlow<List<Patient>> = combine(dao.observeAll(), query) { list, q ->
        if (q.isBlank()) list
        else list.filter { it.name.contains(q, ignoreCase = true) || it.phone.contains(q.filter { c -> c.isDigit() }.ifEmpty { q }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun load(id: Long): Patient? = dao.get(id)

    /** Returns an error message, or null on success. */
    suspend fun save(existing: Patient?, name: String, phone: String, email: String, notes: String): String? {
        if (name.isBlank()) return "Name is required"
        val normalized = PhoneNumbers.normalize(phone, container.settings.settings.value.defaultCountryCode)
            ?: return "Enter a valid phone number"
        val duplicate = dao.findByPhone(normalized)
        if (duplicate != null && duplicate.id != existing?.id) return "${duplicate.name} already has this number"
        val patient = (existing ?: Patient(name = name, phone = normalized)).copy(
            name = name.trim(), phone = normalized, email = email.trim(), notes = notes.trim(),
        )
        dao.upsert(patient)
        return null
    }

    fun delete(patient: Patient) = container.appScope.launch { dao.delete(patient) }

    // ---- Bulk import from phone contacts ----

    data class ImportState(
        val loading: Boolean = false,
        val contacts: List<PhoneContact> = emptyList(),
        val alreadySaved: Set<String> = emptySet(),
        val selected: Set<String> = emptySet(),
        val importedCount: Int? = null,
    )

    private val _import = MutableStateFlow(ImportState())
    val importState: StateFlow<ImportState> = _import.asStateFlow()

    fun loadContacts() = viewModelScope.launch {
        _import.value = ImportState(loading = true)
        val cc = container.settings.settings.value.defaultCountryCode
        val (contacts, existing) = withContext(Dispatchers.IO) {
            container.contactsImporter.readContacts(cc) to dao.allPhones().toSet()
        }
        val fresh = contacts.map { it.phone }.filterNot { it in existing }.toSet()
        _import.value = ImportState(contacts = contacts, alreadySaved = existing, selected = fresh)
    }

    fun toggle(phone: String) {
        val s = _import.value
        if (phone in s.alreadySaved) return
        _import.value = s.copy(selected = if (phone in s.selected) s.selected - phone else s.selected + phone)
    }

    fun selectAll(all: Boolean) {
        val s = _import.value
        _import.value = s.copy(
            selected = if (all) s.contacts.map { it.phone }.filterNot { it in s.alreadySaved }.toSet() else emptySet(),
        )
    }

    fun importSelected() = viewModelScope.launch {
        val s = _import.value
        val toInsert = s.contacts.filter { it.phone in s.selected && it.phone !in s.alreadySaved }
            .map { Patient(name = it.name, phone = it.phone, source = Patient.SOURCE_CONTACTS) }
        dao.insertAll(toInsert)
        _import.value = s.copy(
            alreadySaved = s.alreadySaved + toInsert.map { it.phone },
            selected = emptySet(),
            importedCount = toInsert.size,
        )
    }
}
