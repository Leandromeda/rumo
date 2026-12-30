package com.leandromeda.rumo

import com.leandromeda.rumo.domain.logic.FuelCostCalculator
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.FuelExpenseLog
import com.leandromeda.rumo.domain.model.FuelType
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.sync.TripSyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FuelCostCalculatorTest {

    @Test
    fun calculatesExactFuelCostAndCostPerKm() {
        // 250 km at 12.5 km/L = 20.0 L * R$ 6.00/L = R$ 120.00 (R$ 0.48/km)
        val result = FuelCostCalculator.calculateFromInputs(
            distanceRaw = "250",
            autonomyRaw = "12,5",
            priceRaw = "6,00"
        )
        assertNotNull(result)
        assertEquals(12_000L, result!!.totalCostCents)
        assertEquals(48L, result.costPerKmCents)
        assertEquals("20,0 L", FuelCostCalculator.formatUnitsPt(result.unitsNeeded, FuelType.GASOLINE))
    }

    @Test
    fun handlesCngUnitAndThousandsFormatting() {
        // 1.200 km at 15 km/m³ = 80 m³ * R$ 4,50/m³ = R$ 360,00 (R$ 0,30/km)
        val result = FuelCostCalculator.calculateFromInputs(
            distanceRaw = "1.200",
            autonomyRaw = "15",
            priceRaw = "4,50"
        )
        assertNotNull(result)
        assertEquals(36_000L, result!!.totalCostCents)
        assertEquals(30L, result.costPerKmCents)
        assertEquals("80,0 m³", FuelCostCalculator.formatUnitsPt(result.unitsNeeded, FuelType.CNG))
    }

    @Test
    fun rejectsZeroOrInvalidInputs() {
        assertNull(FuelCostCalculator.calculateFromInputs("0", "12", "6,00"))
        assertNull(FuelCostCalculator.calculateFromInputs("100", "0", "6,00"))
        assertNull(FuelCostCalculator.calculateFromInputs("100", "12", ""))
    }

    @Test
    fun syncEngineRoundTripsFuelLogAndRecordedSettlements() {
        val trip = Trip(
            id = "t1",
            name = "Floripa",
            destination = "Florianópolis, SC",
            syncCode = "RUMO-1111-2222",
            createdAt = 1L,
            updatedAt = 1L
        )
        val p1 = Participant("p1", "t1", "Leandro", 0, true, 1L)
        val p2 = Participant("p2", "t1", "Ana", 1, false, 1L)
        val fuelLog = FuelExpenseLog(
            distanceKm = 320.5,
            fuelType = FuelType.ETHANOL,
            fuelPriceCentsPerUnit = 429L,
            autonomyKmPerUnit = 9.5,
            vehicleName = "Onix 1.0"
        )
        val fuelExp = Expense(
            id = "e1",
            tripId = "t1",
            title = "Combustível",
            amountCents = 14_473L,
            category = ExpenseCategory.FUEL,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = p1.id,
            splitParticipantIds = listOf(p1.id, p2.id),
            fuelLog = fuelLog,
            createdByDeviceId = "dev1",
            spentAt = 10L,
            updatedAt = 10L
        )
        val settlement = SettlementRecord(
            id = "s1",
            tripId = "t1",
            fromParticipantId = p2.id,
            toParticipantId = p1.id,
            amountCents = 7_236L,
            note = "PIX",
            createdByDeviceId = "dev1",
            settledAt = 20L,
            updatedAt = 20L
        )

        val payload = TripSyncEngine.buildOutgoingPayload(
            trip = trip,
            participants = listOf(p1, p2),
            expenses = listOf(fuelExp),
            localDeviceId = "dev1",
            settlements = listOf(settlement)
        )
        val decoded = TripSyncEngine.decodePayload(TripSyncEngine.encodePayload(payload))!!
        val outcome = TripSyncEngine.merge(
            localTrip = null,
            localParticipants = emptyList(),
            localExpenses = emptyList(),
            incoming = decoded,
            preferredUserName = "Ana",
            localDeviceId = "dev2"
        )

        assertEquals(1, outcome.mergedSharedExpenses.size)
        assertEquals(fuelLog, outcome.mergedSharedExpenses.first().fuelLog)
        assertEquals(1, outcome.mergedSettlements.size)
        assertEquals(7_236L, outcome.mergedSettlements.first().amountCents)
        assertEquals("PIX", outcome.mergedSettlements.first().note)
        assertEquals(1, outcome.stats.addedSettlements)
    }
}
