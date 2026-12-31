package com.leandromeda.rumo.data.repository

import android.content.Context
import com.leandromeda.rumo.data.local.ExpenseEntity
import com.leandromeda.rumo.data.local.ExpenseWithSplits
import com.leandromeda.rumo.data.local.ParticipantEntity
import com.leandromeda.rumo.data.local.PreferencesStore
import com.leandromeda.rumo.data.local.RumoDao
import com.leandromeda.rumo.data.local.SettlementEntity
import com.leandromeda.rumo.data.local.TripEntity
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.FuelExpenseLog
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.ReceiptItem
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.SettlementTransfer
import com.leandromeda.rumo.domain.model.SyncTransport
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.domain.model.TripOverview
import com.leandromeda.rumo.receipt.ReceiptOcrManager
import com.leandromeda.rumo.sync.BluetoothSyncManager
import com.leandromeda.rumo.sync.InternetSyncClient
import com.leandromeda.rumo.sync.MergeStats
import com.leandromeda.rumo.sync.SyncCrypto
import com.leandromeda.rumo.sync.SyncReceiptItemDto
import com.leandromeda.rumo.sync.SyncTripPayload
import com.leandromeda.rumo.sync.TripSyncEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.util.UUID

class TripRepository(
    private val appContext: Context,
    private val dao: RumoDao,
    private val preferencesStore: PreferencesStore,
    private val internetSyncClient: InternetSyncClient,
    val bluetoothSyncManager: BluetoothSyncManager
) {
    fun observeTripOverviews(): Flow<List<TripOverview>> =
        combine(
            dao.observeTrips(),
            dao.observeAllParticipants(),
            dao.observeAllExpenses()
        ) { trips, participants, expenses ->
            val participantsByTrip = participants.filterNot { it.deleted }.groupBy { it.tripId }
            val expensesByTrip = expenses.filterNot { it.deleted }.groupBy { it.tripId }

            trips.map { tripEntity ->
                val tripExpenses = expensesByTrip[tripEntity.id].orEmpty()
                val shared = tripExpenses.filter { it.visibility == ExpenseVisibility.SHARED.name }
                val priv = tripExpenses.filter { it.visibility == ExpenseVisibility.PRIVATE.name }
                TripOverview(
                    trip = tripEntity.toDomain(),
                    participantCount = participantsByTrip[tripEntity.id]?.size ?: 0,
                    sharedExpenseCount = shared.size,
                    privateExpenseCount = priv.size,
                    sharedTotalCents = shared.sumOf { it.amountCents },
                    privateTotalCents = priv.sumOf { it.amountCents },
                    firstExpenseAt = tripExpenses.minOfOrNull { it.spentAt },
                    lastExpenseAt = tripExpenses.maxOfOrNull { it.spentAt }
                )
            }
        }

    fun observeTrip(tripId: String): Flow<Trip?> =
        dao.observeTrip(tripId).map { it?.toDomain() }

    fun observeParticipants(tripId: String): Flow<List<Participant>> =
        dao.observeParticipants(tripId).map { list ->
            list.map { it.toDomain() }.filterNot { it.deleted }
        }

    fun observeExpenses(tripId: String): Flow<List<Expense>> =
        dao.observeExpensesWithSplits(tripId).map { list ->
            list.map { it.toDomain() }.filterNot { it.deleted }
        }

    fun observeSettlements(tripId: String): Flow<List<SettlementRecord>> =
        dao.observeSettlements(tripId).map { list ->
            list.map { it.toDomain() }.filterNot { it.deleted }
        }

    suspend fun createTrip(
        name: String,
        destination: String,
        currencyCode: String,
        friendNames: List<String>
    ): Trip {
        val now = System.currentTimeMillis()
        val tripId = UUID.randomUUID().toString()
        val syncCode = SyncCrypto.generateSyncCode()
        val creatorPhotoSync = preferencesStore.state.value.syncReceiptImages
        val localDeviceId = preferencesStore.state.value.deviceId

        val trip = TripEntity(
            id = tripId,
            name = name.trim(),
            destination = destination.trim(),
            currencyCode = currencyCode.ifBlank { "BRL" },
            syncCode = syncCode,
            createdAt = now,
            updatedAt = now,
            isCreatorDevice = true,
            creatorDeviceId = localDeviceId,
            tripDetailsUpdatedAt = now,
            syncReceiptImages = creatorPhotoSync,
            syncReceiptImagesUpdatedAt = now
        )
        dao.upsertTrip(trip)

        val selfName = preferencesStore.state.value.userDisplayName.ifBlank { "Eu" }
        val selfPixKey = preferencesStore.state.value.userPixKey
        val participants = buildList {
            add(
                ParticipantEntity(
                    id = UUID.randomUUID().toString(),
                    tripId = tripId,
                    name = selfName,
                    colorIndex = 0,
                    isCurrentUser = true,
                    updatedAt = now,
                    pixKey = selfPixKey
                )
            )
            friendNames
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.equals(selfName, ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .forEachIndexed { idx, friendName ->
                    add(
                        ParticipantEntity(
                            id = UUID.randomUUID().toString(),
                            tripId = tripId,
                            name = friendName,
                            colorIndex = (idx + 1) % 8,
                            isCurrentUser = false,
                            updatedAt = now
                        )
                    )
                }
        }
        dao.upsertParticipants(participants)
        return trip.toDomain()
    }

    suspend fun updateTripDetails(
        tripId: String,
        name: String,
        destination: String,
        currencyCode: String
    ): Boolean {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return false
        val existing = dao.getTripById(tripId)?.toDomain() ?: return false
        val localDeviceId = preferencesStore.state.value.deviceId
        if (!com.leandromeda.rumo.domain.model.ExpensePermissions.canEditTripDetails(existing, localDeviceId)) {
            return false
        }
        val now = System.currentTimeMillis()
        dao.updateTripDetails(
            tripId = tripId,
            name = cleanName,
            destination = destination.trim(),
            currencyCode = currencyCode.ifBlank { existing.currencyCode },
            updatedAt = now
        )
        return true
    }

    suspend fun updateTripRoute(
        tripId: String,
        route: com.leandromeda.rumo.domain.model.TripRoute
    ): Boolean {
        dao.getTripById(tripId) ?: return false
        val now = System.currentTimeMillis()
        dao.updateTripRoute(
            tripId = tripId,
            routeJson = TripSyncEngine.encodeRoute(route),
            updatedAt = now
        )
        return true
    }

    suspend fun deleteTrip(tripId: String) {
        dao.deleteTripById(tripId)
    }

    suspend fun addParticipant(tripId: String, name: String): Participant {
        val existing = dao.getParticipantsForTrip(tripId)
        val now = System.currentTimeMillis()
        val entity = ParticipantEntity(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            name = name.trim(),
            colorIndex = existing.size % 8,
            isCurrentUser = existing.none { !it.deleted && it.isCurrentUser },
            updatedAt = now
        )
        dao.upsertParticipant(entity)
        touchTrip(tripId, now)
        return entity.toDomain()
    }

    suspend fun removeParticipant(tripId: String, participantId: String) {
        val existing = dao.getParticipantsForTrip(tripId).firstOrNull { it.id == participantId } ?: return
        val now = System.currentTimeMillis()
        dao.upsertParticipant(existing.copy(deleted = true, updatedAt = now))
        touchTrip(tripId, now)
    }

    suspend fun setCurrentUser(tripId: String, participantId: String) {
        dao.setCurrentUserForTrip(tripId, participantId)
        val selfPixKey = preferencesStore.state.value.userPixKey
        if (selfPixKey.isNotBlank()) {
            val target = dao.getParticipantsForTrip(tripId).firstOrNull { it.id == participantId }
            if (target != null && target.pixKey.isBlank()) {
                val now = System.currentTimeMillis()
                dao.updateParticipantPixKey(participantId, selfPixKey, now)
                touchTrip(tripId, now)
            }
        }
    }

    suspend fun updateCurrentUserPixKey(pixKey: String): List<String> {
        val clean = pixKey.trim()
        val now = System.currentTimeMillis()
        val tripIds = dao.getTripIdsWithCurrentUser()
        dao.updateCurrentUserPixKeyAcrossTrips(clean, now)
        tripIds.forEach { tripId -> touchTrip(tripId, now) }
        return tripIds
    }

    suspend fun renameDefaultSelfParticipants(newName: String) {
        val clean = newName.trim()
        if (clean.isNotBlank() && clean != "Eu") {
            dao.renameDefaultSelfParticipants(clean, System.currentTimeMillis())
        }
    }

    suspend fun ensureAtLeastOneParticipant(tripId: String): Participant? {
        dao.getTripById(tripId) ?: return null
        val active = dao.getParticipantsForTrip(tripId).filterNot { it.deleted }
        if (active.isNotEmpty()) return active.firstOrNull { it.isCurrentUser }?.toDomain() ?: active.first().toDomain()

        val now = System.currentTimeMillis()
        val selfName = preferencesStore.state.value.userDisplayName.ifBlank { "Eu" }
        val selfPixKey = preferencesStore.state.value.userPixKey
        val entity = ParticipantEntity(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            name = selfName,
            colorIndex = 0,
            isCurrentUser = true,
            updatedAt = now,
            pixKey = selfPixKey
        )
        dao.upsertParticipant(entity)
        return entity.toDomain()
    }

    suspend fun saveExpense(
        tripId: String,
        expenseId: String?,
        title: String,
        amountCents: Long,
        category: ExpenseCategory,
        visibility: ExpenseVisibility,
        paidByParticipantId: String,
        splitParticipantIds: List<String>,
        notes: String,
        spentAt: Long,
        receiptImagePath: String? = null,
        receiptUrl: String? = null,
        receiptItems: List<ReceiptItem> = emptyList(),
        fuelLog: FuelExpenseLog? = null
    ): Expense {
        val now = System.currentTimeMillis()
        val localDeviceId = preferencesStore.state.value.deviceId
        val trip = dao.getTripById(tripId)?.toDomain()
        val existingExpense = expenseId?.let { idToFind ->
            dao.getExpensesWithSplitsForTrip(tripId)
                .firstOrNull { it.expense.id == idToFind }
                ?.toDomain()
        }
        if (existingExpense != null && trip != null && !com.leandromeda.rumo.domain.model.ExpensePermissions.canEditOrDelete(existingExpense, trip, localDeviceId)) {
            return existingExpense
        }

        val id = expenseId ?: UUID.randomUUID().toString()
        val effectivePayerId = paidByParticipantId.ifBlank {
            ensureAtLeastOneParticipant(tripId)?.id.orEmpty()
        }
        val finalSplitIds = if (visibility == ExpenseVisibility.SHARED) {
            splitParticipantIds.distinct().ifEmpty {
                if (com.leandromeda.rumo.domain.model.ExpensePayer.isPaidByAllEqually(effectivePayerId)) {
                    dao.getParticipantsForTrip(tripId).filterNot { it.deleted }.map { it.id }
                } else {
                    listOfNotNull(effectivePayerId.takeIf { it.isNotBlank() })
                }
            }
        } else {
            emptyList()
        }
        val cleanReceiptUrl = receiptUrl?.trim()?.takeIf { it.isNotBlank() }
        val authorDeviceId = existingExpense?.createdByDeviceId?.ifBlank { localDeviceId } ?: localDeviceId

        val entity = ExpenseEntity(
            id = id,
            tripId = tripId,
            title = title.trim(),
            amountCents = amountCents,
            category = category.name,
            visibility = visibility.name,
            paidByParticipantId = effectivePayerId,
            notes = notes.trim(),
            spentAt = spentAt,
            updatedAt = now,
            deleted = false,
            receiptImagePath = receiptImagePath,
            receiptUrl = cleanReceiptUrl,
            receiptItemsJson = encodeReceiptItems(receiptItems),
            fuelLogJson = TripSyncEngine.encodeFuelLog(fuelLog),
            createdByDeviceId = authorDeviceId,
            lastModifiedByDeviceId = localDeviceId
        )
        dao.saveExpenseWithSplits(entity, finalSplitIds)
        if (visibility == ExpenseVisibility.SHARED) {
            touchTrip(tripId, now)
        }
        return Expense(
            id = id,
            tripId = tripId,
            title = entity.title,
            amountCents = amountCents,
            category = category,
            visibility = visibility,
            paidByParticipantId = effectivePayerId,
            splitParticipantIds = finalSplitIds,
            notes = entity.notes,
            receiptImagePath = receiptImagePath,
            receiptUrl = cleanReceiptUrl,
            receiptItems = receiptItems,
            fuelLog = fuelLog,
            createdByDeviceId = authorDeviceId,
            lastModifiedByDeviceId = localDeviceId,
            spentAt = spentAt,
            updatedAt = now
        )
    }

    suspend fun deleteExpense(tripId: String, expenseId: String) {
        val existing = dao.getExpensesWithSplitsForTrip(tripId)
            .firstOrNull { it.expense.id == expenseId } ?: return
        val localDeviceId = preferencesStore.state.value.deviceId
        val trip = dao.getTripById(tripId)?.toDomain()
        if (trip != null && !com.leandromeda.rumo.domain.model.ExpensePermissions.canEditOrDelete(existing.toDomain(), trip, localDeviceId)) {
            return
        }
        val now = System.currentTimeMillis()
        dao.upsertExpense(
            existing.expense.copy(
                deleted = true,
                updatedAt = now,
                lastModifiedByDeviceId = localDeviceId
            )
        )
        if (existing.expense.visibility == ExpenseVisibility.SHARED.name) {
            touchTrip(tripId, now)
        }
    }

    suspend fun recordSettlement(
        tripId: String,
        fromParticipantId: String,
        toParticipantId: String,
        amountCents: Long,
        note: String = "PIX"
    ): SettlementRecord? {
        if (amountCents <= 0L || fromParticipantId.isBlank() || toParticipantId.isBlank() ||
            fromParticipantId == toParticipantId
        ) {
            return null
        }
        val now = System.currentTimeMillis()
        val localDeviceId = preferencesStore.state.value.deviceId
        val entity = SettlementEntity(
            id = UUID.randomUUID().toString(),
            tripId = tripId,
            fromParticipantId = fromParticipantId,
            toParticipantId = toParticipantId,
            amountCents = amountCents,
            note = note.trim().ifBlank { "PIX" },
            createdByDeviceId = localDeviceId,
            settledAt = now,
            updatedAt = now,
            deleted = false
        )
        dao.upsertSettlement(entity)
        touchTrip(tripId, now)
        return entity.toDomain()
    }

    suspend fun recordFullSettlement(
        tripId: String,
        transfers: List<SettlementTransfer>,
        note: String = "Acerto total"
    ): List<SettlementRecord> {
        val valid = transfers.filter {
            it.amountCents > 0L && it.from.id != it.to.id
        }
        if (valid.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val localDeviceId = preferencesStore.state.value.deviceId
        val cleanNote = note.trim().ifBlank { "Acerto total" }
        val entities = valid.mapIndexed { idx, transfer ->
            SettlementEntity(
                id = UUID.randomUUID().toString(),
                tripId = tripId,
                fromParticipantId = transfer.from.id,
                toParticipantId = transfer.to.id,
                amountCents = transfer.amountCents,
                note = cleanNote,
                createdByDeviceId = localDeviceId,
                settledAt = now + idx,
                updatedAt = now + idx,
                deleted = false
            )
        }
        dao.upsertSettlements(entities)
        touchTrip(tripId, now + entities.size)
        return entities.map { it.toDomain() }
    }

    suspend fun deleteSettlement(tripId: String, settlementId: String): Boolean {
        val existing = dao.getSettlementsForTrip(tripId).firstOrNull { it.id == settlementId } ?: return false
        val localDeviceId = preferencesStore.state.value.deviceId
        val trip = dao.getTripById(tripId)?.toDomain()
        if (trip != null && !com.leandromeda.rumo.domain.model.ExpensePermissions.canDeleteSettlement(
                existing.toDomain(),
                trip,
                localDeviceId
            )
        ) {
            return false
        }
        val now = System.currentTimeMillis()
        dao.upsertSettlement(existing.copy(deleted = true, updatedAt = now))
        touchTrip(tripId, now)
        return true
    }

    /**
     * Joins an existing shared trip over Internet using its Room Sync Code.
     * Pulls encrypted snapshots, merges them locally, and returns the synced [Trip].
     */
    suspend fun joinTripByInternetCode(rawSyncCode: String): Result<Trip> {
        val code = SyncCrypto.normalizeSyncCode(rawSyncCode)
        if (code.length < 6) {
            return Result.failure(IllegalArgumentException("Código de viagem inválido."))
        }

        val relayUrl = preferencesStore.state.value.relayServerUrl
        val pullResult = internetSyncClient.pullPayloads(relayUrl, code)
        val payloads = pullResult.getOrElse { return Result.failure(it) }
        if (payloads.isEmpty()) {
            return Result.failure(
                IllegalStateException(
                    "Nenhuma viagem encontrada para esse código ainda. Peça para um amigo tocar em \"Sincronizar via Internet\" primeiro."
                )
            )
        }

        var tripId: String? = null
        for (payload in payloads) {
            tripId = applyIncomingPayload(payload, SyncTransport.INTERNET).first
        }

        val joined = tripId?.let { dao.getTripById(it)?.toDomain() }
            ?: return Result.failure(IllegalStateException("Não foi possível carregar os dados da viagem."))

        // If current user name isn't in the trip yet, keep clean state — user can pick or add themselves
        return Result.success(joined)
    }

    /**
     * Full two-way Internet E2EE sync: pulls any updates from friends, merges CRDT state locally,
     * and pushes the updated shared snapshot back to the encrypted relay.
     */
    suspend fun syncTripOverInternet(tripId: String): Result<MergeStats> {
        val tripEntity = dao.getTripById(tripId)
            ?: return Result.failure(IllegalStateException("Viagem não encontrada."))
        val relayUrl = preferencesStore.state.value.relayServerUrl

        // 1. Pull remote encrypted snapshots (if any)
        val pulled = internetSyncClient.pullPayloads(relayUrl, tripEntity.syncCode)
            .getOrElse { return Result.failure(it) }

        var addedExp = 0
        var updatedExp = 0
        var addedPart = 0
        var addedSettl = 0
        var metaUpdated = false

        for (payload in pulled) {
            if (payload.tripId == tripId || SyncCrypto.normalizeSyncCode(payload.syncCode) == SyncCrypto.normalizeSyncCode(tripEntity.syncCode)) {
                val (_, stats) = applyIncomingPayload(payload, SyncTransport.INTERNET)
                addedExp += stats.addedExpenses
                updatedExp += stats.updatedExpenses
                addedPart += stats.addedParticipants
                addedSettl += stats.addedSettlements
                metaUpdated = metaUpdated || stats.tripMetadataUpdated
            }
        }

        // 2. Push latest merged shared-only snapshot back to relay
        val outgoing = buildOutgoingPayloadForTrip(tripId)
            ?: return Result.failure(IllegalStateException("Falha ao montar pacote da viagem."))
        internetSyncClient.pushPayload(relayUrl, outgoing.syncCode, outgoing)
            .getOrElse { return Result.failure(it) }

        val now = System.currentTimeMillis()
        dao.updateTripSyncMeta(tripId, now, SyncTransport.INTERNET.name)

        return Result.success(
            MergeStats(
                addedExpenses = addedExp,
                updatedExpenses = updatedExp,
                addedParticipants = addedPart,
                tripMetadataUpdated = metaUpdated,
                addedSettlements = addedSettl
            )
        )
    }

    /**
     * Hosts a Bluetooth RFCOMM session. When a friend connects, merges their shared trip
     * and immediately sends back the combined merged state.
     */
    suspend fun hostBluetoothSync(): Result<Pair<String, MergeStats>> {
        var mergedTripId = ""
        var mergeStats = MergeStats(0, 0, 0, false)

        val result = bluetoothSyncManager.hostSingleSyncSession { incomingPayload ->
            val (tId, stats) = applyIncomingPayload(incomingPayload, SyncTransport.BLUETOOTH)
            mergedTripId = tId
            mergeStats = stats
            buildOutgoingPayloadForTrip(tId) ?: incomingPayload
        }

        return result.map { mergedTripId to mergeStats }
    }

    /**
     * Connects over Bluetooth RFCOMM to a friend's phone hosting Rumo,
     * sends this trip's shared data, and merges the friend's reply.
     */
    suspend fun connectAndSyncBluetooth(
        tripId: String,
        deviceAddress: String
    ): Result<MergeStats> {
        val outgoing = buildOutgoingPayloadForTrip(tripId)
            ?: return Result.failure(IllegalStateException("Viagem não encontrada."))

        val replyResult = bluetoothSyncManager.connectAndSync(deviceAddress, outgoing)
        val replyPayload = replyResult.getOrElse { return Result.failure(it) }

        val (_, stats) = applyIncomingPayload(replyPayload, SyncTransport.BLUETOOTH)
        return Result.success(stats)
    }

    /**
     * Updates receipt photo sync policy ONLY on trips created by this device (creator authority).
     * Trips created by friends keep the creator's setting untouched.
     */
    suspend fun updateCreatorReceiptPhotoSync(enabled: Boolean): List<String> {
        val now = System.currentTimeMillis()
        dao.updateCreatorTripsReceiptSync(enabled = enabled, updatedAt = now)
        return dao.getCreatorTripIds()
    }

    private suspend fun buildOutgoingPayloadForTrip(tripId: String): SyncTripPayload? =
        withContext(Dispatchers.IO) {
            val trip = dao.getTripById(tripId)?.toDomain() ?: return@withContext null
            val participants = dao.getParticipantsForTrip(tripId).map { it.toDomain() }
            val expenses = dao.getExpensesWithSplitsForTrip(tripId).map { it.toDomain() }
            val settlements = dao.getSettlementsForTrip(tripId).map { it.toDomain() }
            TripSyncEngine.buildOutgoingPayload(
                trip = trip,
                participants = participants,
                expenses = expenses,
                receiptPhotoEncoder = { path -> ReceiptOcrManager.encodeReceiptForSync(path) },
                localDeviceId = preferencesStore.state.value.deviceId,
                settlements = settlements
            )
        }

    private suspend fun applyIncomingPayload(
        payload: SyncTripPayload,
        transport: SyncTransport
    ): Pair<String, MergeStats> = withContext(Dispatchers.IO) {
        val localTrip = (dao.getTripById(payload.tripId) ?: dao.getTripBySyncCode(payload.syncCode))
            ?.toDomain()
        val targetTripId = localTrip?.id ?: payload.tripId
        val normalizedIncoming = if (payload.tripId == targetTripId) payload else payload.copy(tripId = targetTripId)

        val localParticipants = dao.getParticipantsForTrip(targetTripId).map { it.toDomain() }
        val localExpenses = dao.getExpensesWithSplitsForTrip(targetTripId).map { it.toDomain() }
        val localSettlements = dao.getSettlementsForTrip(targetTripId).map { it.toDomain() }

        val outcome = TripSyncEngine.merge(
            localTrip = localTrip,
            localParticipants = localParticipants,
            localExpenses = localExpenses,
            incoming = normalizedIncoming,
            preferredUserName = preferencesStore.state.value.userDisplayName,
            receiptPhotoSaver = { expenseId, base64 ->
                ReceiptOcrManager.saveSyncedReceiptBase64(appContext, expenseId, base64)
            },
            localDeviceId = preferencesStore.state.value.deviceId,
            localSettlements = localSettlements,
            preferredUserPixKey = preferencesStore.state.value.userPixKey
        )

        val now = System.currentTimeMillis()
        dao.upsertTrip(
            TripEntity(
                id = outcome.mergedTrip.id,
                name = outcome.mergedTrip.name,
                destination = outcome.mergedTrip.destination,
                currencyCode = outcome.mergedTrip.currencyCode,
                syncCode = outcome.mergedTrip.syncCode,
                createdAt = outcome.mergedTrip.createdAt,
                updatedAt = outcome.mergedTrip.updatedAt,
                lastSyncedAt = now,
                lastSyncTransport = transport.name,
                isCreatorDevice = outcome.mergedTrip.isCreatorDevice,
                creatorDeviceId = outcome.mergedTrip.creatorDeviceId,
                tripDetailsUpdatedAt = outcome.mergedTrip.tripDetailsUpdatedAt,
                syncReceiptImages = outcome.mergedTrip.syncReceiptImages,
                syncReceiptImagesUpdatedAt = outcome.mergedTrip.syncReceiptImagesUpdatedAt,
                routeJson = TripSyncEngine.encodeRoute(outcome.mergedTrip.route),
                routeUpdatedAt = outcome.mergedTrip.routeUpdatedAt
            )
        )

        dao.upsertParticipants(
            outcome.mergedParticipants.map { p ->
                ParticipantEntity(
                    id = p.id,
                    tripId = outcome.mergedTrip.id,
                    name = p.name,
                    colorIndex = p.colorIndex,
                    isCurrentUser = p.isCurrentUser,
                    updatedAt = p.updatedAt,
                    deleted = p.deleted,
                    pixKey = p.pixKey
                )
            }
        )

        for (expense in outcome.mergedSharedExpenses) {
            dao.saveExpenseWithSplits(
                ExpenseEntity(
                    id = expense.id,
                    tripId = outcome.mergedTrip.id,
                    title = expense.title,
                    amountCents = expense.amountCents,
                    category = expense.category.name,
                    visibility = ExpenseVisibility.SHARED.name,
                    paidByParticipantId = expense.paidByParticipantId,
                    notes = expense.notes,
                    spentAt = expense.spentAt,
                    updatedAt = expense.updatedAt,
                    deleted = expense.deleted,
                    receiptImagePath = expense.receiptImagePath,
                    receiptUrl = expense.receiptUrl,
                    receiptItemsJson = encodeReceiptItems(expense.receiptItems),
                    fuelLogJson = TripSyncEngine.encodeFuelLog(expense.fuelLog),
                    createdByDeviceId = expense.createdByDeviceId,
                    lastModifiedByDeviceId = expense.lastModifiedByDeviceId
                ),
                expense.splitParticipantIds
            )
        }

        if (outcome.mergedSettlements.isNotEmpty()) {
            dao.upsertSettlements(
                outcome.mergedSettlements.map { s ->
                    SettlementEntity(
                        id = s.id,
                        tripId = outcome.mergedTrip.id,
                        fromParticipantId = s.fromParticipantId,
                        toParticipantId = s.toParticipantId,
                        amountCents = s.amountCents,
                        note = s.note,
                        createdByDeviceId = s.createdByDeviceId,
                        settledAt = s.settledAt,
                        updatedAt = s.updatedAt,
                        deleted = s.deleted
                    )
                }
            )
        }

        outcome.mergedTrip.id to outcome.stats
    }

    private suspend fun touchTrip(tripId: String, now: Long) {
        dao.updateTripUpdatedAt(tripId, now)
    }

    private fun encodeReceiptItems(items: List<ReceiptItem>): String {
        if (items.isEmpty()) return "[]"
        val dtos = items.map { SyncReceiptItemDto(it.id, it.name, it.amountCents, it.discountCents) }
        return TripSyncEngine.json.encodeToString(dtos)
    }

    private fun decodeReceiptItems(rawJson: String): List<ReceiptItem> {
        if (rawJson.isBlank() || rawJson == "[]") return emptyList()
        return runCatching {
            TripSyncEngine.json.decodeFromString<List<SyncReceiptItemDto>>(rawJson).map {
                ReceiptItem(id = it.id, name = it.name, amountCents = it.amountCents, discountCents = it.discountCents)
            }
        }.getOrDefault(emptyList())
    }

    private fun TripEntity.toDomain() = Trip(
        id = id,
        name = name,
        destination = destination,
        currencyCode = currencyCode,
        syncCode = syncCode,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lastSyncedAt = lastSyncedAt,
        lastSyncTransport = lastSyncTransport?.let { runCatching { SyncTransport.valueOf(it) }.getOrNull() },
        isCreatorDevice = isCreatorDevice,
        creatorDeviceId = creatorDeviceId,
        tripDetailsUpdatedAt = tripDetailsUpdatedAt,
        syncReceiptImages = syncReceiptImages,
        syncReceiptImagesUpdatedAt = syncReceiptImagesUpdatedAt,
        route = TripSyncEngine.decodeRoute(routeJson),
        routeUpdatedAt = routeUpdatedAt
    )

    private fun ParticipantEntity.toDomain() = Participant(
        id = id,
        tripId = tripId,
        name = name,
        colorIndex = colorIndex,
        isCurrentUser = isCurrentUser,
        updatedAt = updatedAt,
        deleted = deleted,
        pixKey = pixKey
    )

    private fun ExpenseWithSplits.toDomain() = Expense(
        id = expense.id,
        tripId = expense.tripId,
        title = expense.title,
        amountCents = expense.amountCents,
        category = ExpenseCategory.fromNameOrDefault(expense.category),
        visibility = runCatching { ExpenseVisibility.valueOf(expense.visibility) }
            .getOrDefault(ExpenseVisibility.SHARED),
        paidByParticipantId = expense.paidByParticipantId,
        splitParticipantIds = splits.map { it.participantId },
        notes = expense.notes,
        receiptImagePath = expense.receiptImagePath,
        receiptUrl = expense.receiptUrl,
        receiptItems = decodeReceiptItems(expense.receiptItemsJson),
        fuelLog = TripSyncEngine.decodeFuelLog(expense.fuelLogJson),
        createdByDeviceId = expense.createdByDeviceId,
        lastModifiedByDeviceId = expense.lastModifiedByDeviceId,
        spentAt = expense.spentAt,
        updatedAt = expense.updatedAt,
        deleted = expense.deleted
    )

    private fun SettlementEntity.toDomain() = SettlementRecord(
        id = id,
        tripId = tripId,
        fromParticipantId = fromParticipantId,
        toParticipantId = toParticipantId,
        amountCents = amountCents,
        note = note,
        createdByDeviceId = createdByDeviceId,
        settledAt = settledAt,
        updatedAt = updatedAt,
        deleted = deleted
    )
}
