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

    @Test
    fun orphanedRemovedPayer_preservesZeroSumInvariantAndDoesNotCorruptBalances() {
        val eu = person("p1", "Leandro", self = true)
        val ana = person("p2", "Ana")
        val pedroRemoved = person("p3", "Pedro").copy(deleted = true)

        val oldExpenseByRemovedPayer = Expense(
            id = "e-old",
            tripId = "t1",
            title = "Bebidas",
            amountCents = 10_000L,
            category = ExpenseCategory.DRINKS,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = pedroRemoved.id,
            splitParticipantIds = listOf(eu.id, ana.id, pedroRemoved.id),
            spentAt = 10L,
            updatedAt = 10L
        )
        val newExpenseByAna = Expense(
            id = "e-new",
            tripId = "t1",
            title = "Almoço",
            amountCents = 8_000L,
            category = ExpenseCategory.FOOD,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = ana.id,
            splitParticipantIds = listOf(eu.id, ana.id),
            spentAt = 11L,
            updatedAt = 11L
        )

        val summary = BalanceCalculator.computeTripSummary(
            participants = listOf(eu, ana, pedroRemoved),
            expenses = listOf(oldExpenseByRemovedPayer, newExpenseByAna)
        )

        assertEquals(18_000L, summary.sharedTotalCents)
        // Zero-sum invariant MUST hold: sum(paid) == sum(share) and sum(net) == 0
        assertEquals(
            summary.participantBalances.sumOf { it.paidCents },
            summary.participantBalances.sumOf { it.shareCents }
        )
        assertEquals(0L, summary.participantBalances.sumOf { it.netCents })
        // Ana paid R$ 80,00 for both -> Leandro owes Ana exactly R$ 40,00
        assertEquals(-4_000L, summary.myNetBalanceCents)
        assertEquals(1, summary.settlements.size)
        assertEquals(eu.id, summary.settlements.first().from.id)
        assertEquals(ana.id, summary.settlements.first().to.id)
        assertEquals(4_000L, summary.settlements.first().amountCents)
    }

    @Test
    fun simplifyDebts_pairsExactMatchesFirstToMinimizeTransfers() {
        val a = person("a", "A")
        val b = person("b", "B")
        val c = person("c", "C")
        val d = person("d", "D")
        val e = person("e", "E")

        // Creditors: A (+70), B (+50) | Debtors: C (-50), D (-40), E (-30)
        // Optimal is 3 transfers: C->B (50), D->A (40), E->A (30)
        val balances = listOf(
            com.leandromeda.rumo.domain.model.ParticipantBalance(a, paidCents = 7_000L, shareCents = 0L),
            com.leandromeda.rumo.domain.model.ParticipantBalance(b, paidCents = 5_000L, shareCents = 0L),
            com.leandromeda.rumo.domain.model.ParticipantBalance(c, paidCents = 0L, shareCents = 5_000L),
            com.leandromeda.rumo.domain.model.ParticipantBalance(d, paidCents = 0L, shareCents = 4_000L),
            com.leandromeda.rumo.domain.model.ParticipantBalance(e, paidCents = 0L, shareCents = 3_000L)
        )

        val transfers = BalanceCalculator.simplifyDebts(balances)
        assertEquals(3, transfers.size)
        assertEquals(12_000L, transfers.sumOf { it.amountCents })
        assertTrue(transfers.any { it.from.id == "c" && it.to.id == "b" && it.amountCents == 5_000L })
        assertTrue(transfers.any { it.from.id == "d" && it.to.id == "a" && it.amountCents == 4_000L })
        assertTrue(transfers.any { it.from.id == "e" && it.to.id == "a" && it.amountCents == 3_000L })
    }

    @Test
    fun parseAmountToCents_handlesBrazilianAndUsFormatsAndExactDecimals() {
        val parse = com.leandromeda.rumo.ui.components.Formatters::parseAmountToCents
        assertEquals(125_050L, parse("1.250,50"))
        assertEquals(125_050L, parse("1,250.50"))
        assertEquals(120_000L, parse("1.200"))
        assertEquals(125_000_000L, parse("1.250.000"))
        assertEquals(1_250L, parse("12,50"))
        assertEquals(1_250L, parse("12.50"))
        assertEquals(1_250L, parse("12.5"))
        assertEquals(50L, parse("0,50"))
        assertEquals(1_999L, parse("R$ 19,99"))
        assertEquals(null, parse("0,004"))
        assertEquals(null, parse("0,00"))
        assertEquals(null, parse(""))
    }

    @Test
    fun drinksCategory_resolvesLabelAndLegacyActivitiesMapsToEntertainment() {
        assertEquals("Bebida", ExpenseCategory.DRINKS.labelPt)
        assertEquals(ExpenseCategory.DRINKS, ExpenseCategory.fromNameOrDefault("DRINKS"))
        assertEquals("Bebida", com.leandromeda.rumo.ui.screens.resolveExpenseTitle("", ExpenseCategory.DRINKS))
        assertTrue(ExpenseCategory.entries.none { it.name == "ACTIVITIES" })
        assertEquals(ExpenseCategory.ENTERTAINMENT, ExpenseCategory.fromNameOrDefault("ACTIVITIES"))
    }

    @Test
    fun recordedSettlements_reduceAndZeroBalances_withoutInflatingTripTotals() {
        val eu = person("p1", "Leandro", self = true)
        val ana = person("p2", "Ana")
        val pedro = person("p3", "Pedro")

        val dinner = Expense(
            id = "e1",
            tripId = "t1",
            title = "Jantar",
            amountCents = 30_000L, // R$ 300,00 -> R$ 100,00 cada
            category = ExpenseCategory.FOOD,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = eu.id,
            splitParticipantIds = listOf(eu.id, ana.id, pedro.id),
            spentAt = 10L,
            updatedAt = 10L
        )

        // Ana sends a partial PIX of R$ 60,00 to Leandro
        val partialPix = com.leandromeda.rumo.domain.model.SettlementRecord(
            id = "s1",
            tripId = "t1",
            fromParticipantId = ana.id,
            toParticipantId = eu.id,
            amountCents = 6_000L,
            note = "PIX parcial",
            settledAt = 20L,
            updatedAt = 20L
        )

        val partialSummary = BalanceCalculator.computeTripSummary(
            participants = listOf(eu, ana, pedro),
            expenses = listOf(dinner),
            recordedSettlements = listOf(partialPix)
        )

        // Trip spending total and personal quota MUST stay unchanged!
        assertEquals(30_000L, partialSummary.sharedTotalCents)
        assertEquals(10_000L, partialSummary.mySharedQuotaCents)
        assertEquals(10_000L, partialSummary.myTotalTripCostCents)
        // Leandro now receives R$ 140,00 (R$ 100 from Pedro + R$ 40 remaining from Ana)
        assertEquals(14_000L, partialSummary.myNetBalanceCents)
        assertEquals(0L, partialSummary.participantBalances.sumOf { it.netCents })
        assertEquals(2, partialSummary.settlements.size)
        assertTrue(partialSummary.settlements.any { it.from.id == ana.id && it.to.id == eu.id && it.amountCents == 4_000L })
        assertTrue(partialSummary.settlements.any { it.from.id == pedro.id && it.to.id == eu.id && it.amountCents == 10_000L })

        // Full settlement: record remaining transfers -> everyone reaches 0
        val remainingSettlements = partialSummary.settlements.mapIndexed { idx, t ->
            com.leandromeda.rumo.domain.model.SettlementRecord(
                id = "full_$idx",
                tripId = "t1",
                fromParticipantId = t.from.id,
                toParticipantId = t.to.id,
                amountCents = t.amountCents,
                note = "Acerto total",
                settledAt = 30L + idx,
                updatedAt = 30L + idx
            )
        }

        val settledSummary = BalanceCalculator.computeTripSummary(
            participants = listOf(eu, ana, pedro),
            expenses = listOf(dinner),
            recordedSettlements = listOf(partialPix) + remainingSettlements
        )

        assertEquals(30_000L, settledSummary.sharedTotalCents)
        assertEquals(0L, settledSummary.myNetBalanceCents)
        assertTrue(settledSummary.settlements.isEmpty())
        assertTrue(settledSummary.participantBalances.all { it.netCents == 0L })

        // A new expense added AFTER full settlement starts cleanly from zero
        val newDrinks = Expense(
            id = "e2",
            tripId = "t1",
            title = "Bebidas",
            amountCents = 9_000L, // R$ 90,00 -> R$ 30,00 cada, paid by Ana
            category = ExpenseCategory.DRINKS,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = ana.id,
            splitParticipantIds = listOf(eu.id, ana.id, pedro.id),
            spentAt = 40L,
            updatedAt = 40L
        )
        val afterNewExpense = BalanceCalculator.computeTripSummary(
            participants = listOf(eu, ana, pedro),
            expenses = listOf(dinner, newDrinks),
            recordedSettlements = listOf(partialPix) + remainingSettlements
        )
        assertEquals(39_000L, afterNewExpense.sharedTotalCents)
        assertEquals(-3_000L, afterNewExpense.myNetBalanceCents) // Leandro only owes R$ 30,00 to Ana
        assertEquals(2, afterNewExpense.settlements.size)
        assertTrue(afterNewExpense.settlements.all { it.to.id == ana.id && it.amountCents == 3_000L })
    }
}
