package com.putonaclinic.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.putonaclinic.app.AppContainer
import com.putonaclinic.app.data.Appointment
import com.putonaclinic.app.domain.ChartRange
import com.putonaclinic.app.domain.FinanceCalculator
import com.putonaclinic.app.domain.FinanceSummary
import com.putonaclinic.app.util.Dates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class DashboardState(
    val range: ChartRange = ChartRange.SIX_MONTHS,
    val summary: FinanceSummary = FinanceSummary(emptyList(), 0, 0),
    val todaysAppointments: List<Appointment> = emptyList(),
)

class DashboardViewModel(container: AppContainer) : ViewModel() {
    private val db = container.database
    private val range = MutableStateFlow(ChartRange.SIX_MONTHS)

    private val today = LocalDate.now()
    private val todayAppointments = db.appointmentDao().observeBetween(
        Dates.startOfDayMillis(today),
        Dates.startOfDayMillis(today.plusDays(1)),
    )

    /** Lab invoices are a clinic cost, so they count as expenses in the chart. */
    val state: StateFlow<DashboardState> = combine(
        range,
        db.financeDao().observeIncomeAmounts(),
        db.financeDao().observeExpenseAmounts(),
        db.labDao().observeInvoiceAmounts(),
        todayAppointments,
    ) { r, incomes, expenses, labInvoices, appts ->
        DashboardState(
            range = r,
            summary = FinanceCalculator.summarize(incomes, expenses + labInvoices, r, LocalDate.now()),
            todaysAppointments = appts.filter { it.status != Appointment.STATUS_CANCELLED },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())

    fun setRange(r: ChartRange) {
        range.value = r
    }
}
