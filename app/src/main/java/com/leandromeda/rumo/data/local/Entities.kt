package com.leandromeda.rumo.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey val id: String,
    val name: String,
    val destination: String,
    val currencyCode: String,
    val syncCode: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastSyncedAt: Long? = null,
    val lastSyncTransport: String? = null,
    val isCreatorDevice: Boolean = true,
    val creatorDeviceId: String = "",
    val tripDetailsUpdatedAt: Long = 0L,
    val syncReceiptImages: Boolean = false,
    val syncReceiptImagesUpdatedAt: Long = 0L,
    val routeJson: String = "",
    val routeUpdatedAt: Long = 0L
)

@Entity(
    tableName = "participants",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class ParticipantEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val name: String,
    val colorIndex: Int,
    val isCurrentUser: Boolean,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val pixKey: String = ""
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId"), Index("visibility")]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val title: String,
    val amountCents: Long,
    val category: String,
    val visibility: String,
    val paidByParticipantId: String,
    val notes: String,
    val spentAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val receiptImagePath: String? = null,
    val receiptUrl: String? = null,
    val receiptItemsJson: String = "[]",
    val fuelLogJson: String = "",
    val createdByDeviceId: String = "",
    val lastModifiedByDeviceId: String = ""
)

@Entity(
    tableName = "expense_splits",
    primaryKeys = ["expenseId", "participantId"],
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("expenseId"), Index("participantId")]
)
data class ExpenseSplitEntity(
    val expenseId: String,
    val participantId: String
)

data class ExpenseWithSplits(
    @Embedded val expense: ExpenseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "expenseId"
    )
    val splits: List<ExpenseSplitEntity>
)

@Entity(
    tableName = "settlements",
    foreignKeys = [
        ForeignKey(
            entity = TripEntity::class,
            parentColumns = ["id"],
            childColumns = ["tripId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("tripId")]
)
data class SettlementEntity(
    @PrimaryKey val id: String,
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
