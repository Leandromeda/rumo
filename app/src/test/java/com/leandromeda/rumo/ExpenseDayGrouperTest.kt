package com.leandromeda.rumo

import com.leandromeda.rumo.domain.logic.ExpenseDayGrouper
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ExpenseDayGrouperTest {

    private fun expenseOn(id: String, date: LocalDate, hour: Int, cents: Long): Expense {
        val millis = date.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return Expense(
            id = id,
            tripId = "t1",
            title = "Gasto $id",
            amountCents = cents,
            category = ExpenseCategory.FOOD,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = "p1",
            splitParticipantIds = listOf("p1"),
            spentAt = millis,
            updatedAt = millis
        )
    }

    @Test
    fun groupByDay_groupsDescendingWithSubtotalsAndFriendlyLabels() {
        val today = LocalDate.of(2026, 12, 27)
        val yesterday = today.minusDays(1)
        val earlier = LocalDate.of(2026, 12, 24)

        val expenses = listOf(
            expenseOn("1", yesterday, 12, 5_000L),
            expenseOn("2", today, 10, 3_500L),
            expenseOn("3", today, 19, 8_500L),
            expenseOn("4", earlier, 15, 2_000L)
        )

        val groups = ExpenseDayGrouper.groupByDay(expenses, ZoneOffset.UTC, today)

        assertEquals(3, groups.size)
        assertEquals("Hoje", groups[0].label)
        assertEquals(12_000L, groups[0].totalCents)
        assertEquals(listOf("3", "2"), groups[0].expenses.map { it.id })

        assertEquals("Ontem", groups[1].label)
        assertEquals(5_000L, groups[1].totalCents)

        assertEquals(earlier, groups[2].date)
        assertEquals(2_000L, groups[2].totalCents)
    }

    @Test
    fun computeTripDateRange_formatsSameDaySameMonthCrossMonthAndCrossYear() {
        val singleDay = ExpenseDayGrouper.computeTripDateRange(
            listOf(expenseOn("1", LocalDate.of(2026, 12, 28), 14, 1_000L)),
            ZoneOffset.UTC
        )!!
        assertEquals(1, singleDay.totalDays)
        assertEquals("28 dez 2026", singleDay.label)

        val sameMonth = ExpenseDayGrouper.computeTripDateRange(
            listOf(
                expenseOn("1", LocalDate.of(2026, 12, 24), 10, 1_000L),
                expenseOn("2", LocalDate.of(2026, 12, 28), 18, 2_000L)
            ),
            ZoneOffset.UTC
        )!!
        assertEquals(5, sameMonth.totalDays)
        assertEquals("24 a 28 dez 2026", sameMonth.label)

        val crossMonth = ExpenseDayGrouper.computeTripDateRange(
            listOf(
                expenseOn("1", LocalDate.of(2026, 11, 28), 10, 1_000L),
                expenseOn("2", LocalDate.of(2026, 12, 3), 18, 2_000L)
            ),
            ZoneOffset.UTC
        )!!
        assertEquals(6, crossMonth.totalDays)
        assertEquals("28 nov a 03 dez 2026", crossMonth.label)

        val crossYear = ExpenseDayGrouper.computeTripDateRange(
            listOf(
                expenseOn("1", LocalDate.of(2026, 12, 29), 10, 1_000L),
                expenseOn("2", LocalDate.of(2027, 1, 3), 18, 2_000L)
            ),
            ZoneOffset.UTC
        )!!
        assertEquals(6, crossYear.totalDays)
        assertEquals("29 dez 2026 a 03 jan 2027", crossYear.label)
    }
}
