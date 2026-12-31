package com.leandromeda.rumo

import com.leandromeda.rumo.domain.logic.BrazilianState
import com.leandromeda.rumo.domain.logic.TripReportBuilder
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TripReportBuilderTest {

    private val zone = ZoneId.of("America/Sao_Paulo")

    private fun epochMillis(year: Int, month: Int, day: Int, hour: Int = 12): Long =
        LocalDate.of(year, month, day)
            .atTime(hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private val sampleTrip = Trip(
        id = "trip-1",
        name = "Réveillon em Florianópolis",
        destination = "Florianópolis, SC",
        currencyCode = "BRL",
        syncCode = "RUMO-1234",
        createdAt = 1L,
        updatedAt = 1L
    )

    private val leandro = Participant(
        id = "p1",
        tripId = "trip-1",
        name = "Leandro",
        colorIndex = 0,
        isCurrentUser = true,
        updatedAt = 1L
    )

    private val ana = Participant(
        id = "p2",
        tripId = "trip-1",
        name = "Ana",
        colorIndex = 1,
        isCurrentUser = false,
        updatedAt = 1L
    )

    @Test
    fun build_excludesPrivateExpensesByDefault_andRecalculatesBreakdown() {
        val sharedDay1 = Expense(
            id = "e1",
            tripId = "trip-1",
            title = "Hotel",
            amountCents = 40_000L,
            category = ExpenseCategory.LODGING,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = leandro.id,
            splitParticipantIds = listOf(leandro.id, ana.id),
            spentAt = epochMillis(2026, 12, 28, 14),
            updatedAt = 10L
        )
        val sharedDay2 = Expense(
            id = "e2",
            tripId = "trip-1",
            title = "Almoço",
            amountCents = 10_000L,
            category = ExpenseCategory.FOOD,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = leandro.id,
            splitParticipantIds = listOf(leandro.id, ana.id),
            spentAt = epochMillis(2026, 12, 29, 13),
            updatedAt = 20L
        )
        val privateGift = Expense(
            id = "e3",
            tripId = "trip-1",
            title = "Presente pessoal",
            amountCents = 15_000L,
            category = ExpenseCategory.SHOPPING,
            visibility = ExpenseVisibility.PRIVATE,
            paidByParticipantId = leandro.id,
            splitParticipantIds = emptyList(),
            spentAt = epochMillis(2026, 12, 30, 10),
            updatedAt = 30L
        )
        val deletedExpense = Expense(
            id = "e4",
            tripId = "trip-1",
            title = "Cancelado",
            amountCents = 99_900L,
            category = ExpenseCategory.OTHER,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = leandro.id,
            splitParticipantIds = listOf(leandro.id, ana.id),
            spentAt = epochMillis(2026, 12, 29, 18),
            updatedAt = 40L,
            deleted = true
        )

        val report = TripReportBuilder.build(
            trip = sampleTrip,
            participants = listOf(leandro, ana),
            expenses = listOf(sharedDay2, privateGift, sharedDay1, deletedExpense),
            recordedSettlements = emptyList(),
            includePrivate = false,
            generatedAtMillis = epochMillis(2026, 12, 31, 10),
            zoneId = zone
        )

        assertFalse(report.includePrivate)
        assertEquals(BrazilianState.SC, report.destinationState)
        assertEquals(2, report.includedExpenses.size)
        assertEquals(50_000L, report.includedTotalCents)
        assertEquals(0L, report.summary.privateTotalCents)
        assertEquals(2, report.categoryBreakdown.size)
        assertEquals(ExpenseCategory.LODGING, report.categoryBreakdown[0].category)
        assertEquals(40_000L, report.categoryBreakdown[0].totalCents)
        assertEquals(ExpenseCategory.FOOD, report.categoryBreakdown[1].category)
        assertEquals(10_000L, report.categoryBreakdown[1].totalCents)

        // Chronological order: Dec 28 before Dec 29
        assertEquals(2, report.dayGroups.size)
        assertEquals(LocalDate.of(2026, 12, 28), report.dayGroups[0].date)
        assertEquals(LocalDate.of(2026, 12, 29), report.dayGroups[1].date)
        assertEquals(2, report.dateRange?.totalDays)
    }

    @Test
    fun build_includesPrivateExpenses_whenOptedIn() {
        val shared = Expense(
            id = "e1",
            tripId = "trip-1",
            title = "Combustível",
            amountCents = 20_000L,
            category = ExpenseCategory.FUEL,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = leandro.id,
            splitParticipantIds = listOf(leandro.id, ana.id),
            spentAt = epochMillis(2026, 12, 28, 9),
            updatedAt = 10L
        )
        val privateExp = Expense(
            id = "e2",
            tripId = "trip-1",
            title = "Café particular",
            amountCents = 5_000L,
            category = ExpenseCategory.FOOD,
            visibility = ExpenseVisibility.PRIVATE,
            paidByParticipantId = leandro.id,
            splitParticipantIds = emptyList(),
            spentAt = epochMillis(2026, 12, 28, 16),
            updatedAt = 20L
        )

        val report = TripReportBuilder.build(
            trip = sampleTrip,
            participants = listOf(leandro, ana),
            expenses = listOf(shared, privateExp),
            recordedSettlements = emptyList(),
            includePrivate = true,
            generatedAtMillis = epochMillis(2026, 12, 31, 10),
            zoneId = zone
        )

        assertTrue(report.includePrivate)
        assertEquals(2, report.includedExpenses.size)
        assertEquals(25_000L, report.includedTotalCents)
        assertEquals(20_000L, report.summary.sharedTotalCents)
        assertEquals(5_000L, report.summary.privateTotalCents)
        assertEquals(15_000L, report.summary.myTotalTripCostCents)
    }

    @Test
    fun build_appliesRecordedSettlementsToPendingTransfers() {
        val shared = Expense(
            id = "e1",
            tripId = "trip-1",
            title = "Passeio de barco",
            amountCents = 20_000L,
            category = ExpenseCategory.ENTERTAINMENT,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = leandro.id,
            splitParticipantIds = listOf(leandro.id, ana.id),
            spentAt = epochMillis(2026, 12, 29, 10),
            updatedAt = 10L
        )
        val pixSettlement = SettlementRecord(
            id = "s1",
            tripId = "trip-1",
            fromParticipantId = ana.id,
            toParticipantId = leandro.id,
            amountCents = 10_000L,
            note = "PIX na hora",
            settledAt = epochMillis(2026, 12, 29, 19),
            updatedAt = 30L
        )

        val report = TripReportBuilder.build(
            trip = sampleTrip,
            participants = listOf(leandro, ana),
            expenses = listOf(shared),
            recordedSettlements = listOf(pixSettlement),
            includePrivate = false,
            generatedAtMillis = epochMillis(2026, 12, 31, 10),
            zoneId = zone
        )

        assertTrue(report.summary.settlements.isEmpty())
        assertEquals(1, report.recordedSettlements.size)
        assertEquals(0L, report.summary.myNetBalanceCents)
    }

    @Test
    fun buildSafeFileName_stripsDiacriticsAndUnsafeChars() {
        val fileName = TripReportBuilder.buildSafeFileName(
            tripName = "Réveillon em São José / SC! #2026",
            generatedAtMillis = epochMillis(2026, 12, 31, 12),
            zoneId = zone
        )
        assertEquals("Rumo-Reveillon-em-Sao-Jose-SC-2026-20261231.pdf", fileName)
        val fallback = TripReportBuilder.buildSafeFileName(
            tripName = "  !!!  ",
            generatedAtMillis = epochMillis(2026, 12, 31, 12),
            zoneId = zone
        )
        assertEquals("Rumo-Viagem-20261231.pdf", fallback)
    }
}
