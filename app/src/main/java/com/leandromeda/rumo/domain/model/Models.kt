package com.leandromeda.rumo.domain.model

import kotlinx.serialization.Serializable

enum class ExpenseVisibility {
    SHARED,
    PRIVATE
}

enum class ExpenseCategory(val labelPt: String) {
    FOOD("Alimentação"),
    DRINKS("Bebida"),
    LODGING("Hospedagem"),
    TRANSPORT("Transporte"),
    FUEL("Combustível"),
    ENTERTAINMENT("Entretenimento"),
    GROCERIES("Mercado"),
    SHOPPING("Compras"),
    OTHER("Outros");

    companion object {
        fun fromNameOrDefault(name: String): ExpenseCategory = when (name) {
            "ACTIVITIES" -> ENTERTAINMENT
            else -> entries.firstOrNull { it.name == name } ?: OTHER
        }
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

@Serializable
data class RoutePoint(
    val id: String = "",
    val name: String,
    val subtitle: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null
}

@Serializable
data class TripRoute(
    val origin: RoutePoint? = null,
    val outboundStops: List<RoutePoint> = emptyList(),
    val destination: RoutePoint? = null,
    val isRoundTrip: Boolean = true,
    val sameReturnRoute: Boolean = true,
    val returnStops: List<RoutePoint> = emptyList(),
    val outboundDistanceMeters: Long? = null,
    val outboundDurationSeconds: Long? = null,
    val outboundPolyline: String? = null,
    val returnDistanceMeters: Long? = null,
    val returnDurationSeconds: Long? = null,
    val returnPolyline: String? = null
) {
    val hasAnyPoint: Boolean
        get() = origin != null || destination != null || outboundStops.isNotEmpty() || returnStops.isNotEmpty()

    val hasCompleteRoute: Boolean
        get() = origin != null && destination != null

    val effectiveReturnStops: List<RoutePoint>
        get() = if (sameReturnRoute) outboundStops.reversed() else returnStops

    val totalDistanceMeters: Long?
        get() = when {
            outboundDistanceMeters == null -> null
            !isRoundTrip -> outboundDistanceMeters
            returnDistanceMeters != null -> outboundDistanceMeters + returnDistanceMeters
            else -> outboundDistanceMeters * 2L
        }

    val totalDurationSeconds: Long?
        get() = when {
            outboundDurationSeconds == null -> null
            !isRoundTrip -> outboundDurationSeconds
            returnDurationSeconds != null -> outboundDurationSeconds + returnDurationSeconds
            else -> outboundDurationSeconds * 2L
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
    val syncReceiptImagesUpdatedAt: Long = 0L,
    val route: TripRoute = TripRoute(),
    val routeUpdatedAt: Long = 0L
)

data class Participant(
    val id: String,
    val tripId: String,
    val name: String,
    val colorIndex: Int,
    val isCurrentUser: Boolean,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val pixKey: String = ""
)

data class ReceiptItem(
    val id: String,
    val name: String,
    val amountCents: Long,
    val discountCents: Long = 0L
)

@Serializable
enum class FuelType(
    val labelPt: String,
    val unitLabel: String,
    val shortLabelPt: String = labelPt
) {
    GASOLINE("Gasolina", "L"),
    GASOLINE_ADDITIVE("Gas. Aditivada", "L", "Aditivada"),
    ETHANOL("Etanol", "L"),
    DIESEL("Diesel", "L"),
    CNG("GNV", "m³");

    companion object {
        fun fromNameOrDefault(name: String): FuelType =
            entries.firstOrNull { it.name == name } ?: GASOLINE
    }
}

@Serializable
data class FuelExpenseLog(
    val distanceKm: Double,
    val fuelType: FuelType = FuelType.GASOLINE,
    val fuelPriceCentsPerUnit: Long,
    val autonomyKmPerUnit: Double,
    val vehicleName: String = ""
) {
    val estimatedUnits: Double
        get() = if (autonomyKmPerUnit > 0.0) distanceKm / autonomyKmPerUnit else 0.0
}

/**
 * Special payer markers for shared expenses.
 * Using a dedicated sentinel in [Expense.paidByParticipantId] preserves 100% Room & Sync backward compatibility.
 */
object ExpensePayer {
    /** Every participant in [Expense.splitParticipantIds] paid their own equal share (divided & already settled). */
    const val SPLIT_SETTLED_ALL = "__RUMO_SPLIT_SETTLED_ALL__"

    fun isPaidByAllEqually(paidByParticipantId: String): Boolean =
        paidByParticipantId == SPLIT_SETTLED_ALL
}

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
    val fuelLog: FuelExpenseLog? = null,
    val createdByDeviceId: String = "",
    val lastModifiedByDeviceId: String = "",
    val spentAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false
)

/**
 * Recorded settlement payment (e.g., PIX or cash transfer) between two participants.
 * Reduces/zeros debt balances without inflating trip expense totals or charts.
 */
data class SettlementRecord(
    val id: String,
    val tripId: String,
    val fromParticipantId: String,
    val toParticipantId: String,
    val amountCents: Long,
    val note: String = "",
    val createdByDeviceId: String = "",
    val settledAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false
)

/**
 * Authorization policy for trips, shared expenses, and recorded settlements:
 * - Only the trip creator can edit trip details (name, destination, currency).
 * - PRIVATE expenses are strictly local and always editable on the local device.
 * - SHARED expenses and settlements can ONLY be edited or deleted by the author OR the trip creator.
 * - Legacy records created before v1.3.0 (blank `createdByDeviceId`) remain editable for backward compatibility.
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

    fun canDeleteSettlement(record: SettlementRecord, trip: Trip, localDeviceId: String): Boolean {
        if (canEditTripDetails(trip, localDeviceId)) return true
        if (record.createdByDeviceId.isBlank()) return true
        return record.createdByDeviceId == localDeviceId
    }
}

data class TripOverview(
    val trip: Trip,
    val participantCount: Int,
    val sharedExpenseCount: Int,
    val privateExpenseCount: Int,
    val sharedTotalCents: Long,
    val privateTotalCents: Long,
    val firstExpenseAt: Long? = null,
    val lastExpenseAt: Long? = null
)

data class ParticipantBalance(
    val participant: Participant,
    val paidCents: Long,
    val shareCents: Long,
    val settledOutCents: Long = 0L,
    val settledInCents: Long = 0L
) {
    val netCents: Long get() = (paidCents - shareCents) + settledOutCents - settledInCents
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
