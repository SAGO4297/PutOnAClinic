package com.putonaclinic.app.domain

import com.putonaclinic.app.data.DatedAmount
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceCalculatorTest {
    private val today = LocalDate.of(2026, 12, 4)
    private fun amt(date: String, minor: Long) = DatedAmount(LocalDate.parse(date).toEpochDay(), minor)

    private val incomes = listOf(amt("2026-12-01", 1000), amt("2026-11-15", 500), amt("2025-01-10", 700))
    private val expenses = listOf(amt("2026-10-03", 300), amt("2026-06-30", 200))

    @Test fun threeMonthsIncludesEmptyMonths() {
        val s = FinanceCalculator.summarize(incomes, expenses, ChartRange.THREE_MONTHS, today)
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11), YearMonth.of(2026, 12)), s.buckets.map { it.month })
        assertEquals(1500L, s.totalIncomeMinor)
        assertEquals(300L, s.totalExpenseMinor)
        assertEquals(1200L, s.netMinor)
    }

    @Test fun sixMonthsCountsJuneExpense() {
        val s = FinanceCalculator.summarize(incomes, expenses, ChartRange.SIX_MONTHS, today)
        assertEquals(6, s.buckets.size)
        assertEquals(YearMonth.of(2026, 7), s.buckets.first().month)
        assertEquals(300L, s.totalExpenseMinor)
    }

    @Test fun allTimeStartsAtEarliestRecord() {
        val s = FinanceCalculator.summarize(incomes, expenses, ChartRange.ALL_TIME, today)
        assertEquals(YearMonth.of(2025, 1), s.buckets.first().month)
        assertEquals(24, s.buckets.size)
        assertEquals(2200L, s.totalIncomeMinor)
        assertEquals(500L, s.totalExpenseMinor)
    }

    @Test fun emptyDataGivesSingleMonth() {
        val s = FinanceCalculator.summarize(emptyList(), emptyList(), ChartRange.ALL_TIME, today)
        assertEquals(1, s.buckets.size)
        assertEquals(0L, s.netMinor)
    }
}
