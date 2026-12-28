package com.leandromeda.rumo

import com.leandromeda.rumo.domain.logic.BalanceCalculator
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceCalculatorTest {

    private fun person(id: String, name: String, self: Boolean = false) = Participant(
        id = id,
        tripId = "t1",
        name = name,
        colorIndex = 0,
        isCurrentUser = self,
        updatedAt = 1L
    )

    @Test
    fun splitAmountEvenly_preservesExactCentsDeterministically() {
        val split = BalanceCalculator.splitAmountEvenly(10_000L, listOf("c", "a", "b"))
        assertEquals(3_334L, split["a"])
        assertEquals(3_333L, split["b"])
        assertEquals(3_333L, split["c"])
        assertEquals(10_000L, split.values.sum())
    }

    @Test
    fun privateExpenses_neverAffectGroupSettlements_butCountInMyTotalTripCost() {
        val eu = person("p1", "Leandro", self = true)
        val ana = person("p2", "Ana")
        val joao = person("p3", "João")

        val sharedDinner = Expense(
            id = "e1",
            tripId = "t1",
            title = "Jantar",
            amountCents = 30_000L, // R$ 300,00 -> R$ 100,00 cada
            category = ExpenseCategory.FOOD,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = eu.id,
            splitParticipantIds = listOf(eu.id, ana.id, joao.id),
            spentAt = 10L,
            updatedAt = 10L
        )
        val privateSouvenir = Expense(
            id = "e2",
            tripId = "t1",
            title = "Presente particular",
            amountCents = 7_500L, // R$ 75,00 particular
            category = ExpenseCategory.SHOPPING,
            visibility = ExpenseVisibility.PRIVATE,
            paidByParticipantId = eu.id,
            splitParticipantIds = emptyList(),
            spentAt = 11L,
            updatedAt = 11L
        )

        val summary = BalanceCalculator.computeTripSummary(
            participants = listOf(eu, ana, joao),
            expenses = listOf(sharedDinner, privateSouvenir)
        )

        assertEquals(30_000L, summary.sharedTotalCents)
        assertEquals(7_500L, summary.privateTotalCents)
        assertEquals(10_000L, summary.mySharedQuotaCents)
        assertEquals(17_500L, summary.myTotalTripCostCents) // 100 + 75
        assertEquals(20_000L, summary.myNetBalanceCents)    // paid 300 - share 100 = +200
        assertEquals(2, summary.settlements.size)
        assertTrue(summary.settlements.all { it.to.id == eu.id && it.amountCents == 10_000L })
    }

    @Test
    fun soloTrip_producesNoTransfers() {
        val solo = person("p1", "Eu", self = true)
        val exp = Expense(
            id = "e1",
            tripId = "t1",
            title = "Hotel",
            amountCents = 45_000L,
            category = ExpenseCategory.LODGING,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = solo.id,
            splitParticipantIds = listOf(solo.id),
            spentAt = 1L,
            updatedAt = 1L
        )

        val summary = BalanceCalculator.computeTripSummary(listOf(solo), listOf(exp))
        assertEquals(45_000L, summary.sharedTotalCents)
        assertEquals(0L, summary.myNetBalanceCents)
        assertTrue(summary.settlements.isEmpty())
    }

    @Test
    fun resolveExpenseTitle_defaultsToCategoryWhenBlank() {
        assertEquals(
            "Combustível",
            com.leandromeda.rumo.ui.screens.resolveExpenseTitle("   ", ExpenseCategory.FUEL)
        )
        assertEquals(
            "Posto Ipiranga",
            com.leandromeda.rumo.ui.screens.resolveExpenseTitle("  Posto Ipiranga ", ExpenseCategory.FUEL)
        )
    }

    @Test
    fun paidByAllEqually_countsInTotalsAndQuotas_withZeroPendingSettlement() {
        val eu = person("p1", "Leandro", self = true)
        val ana = person("p2", "Ana")

        // Odd cents (R$ 100,01) split equally and already settled by both -> zero debt!
        val settledDinner = Expense(
            id = "e-settled",
            tripId = "t1",
            title = "Jantar dividido na hora",
            amountCents = 10_001L,
            category = ExpenseCategory.FOOD,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = com.leandromeda.rumo.domain.model.ExpensePayer.SPLIT_SETTLED_ALL,
            splitParticipantIds = listOf(eu.id, ana.id),
            spentAt = 10L,
            updatedAt = 10L
        )

        val summary = BalanceCalculator.computeTripSummary(
            participants = listOf(eu, ana),
            expenses = listOf(settledDinner)
        )

        assertEquals(10_001L, summary.sharedTotalCents)
        assertEquals(5_001L, summary.mySharedQuotaCents)
        assertEquals(5_001L, summary.mySharedPaidCents)
        assertEquals(0L, summary.myNetBalanceCents)
        assertTrue(summary.settlements.isEmpty())
        assertTrue(summary.participantBalances.all { it.netCents == 0L })
    }
}
