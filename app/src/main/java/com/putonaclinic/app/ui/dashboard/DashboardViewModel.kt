package com.putonaclinic.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.putonaclinic.app.AppContainer
import com.putonaclinic.app.data.Appointment
import com.putonaclinic.app.data.DatedAmount
import com.putonaclinic.app.data.VisitWithSpecialist
import com.putonaclinic.app.domain.ChartRange
import com.putonaclinic.app.domain.FinanceCalculator
import com.putonaclinic.app.domain.FinanceSummary
import com.putonaclinic.app.util.Dates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class DashboardState(
    val range: ChartRange = ChartRange.SIX_MONTHS,
    val summary: FinanceSummary = FinanceSummary(emptyList(), 0, 0),
    val todaysAppointments: List<Appointment> = emptyList(),
    val todaysVisits: List<VisitWithSpecialist> = emptyList(),
)

class DashboardViewModel(container: AppContainer) : ViewModel() {
    private val db = container.database
    private val range = MutableStateFlow(ChartRange.SIX_MONTHS)

    private val today = LocalDate.now()
    private val todayAppointments = db.appointmentDao().observeBetween(
        Dates.startOfDayMillis(today),
        Dates.startOfDayMillis(today.plusDays(1)),
    )

    private val todayVisits = db.specialistDao().observeVisitsBetween(
        Dates.startOfDayMillis(today),
        Dates.startOfDayMillis(today.plusDays(1)),
    )

    /** Everything the clinic pays out: expenses, lab invoices and visiting doctors' fees. */
    private val allExpenses = combine(
        db.financeDao().observeExpenseAmounts(),
        db.labDao().observeInvoiceAmounts(),
        db.specialistDao().observeVisitFees(),
    ) { expenses, labInvoices, visitFees ->
        val zone = ZoneId.systemDefault()
        expenses + labInvoices + visitFees.map {
            DatedAmount(Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate().toEpochDay(), it.feeMinor)
        }
    }

    val state: StateFlow<DashboardState> = combine(
        range,
        db.financeDao().observeIncomeAmounts(),
        allExpenses,
        todayAppointments,
        todayVisits,
    ) { r, incomes, expenses, appts, visits ->
        DashboardState(
            range = r,
            summary = FinanceCalculator.summarize(incomes, expenses, r, LocalDate.now()),
            todaysAppointments = appts.filter { it.status != Appointment.STATUS_CANCELLED },
            todaysVisits = visits.filter { !it.visit.cancelled },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())

    fun setRange(r: ChartRange) {
        range.value = r
    }
}
