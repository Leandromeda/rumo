package com.leandromeda.rumo.sync

import kotlinx.serialization.Serializable

/**
 * Wire payload exchanged between devices over Internet (E2EE) or Bluetooth RFCOMM.
 * By design, ONLY shared expenses are included — private expenses never appear in this schema.
 */
@Serializable
data class SyncTripPayload(
    val protocolVersion: Int = 1,
    val tripId: String,
    val syncCode: String,
    val name: String,
    val destination: String,
    val currencyCode: String,
    val createdAt: Long,
    val updatedAt: Long,
    val syncReceiptImages: Boolean = false,
    val syncReceiptImagesUpdatedAt: Long = 0L,
    val creatorDeviceId: String = "",
    val tripDetailsUpdatedAt: Long = 0L,
    val routeJson: String = "",
    val routeUpdatedAt: Long = 0L,
    val participants: List<SyncParticipantDto>,
    val sharedExpenses: List<SyncExpenseDto>,
    val settlements: List<SyncSettlementDto> = emptyList()
)

@Serializable
data class SyncParticipantDto(
    val id: String,
    val name: String,
    val colorIndex: Int,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val pixKey: String = ""
)

@Serializable
data class SyncReceiptItemDto(
    val id: String,
    val name: String,
    val amountCents: Long,
    val discountCents: Long = 0L
)

@Serializable
data class SyncExpenseDto(
    val id: String,
    val title: String,
    val amountCents: Long,
    val category: String,
    val paidByParticipantId: String,
    val splitParticipantIds: List<String>,
    val notes: String = "",
    val receiptItems: List<SyncReceiptItemDto> = emptyList(),
    val receiptUrl: String? = null,
    val receiptImageBase64: String? = null,
    val fuelLogJson: String = "",
    val createdByDeviceId: String = "",
    val lastModifiedByDeviceId: String = "",
    val spentAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false
)

@Serializable
data class SyncSettlementDto(
    val id: String,
    val fromParticipantId: String,
    val toParticipantId: String,
    val amountCents: Long,
    val note: String = "",
    val createdByDeviceId: String = "",
    val settledAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false
)

data class MergeStats(
    val addedExpenses: Int,
    val updatedExpenses: Int,
    val addedParticipants: Int,
    val tripMetadataUpdated: Boolean,
    val addedSettlements: Int = 0
) {
    val hasChanges: Boolean
        get() = addedExpenses > 0 || updatedExpenses > 0 || addedParticipants > 0 ||
            tripMetadataUpdated || addedSettlements > 0

    fun summaryPt(): String {
        if (!hasChanges) return "Tudo já está atualizado"
        val parts = buildList {
            if (addedExpenses > 0) add("+$addedExpenses gasto${if (addedExpenses > 1) "s" else ""}")
            if (updatedExpenses > 0) add("$updatedExpenses atualizado${if (updatedExpenses > 1) "s" else ""}")
            if (addedSettlements > 0) add("+$addedSettlements acerto${if (addedSettlements > 1) "s" else ""}")
            if (addedParticipants > 0) add("+$addedParticipants pessoa${if (addedParticipants > 1) "s" else ""}")
            if (isEmpty() && tripMetadataUpdated) add("dados da viagem atualizados")
        }
        return parts.joinToString(" · ")
    }
}
