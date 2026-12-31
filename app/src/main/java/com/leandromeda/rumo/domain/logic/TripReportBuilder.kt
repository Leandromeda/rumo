package com.leandromeda.rumo.domain.logic

import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.domain.model.TripFinancialSummary
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ReportCategoryBreakdown(
    val category: ExpenseCategory,
    val totalCents: Long,
    val count: Int,
    val fraction: Float
)

data class TripReportData(
    val trip: Trip,
    val includePrivate: Boolean,
    val destinationState: BrazilianState?,
    val dateRange: TripDateRange?,
    val participants: List<Participant>,
    val participantById: Map<String, Participant>,
    val includedExpenses: List<Expense>,
    val dayGroups: List<ExpenseDayGroup>,
    val categoryBreakdown: List<ReportCategoryBreakdown>,
    val summary: TripFinancialSummary,
    val recordedSettlements: List<SettlementRecord>,
    val includedTotalCents: Long,
    val generatedAtMillis: Long
)

/**
 * Pure report aggregator that prepares deterministic, privacy-respecting data for PDF export.
 */
object TripReportBuilder {

    private val fileDateFmt = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    fun build(
        trip: Trip,
        participants: List<Participant>,
        expenses: List<Expense>,
        recordedSettlements: List<SettlementRecord>,
        includePrivate: Boolean,
        generatedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): TripReportData {
        val activeParticipants = participants.filterNot { it.deleted }
        val activeExpenses = expenses.filterNot { it.deleted }
        val activeSettlements = recordedSettlements
            .filterNot { it.deleted }
            .sortedByDescending { it.settledAt }

        val includedExpenses = if (includePrivate) {
            activeExpenses
        } else {
            activeExpenses.filter { it.visibility == ExpenseVisibility.SHARED }
        }

        val summary = BalanceCalculator.computeTripSummary(
            participants = activeParticipants,
            expenses = includedExpenses,
            recordedSettlements = activeSettlements
        )

        val includedTotalCents = includedExpenses.sumOf { it.amountCents }

        val categoryBreakdown = if (includedTotalCents > 0L) {
            includedExpenses
                .groupBy { it.category }
                .map { (cat, list) ->
                    val sum = list.sumOf { it.amountCents }
                    ReportCategoryBreakdown(
                        category = cat,
                        totalCents = sum,
                        count = list.size,
                        fraction = sum.toFloat() / includedTotalCents.toFloat()
                    )
                }
                .sortedByDescending { it.totalCents }
        } else {
            emptyList()
        }

        val today = Instant.ofEpochMilli(generatedAtMillis).atZone(zoneId).toLocalDate()
        // Chronological order (oldest -> newest) reads naturally as a travel report
        val dayGroups = ExpenseDayGrouper
            .groupByDay(includedExpenses, zoneId = zoneId, today = today)
            .reversed()
            .map { group ->
                group.copy(
                    expenses = group.expenses.sortedWith(
                        compareBy<Expense> { it.spentAt }.thenBy { it.updatedAt }
                    )
                )
            }

        val dateRange = ExpenseDayGrouper.computeTripDateRange(includedExpenses, zoneId = zoneId)
        val destinationState = BrazilianStateResolver.resolveForTrip(trip)

        return TripReportData(
            trip = trip,
            includePrivate = includePrivate,
            destinationState = destinationState,
            dateRange = dateRange,
            participants = activeParticipants,
            participantById = activeParticipants.associateBy { it.id },
            includedExpenses = includedExpenses,
            dayGroups = dayGroups,
            categoryBreakdown = categoryBreakdown,
            summary = summary,
            recordedSettlements = activeSettlements,
            includedTotalCents = includedTotalCents,
            generatedAtMillis = generatedAtMillis
        )
    }

    fun buildSafeFileName(
        tripName: String,
        generatedAtMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val nfd = Normalizer.normalize(tripName.trim(), Normalizer.Form.NFD)
        val ascii = nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val slug = ascii
            .replace(Regex("[^A-Za-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .ifBlank { "Viagem" }
        val datePart = Instant.ofEpochMilli(generatedAtMillis)
            .atZone(zoneId)
            .toLocalDate()
            .format(fileDateFmt)
        return "Rumo-$slug-$datePart.pdf"
    }
}
