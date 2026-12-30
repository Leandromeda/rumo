package com.leandromeda.rumo.domain.logic

import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpensePayer
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.ParticipantBalance
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.SettlementTransfer
import com.leandromeda.rumo.domain.model.TripFinancialSummary
import kotlin.math.min

/**
 * Pure financial calculation engine for Rumo.
 * - Handles exact integer cent splitting without rounding drift.
 * - Strictly separates SHARED expenses (group balances & settlements) from
 *   PRIVATE expenses (individual tracking only).
 * - Supports "paid by all equally (already settled)" expenses via [ExpensePayer.SPLIT_SETTLED_ALL].
 * - Incorporates recorded settlement payments (e.g. partial PIX or full settlement) without
 *   inflating total trip expenses or quotas.
 * - Simplifies group debts into the minimum set of transfers.
 */
object BalanceCalculator {

    /**
     * Splits [amountCents] evenly across [participantIds] deterministically so
     * every device arrives at identical per-person cents even when not divisible.
     */
    fun splitAmountEvenly(amountCents: Long, participantIds: List<String>): Map<String, Long> {
        val uniqueSorted = participantIds.distinct().sorted()
        if (uniqueSorted.isEmpty() || amountCents <= 0L) return emptyMap()

        val count = uniqueSorted.size
        val baseShare = amountCents / count
        val remainder = (amountCents % count).toInt()

        return buildMap(count) {
            uniqueSorted.forEachIndexed { index, participantId ->
                put(participantId, baseShare + if (index < remainder) 1L else 0L)
            }
        }
    }

    fun computeTripSummary(
        participants: List<Participant>,
        expenses: List<Expense>,
        recordedSettlements: List<SettlementRecord> = emptyList()
    ): TripFinancialSummary {
        val activeParticipants = participants.filterNot { it.deleted }
        val activeExpenses = expenses.filterNot { it.deleted }
        val activeSettlements = recordedSettlements.filterNot { it.deleted }

        val sharedExpenses = activeExpenses.filter { it.visibility == ExpenseVisibility.SHARED }
        val privateExpenses = activeExpenses.filter { it.visibility == ExpenseVisibility.PRIVATE }

        val sharedTotalCents = sharedExpenses.sumOf { it.amountCents }
        val privateTotalCents = privateExpenses.sumOf { it.amountCents }

        val paidByMap = mutableMapOf<String, Long>()
        val shareByMap = mutableMapOf<String, Long>()
        val settledOutMap = mutableMapOf<String, Long>()
        val settledInMap = mutableMapOf<String, Long>()
        activeParticipants.forEach {
            paidByMap[it.id] = 0L
            shareByMap[it.id] = 0L
            settledOutMap[it.id] = 0L
            settledInMap[it.id] = 0L
        }

        val activeIds = activeParticipants.map { it.id }.toSet()

        for (expense in sharedExpenses) {
            val validSplitTargets = expense.splitParticipantIds
                .filter { it in activeIds }
                .ifEmpty {
                    // Fallback to all active participants if split list was empty
                    activeParticipants.map { it.id }
                }

            val splitMap = splitAmountEvenly(expense.amountCents, validSplitTargets)
            splitMap.forEach { (pid, share) ->
                shareByMap[pid] = (shareByMap[pid] ?: 0L) + share
            }

            if (ExpensePayer.isPaidByAllEqually(expense.paidByParticipantId) ||
                expense.paidByParticipantId !in activeIds
            ) {
                // Everyone in the split paid their exact equal share (or orphaned payer removed):
                // preserves sharedTotalCents & per-person quotas while strictly keeping sum(netCents) == 0.
                splitMap.forEach { (pid, share) ->
                    paidByMap[pid] = (paidByMap[pid] ?: 0L) + share
                }
            } else {
                paidByMap[expense.paidByParticipantId] =
                    (paidByMap[expense.paidByParticipantId] ?: 0L) + expense.amountCents
            }
        }

        // Apply recorded settlements (e.g., partial PIX or full settlement) preserving zero-sum invariant
        for (record in activeSettlements) {
            if (record.amountCents <= 0L) continue
            if (record.fromParticipantId == record.toParticipantId) continue
            if (record.fromParticipantId !in activeIds || record.toParticipantId !in activeIds) continue

            settledOutMap[record.fromParticipantId] =
                (settledOutMap[record.fromParticipantId] ?: 0L) + record.amountCents
            settledInMap[record.toParticipantId] =
                (settledInMap[record.toParticipantId] ?: 0L) + record.amountCents
        }

        val balances = activeParticipants.map { participant ->
            ParticipantBalance(
                participant = participant,
                paidCents = paidByMap[participant.id] ?: 0L,
                shareCents = shareByMap[participant.id] ?: 0L,
                settledOutCents = settledOutMap[participant.id] ?: 0L,
                settledInCents = settledInMap[participant.id] ?: 0L
            )
        }.sortedWith(
            compareByDescending<ParticipantBalance> { it.netCents }
                .thenBy { it.participant.id }
        )

        val currentUser = activeParticipants.firstOrNull { it.isCurrentUser }
            ?: activeParticipants.firstOrNull()
        val currentUserBalance = balances.firstOrNull { it.participant.id == currentUser?.id }

        val mySharedPaidCents = currentUserBalance?.paidCents ?: 0L
        val mySharedQuotaCents = currentUserBalance?.shareCents ?: 0L
        val myNetBalanceCents = currentUserBalance?.netCents ?: 0L
        val myTotalTripCostCents = mySharedQuotaCents + privateTotalCents

        val settlements = simplifyDebts(balances)

        return TripFinancialSummary(
            sharedTotalCents = sharedTotalCents,
            privateTotalCents = privateTotalCents,
            mySharedPaidCents = mySharedPaidCents,
            mySharedQuotaCents = mySharedQuotaCents,
            myTotalTripCostCents = myTotalTripCostCents,
            myNetBalanceCents = myNetBalanceCents,
            participantBalances = balances,
            settlements = settlements
        )
    }

    /**
     * Deterministic debt simplification:
     * 1. Exact-match pass: pairs any debtor and creditor with identical amounts in 1 transfer.
     * 2. Greedy min-cash-flow pass: pairs largest remaining debtor with largest remaining creditor.
     * Secondary sort by participant ID guarantees identical transfer lists across all devices.
     */
    fun simplifyDebts(balances: List<ParticipantBalance>): List<SettlementTransfer> {
        data class MutableAccount(val participant: Participant, var cents: Long)

        val accountOrder = compareByDescending<MutableAccount> { it.cents }
            .thenBy { it.participant.id }

        val creditors = balances
            .filter { it.netCents > 0L }
            .map { MutableAccount(it.participant, it.netCents) }
            .sortedWith(accountOrder)
            .toMutableList()

        val debtors = balances
            .filter { it.netCents < 0L }
            .map { MutableAccount(it.participant, -it.netCents) }
            .sortedWith(accountOrder)
            .toMutableList()

        val transfers = mutableListOf<SettlementTransfer>()

        // Pass 1: exact 1-to-1 matches avoid splitting an exact settlement across multiple hops
        for (debtor in debtors) {
            if (debtor.cents <= 0L) continue
            val exactCreditor = creditors.firstOrNull { it.cents == debtor.cents } ?: continue
            val settled = debtor.cents
            transfers += SettlementTransfer(
                from = debtor.participant,
                to = exactCreditor.participant,
                amountCents = settled
            )
            debtor.cents = 0L
            exactCreditor.cents = 0L
        }

        // Pass 2: greedy matching for remaining non-zero accounts
        val remCreditors = creditors.filter { it.cents > 0L }.sortedWith(accountOrder)
        val remDebtors = debtors.filter { it.cents > 0L }.sortedWith(accountOrder)

        var cIdx = 0
        var dIdx = 0
        while (cIdx < remCreditors.size && dIdx < remDebtors.size) {
            val creditor = remCreditors[cIdx]
            val debtor = remDebtors[dIdx]
            val settled = min(creditor.cents, debtor.cents)

            if (settled > 0L) {
                transfers += SettlementTransfer(
                    from = debtor.participant,
                    to = creditor.participant,
                    amountCents = settled
                )
            }

            creditor.cents -= settled
            debtor.cents -= settled

            if (creditor.cents == 0L) cIdx++
            if (debtor.cents == 0L) dIdx++
        }

        return transfers
    }
}
