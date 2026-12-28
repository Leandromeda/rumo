package com.leandromeda.rumo.domain.model

enum class ExpenseVisibility {
    SHARED,
    PRIVATE
}

enum class ExpenseCategory(val labelPt: String) {
    FOOD("Alimentação"),
    LODGING("Hospedagem"),
    TRANSPORT("Transporte"),
    FUEL("Combustível"),
    ACTIVITIES("Passeios"),
    GROCERIES("Mercado"),
    SHOPPING("Compras"),
    OTHER("Outros");

    companion object {
        fun fromNameOrDefault(name: String): ExpenseCategory =
            entries.firstOrNull { it.name == name } ?: OTHER
    }
}

enum class SyncTransport(val labelPt: String) {
    INTERNET("Internet"),
    BLUETOOTH("Bluetooth")
}

enum class ThemeMode(val labelPt: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Escuro");

    companion object {
        fun fromNameOrDefault(name: String): ThemeMode =
            entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

data class Trip(
    val id: String,
    val name: String,
    val destination: String,
    val currencyCode: String = "BRL",
    val syncCode: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastSyncedAt: Long? = null,
    val lastSyncTransport: SyncTransport? = null,
    val isCreatorDevice: Boolean = true,
    val creatorDeviceId: String = "",
    val tripDetailsUpdatedAt: Long = 0L,
    val syncReceiptImages: Boolean = false,
    val syncReceiptImagesUpdatedAt: Long = 0L
)

data class Participant(
    val id: String,
    val tripId: String,
    val name: String,
    val colorIndex: Int,
    val isCurrentUser: Boolean,
    val updatedAt: Long,
    val deleted: Boolean = false
)

data class ReceiptItem(
    val id: String,
    val name: String,
    val amountCents: Long,
    val discountCents: Long = 0L
)

data class Expense(
    val id: String,
    val tripId: String,
    val title: String,
    val amountCents: Long,
    val category: ExpenseCategory,
    val visibility: ExpenseVisibility = ExpenseVisibility.SHARED,
    val paidByParticipantId: String,
    val splitParticipantIds: List<String>,
    val notes: String = "",
    val receiptImagePath: String? = null,
    val receiptUrl: String? = null,
    val receiptItems: List<ReceiptItem> = emptyList(),
    val createdByDeviceId: String = "",
    val lastModifiedByDeviceId: String = "",
    val spentAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false
)

/**
 * Authorization policy for trips and shared expenses:
 * - Only the trip creator can edit trip details (name, destination, currency).
 * - PRIVATE expenses are strictly local and always editable on the local device.
 * - SHARED expenses can ONLY be edited or deleted by the expense author OR the trip creator.
 * - Legacy expenses created before v1.3.0 (blank `createdByDeviceId`) remain editable for backward compatibility.
 */
object ExpensePermissions {
    fun canEditTripDetails(trip: Trip, localDeviceId: String): Boolean {
        if (trip.isCreatorDevice) return true
        return trip.creatorDeviceId.isNotBlank() && trip.creatorDeviceId == localDeviceId
    }

    fun canEditOrDelete(expense: Expense, trip: Trip, localDeviceId: String): Boolean {
        if (expense.visibility == ExpenseVisibility.PRIVATE) return true
        if (canEditTripDetails(trip, localDeviceId)) return true
        if (expense.createdByDeviceId.isBlank()) return true
        return expense.createdByDeviceId == localDeviceId
    }
}

data class TripOverview(
    val trip: Trip,
    val participantCount: Int,
    val sharedExpenseCount: Int,
    val privateExpenseCount: Int,
    val sharedTotalCents: Long,
    val privateTotalCents: Long
)

data class ParticipantBalance(
    val participant: Participant,
    val paidCents: Long,
    val shareCents: Long
) {
    val netCents: Long get() = paidCents - shareCents
}

data class SettlementTransfer(
    val from: Participant,
    val to: Participant,
    val amountCents: Long
)

data class TripFinancialSummary(
    val sharedTotalCents: Long,
    val privateTotalCents: Long,
    val mySharedPaidCents: Long,
    val mySharedQuotaCents: Long,
    val myTotalTripCostCents: Long,
    val myNetBalanceCents: Long,
    val participantBalances: List<ParticipantBalance>,
    val settlements: List<SettlementTransfer>
)

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data class InProgress(val transport: SyncTransport, val message: String) : SyncStatus
    data class Success(val transport: SyncTransport, val message: String, val timestamp: Long) : SyncStatus
    data class Error(val transport: SyncTransport, val message: String) : SyncStatus
}
