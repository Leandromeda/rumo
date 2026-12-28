package com.leandromeda.rumo.domain.logic

import com.leandromeda.rumo.domain.model.Expense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class ExpenseDayGroup(
    val date: LocalDate,
    val label: String,
    val totalCents: Long,
    val expenses: List<Expense>
)

data class TripDateRange(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalDays: Int,
    val label: String
)

/**
 * Groups expenses by calendar day (derived automatically from [Expense.spentAt])
 * without ever requiring the user to manually fill in a date, and computes the
 * trip date range spanning from the first to the last expense day.
 */
object ExpenseDayGrouper {

    private val ptBr = Locale("pt", "BR")
    private val sameYearFormatter = DateTimeFormatter.ofPattern("EEE, dd MMM", ptBr)
    private val otherYearFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", ptBr)
    private val dayMonthFormatter = DateTimeFormatter.ofPattern("dd MMM", ptBr)
    private val dayMonthYearFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", ptBr)

    fun groupByDay(
        expenses: List<Expense>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): List<ExpenseDayGroup> {
        if (expenses.isEmpty()) return emptyList()

        return expenses
            .groupBy { expense ->
                Instant.ofEpochMilli(expense.spentAt)
                    .atZone(zoneId)
                    .toLocalDate()
            }
            .entries
            .sortedByDescending { it.key }
            .map { (date, dayExpenses) ->
                val sortedExpenses = dayExpenses.sortedWith(
                    compareByDescending<Expense> { it.spentAt }
                        .thenByDescending { it.updatedAt }
                )
                ExpenseDayGroup(
                    date = date,
                    label = formatDayLabel(date, today),
                    totalCents = sortedExpenses.sumOf { it.amountCents },
                    expenses = sortedExpenses
                )
            }
    }

    fun computeTripDateRange(
        expenses: List<Expense>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TripDateRange? {
        val active = expenses.filterNot { it.deleted }
        if (active.isEmpty()) return null
        val firstMillis = active.minOf { it.spentAt }
        val lastMillis = active.maxOf { it.spentAt }
        return computeDateRangeFromTimestamps(firstMillis, lastMillis, zoneId)
    }

    fun computeDateRangeFromTimestamps(
        firstMillis: Long?,
        lastMillis: Long?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TripDateRange? {
        if (firstMillis == null || lastMillis == null) return null
        val start = Instant.ofEpochMilli(minOf(firstMillis, lastMillis)).atZone(zoneId).toLocalDate()
        val end = Instant.ofEpochMilli(maxOf(firstMillis, lastMillis)).atZone(zoneId).toLocalDate()
        val days = ChronoUnit.DAYS.between(start, end).toInt() + 1

        val label = when {
            start == end -> cleanPt(start.format(dayMonthYearFormatter))
            start.year == end.year && start.month == end.month -> {
                val startDay = start.dayOfMonth.toString().padStart(2, '0')
                "$startDay a ${cleanPt(end.format(dayMonthYearFormatter))}"
            }
            start.year == end.year -> {
                "${cleanPt(start.format(dayMonthFormatter))} a ${cleanPt(end.format(dayMonthYearFormatter))}"
            }
            else -> {
                "${cleanPt(start.format(dayMonthYearFormatter))} a ${cleanPt(end.format(dayMonthYearFormatter))}"
            }
        }
        return TripDateRange(
            startDate = start,
            endDate = end,
            totalDays = days,
            label = label
        )
    }

    fun formatDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Hoje"
        today.minusDays(1) -> "Ontem"
        else -> {
            val formatted = if (date.year == today.year) {
                date.format(sameYearFormatter)
            } else {
                date.format(otherYearFormatter)
            }
            formatted.replace(".", "").replaceFirstChar { it.uppercase(ptBr) }
        }
    }

    private fun cleanPt(raw: String): String = raw.replace(".", "")
}
