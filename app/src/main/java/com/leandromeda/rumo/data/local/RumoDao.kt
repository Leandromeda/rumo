package com.leandromeda.rumo.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RumoDao {

    @Query("SELECT * FROM trips ORDER BY updatedAt DESC")
    fun observeTrips(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :tripId LIMIT 1")
    fun observeTrip(tripId: String): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE id = :tripId LIMIT 1")
    suspend fun getTripById(tripId: String): TripEntity?

    @Query("SELECT * FROM trips WHERE syncCode = :syncCode LIMIT 1")
    suspend fun getTripBySyncCode(syncCode: String): TripEntity?

    // IMPORTANT: @Upsert performs INSERT -> UPDATE on conflict (never DELETE),
    // preventing SQLite ON DELETE CASCADE from wiping child participants/expenses.
    @Upsert
    suspend fun upsertTrip(trip: TripEntity)

    @Query("UPDATE trips SET updatedAt = :updatedAt WHERE id = :tripId")
    suspend fun updateTripUpdatedAt(tripId: String, updatedAt: Long)

    @Query(
        "UPDATE trips SET name = :name, destination = :destination, currencyCode = :currencyCode, " +
            "tripDetailsUpdatedAt = :updatedAt, updatedAt = :updatedAt WHERE id = :tripId"
    )
    suspend fun updateTripDetails(
        tripId: String,
        name: String,
        destination: String,
        currencyCode: String,
        updatedAt: Long
    )

    @Query(
        "UPDATE trips SET routeJson = :routeJson, routeUpdatedAt = :updatedAt, updatedAt = :updatedAt WHERE id = :tripId"
    )
    suspend fun updateTripRoute(
        tripId: String,
        routeJson: String,
        updatedAt: Long
    )

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteTripById(tripId: String)

    @Query("UPDATE trips SET lastSyncedAt = :timestamp, lastSyncTransport = :transport WHERE id = :tripId")
    suspend fun updateTripSyncMeta(tripId: String, timestamp: Long, transport: String)

    @Query("SELECT id FROM trips WHERE isCreatorDevice = 1")
    suspend fun getCreatorTripIds(): List<String>

    @Query("UPDATE trips SET syncReceiptImages = :enabled, syncReceiptImagesUpdatedAt = :updatedAt, updatedAt = :updatedAt WHERE isCreatorDevice = 1")
    suspend fun updateCreatorTripsReceiptSync(enabled: Boolean, updatedAt: Long)

    // Participants
    @Query("SELECT * FROM participants WHERE tripId = :tripId ORDER BY isCurrentUser DESC, name ASC")
    fun observeParticipants(tripId: String): Flow<List<ParticipantEntity>>

    @Query("SELECT * FROM participants WHERE tripId = :tripId")
    suspend fun getParticipantsForTrip(tripId: String): List<ParticipantEntity>

    @Query("SELECT * FROM participants")
    fun observeAllParticipants(): Flow<List<ParticipantEntity>>

    @Upsert
    suspend fun upsertParticipant(participant: ParticipantEntity)

    @Upsert
    suspend fun upsertParticipants(participants: List<ParticipantEntity>)

    @Query("UPDATE participants SET isCurrentUser = CASE WHEN id = :participantId THEN 1 ELSE 0 END WHERE tripId = :tripId")
    suspend fun setCurrentUserForTrip(tripId: String, participantId: String)

    @Query("UPDATE participants SET pixKey = :pixKey, updatedAt = :updatedAt WHERE id = :participantId")
    suspend fun updateParticipantPixKey(participantId: String, pixKey: String, updatedAt: Long)

    @Query("SELECT DISTINCT tripId FROM participants WHERE isCurrentUser = 1 AND deleted = 0")
    suspend fun getTripIdsWithCurrentUser(): List<String>

    @Query("UPDATE participants SET pixKey = :pixKey, updatedAt = :updatedAt WHERE isCurrentUser = 1 AND deleted = 0")
    suspend fun updateCurrentUserPixKeyAcrossTrips(pixKey: String, updatedAt: Long)

    @Query("UPDATE participants SET name = :newName, updatedAt = :updatedAt WHERE isCurrentUser = 1 AND name = 'Eu' AND deleted = 0")
    suspend fun renameDefaultSelfParticipants(newName: String, updatedAt: Long)

    // Expenses & Splits
    @Transaction
    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY spentAt DESC, updatedAt DESC")
    fun observeExpensesWithSplits(tripId: String): Flow<List<ExpenseWithSplits>>

    @Transaction
    @Query("SELECT * FROM expenses WHERE tripId = :tripId")
    suspend fun getExpensesWithSplitsForTrip(tripId: String): List<ExpenseWithSplits>

    @Query("SELECT * FROM expenses")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Upsert
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expense_splits WHERE expenseId = :expenseId")
    suspend fun deleteSplitsForExpense(expenseId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplits(splits: List<ExpenseSplitEntity>)

    @Transaction
    suspend fun saveExpenseWithSplits(expense: ExpenseEntity, splitParticipantIds: List<String>) {
        upsertExpense(expense)
        deleteSplitsForExpense(expense.id)
        if (splitParticipantIds.isNotEmpty()) {
            insertSplits(
                splitParticipantIds.distinct().map { pid ->
                    ExpenseSplitEntity(expenseId = expense.id, participantId = pid)
                }
            )
        }
    }

    // Recorded Settlements
    @Query("SELECT * FROM settlements WHERE tripId = :tripId ORDER BY settledAt DESC, updatedAt DESC")
    fun observeSettlements(tripId: String): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM settlements WHERE tripId = :tripId")
    suspend fun getSettlementsForTrip(tripId: String): List<SettlementEntity>

    @Upsert
    suspend fun upsertSettlement(settlement: SettlementEntity)

    @Upsert
    suspend fun upsertSettlements(settlements: List<SettlementEntity>)
}
