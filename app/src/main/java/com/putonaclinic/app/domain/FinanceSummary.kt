package com.putonaclinic.app.domain

import com.putonaclinic.app.data.DatedAmount
import java.time.LocalDate
import java.time.YearMonth

enum class ChartRange(val label: String, val months: Int?) {
    THREE_MONTHS("3M", 3),
    SIX_MONTHS("6M", 6),
    ONE_YEAR("1Y", 12),
    ALL_TIME("All", null),
}

data class MonthBucket(val month: YearMonth, val incomeMinor: Long, val expenseMinor: Long) {
    val netMinor: Long get() = incomeMinor - expenseMinor
}

data class FinanceSummary(
    val buckets: List<MonthBucket>,
    val totalIncomeMinor: Long,
    val totalExpenseMinor: Long,
) {
    val netMinor: Long get() = totalIncomeMinor - totalExpenseMinor
}

object FinanceCalculator {
    /**
     * Groups income and expense amounts into calendar months for the selected range,
     * ending with the month of [today]. Months with no activity are included as zero so
     * the chart has a continuous time axis.
     */
    fun summarize(
        incomes: List<DatedAmount>,
        expenses: List<DatedAmount>,
        range: ChartRange,
        today: LocalDate,
    ): FinanceSummary {
        val endMonth = YearMonth.from(today)
        val startMonth = range.months?.let { endMonth.minusMonths((it - 1).toLong()) }
            ?: run {
                val earliest = (incomes + expenses).minOfOrNull { it.dateEpochDay }
                if (earliest == null) endMonth
                else YearMonth.from(LocalDate.ofEpochDay(earliest)).let { if (it.isAfter(endMonth)) endMonth else it }
            }

        val incomeByMonth = groupByMonth(incomes)
        val expenseByMonth = groupByMonth(expenses)

        val buckets = mutableListOf<MonthBucket>()
        var m = startMonth
        while (!m.isAfter(endMonth)) {
            buckets += MonthBucket(m, incomeByMonth[m] ?: 0L, expenseByMonth[m] ?: 0L)
            m = m.plusMonths(1)
        }
        return FinanceSummary(
            buckets = buckets,
            totalIncomeMinor = buckets.sumOf { it.incomeMinor },
            totalExpenseMinor = buckets.sumOf { it.expenseMinor },
        )
    }

    private fun groupByMonth(items: List<DatedAmount>): Map<YearMonth, Long> =
        items.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.dateEpochDay)) }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
}
