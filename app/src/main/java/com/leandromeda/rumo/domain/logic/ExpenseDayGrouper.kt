package com.leandromeda.rumo.domain.logic

import com.leandromeda.rumo.domain.model.Expense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ExpenseDayGroup(
    val date: LocalDate,
    val label: String,
    val totalCents: Long,
    val expenses: List<Expense>
)

/**
 * Groups expenses by calendar day (derived automatically from [Expense.spentAt])
 * without ever requiring the user to manually fill in a date.
 */
object ExpenseDayGrouper {

    private val ptBr = Locale("pt", "BR")
    private val sameYearFormatter = DateTimeFormatter.ofPattern("EEE, dd MMM", ptBr)
    private val otherYearFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", ptBr)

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
}
