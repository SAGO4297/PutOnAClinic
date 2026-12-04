package com.putonaclinic.app.ui.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.putonaclinic.app.AppContainer
import com.putonaclinic.app.data.Expense
import com.putonaclinic.app.data.Income
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FinanceViewModel(private val container: AppContainer) : ViewModel() {
    private val dao = container.database.financeDao()

    val expenses: StateFlow<List<Expense>> =
        dao.observeExpenses().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val incomes: StateFlow<List<Income>> =
        dao.observeIncomes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveExpense(e: Expense) = container.appScope.launch { dao.upsertExpense(e) }
    fun deleteExpense(e: Expense) = container.appScope.launch { dao.deleteExpense(e) }
    fun saveIncome(i: Income) = container.appScope.launch { dao.upsertIncome(i) }
    fun deleteIncome(i: Income) = container.appScope.launch { dao.deleteIncome(i) }

    companion object {
        val EXPENSE_CATEGORIES = listOf("Rent", "Salaries", "Supplies", "Utilities", "Equipment", "Marketing", "Other")
        val INCOME_SOURCES = listOf("Consultation", "Procedure", "Follow-up", "Other")
    }
}
