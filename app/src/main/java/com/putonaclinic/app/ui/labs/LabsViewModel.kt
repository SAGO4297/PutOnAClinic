package com.putonaclinic.app.ui.labs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.putonaclinic.app.AppContainer
import com.putonaclinic.app.data.Lab
import com.putonaclinic.app.data.LabInvoice
import com.putonaclinic.app.data.LabWithTotals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LabsViewModel(private val container: AppContainer) : ViewModel() {
    private val dao = container.database.labDao()

    val labs: StateFlow<List<LabWithTotals>> =
        dao.observeWithTotals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun lab(id: Long): Flow<Lab?> = dao.observe(id)
    fun invoices(labId: Long): Flow<List<LabInvoice>> = dao.observeInvoices(labId)

    fun saveLab(lab: Lab) = container.appScope.launch { dao.upsert(lab) }
    fun deleteLab(lab: Lab) = container.appScope.launch { dao.delete(lab) }
    fun saveInvoice(invoice: LabInvoice) = container.appScope.launch { dao.upsertInvoice(invoice) }
    fun deleteInvoice(invoice: LabInvoice) = container.appScope.launch { dao.deleteInvoice(invoice) }
    fun togglePaid(invoice: LabInvoice) = container.appScope.launch { dao.updateInvoice(invoice.copy(paid = !invoice.paid)) }
}
