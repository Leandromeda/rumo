package com.leandromeda.rumo.sync

import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.FuelExpenseLog
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.ReceiptItem
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.domain.model.TripRoute
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class MergeOutcome(
    val mergedTrip: Trip,
    val mergedParticipants: List<Participant>,
    val mergedSharedExpenses: List<Expense>,
    val mergedSettlements: List<SettlementRecord> = emptyList(),
    val stats: MergeStats
)

/**
 * Conflict-free LWW (Last-Write-Wins) CRDT sync engine for Rumo trips.
 *
 * Security & privacy invariants:
 * - [buildOutgoingPayload] STRICTLY excludes [ExpenseVisibility.PRIVATE] expenses.
 * - Receipt photos are ONLY included when [Trip.syncReceiptImages] (governed by the trip creator)
 *   is true and ONLY for active SHARED expenses.
 * - [merge] never overwrites local PRIVATE expenses and preserves local `isCurrentUser`
 *   and `isCreatorDevice` flags.
 */
object TripSyncEngine {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeRoute(route: TripRoute): String =
        if (!route.hasAnyPoint) "" else json.encodeToString(route)

    fun decodeRoute(rawJson: String): TripRoute =
        if (rawJson.isBlank()) {
            TripRoute()
        } else {
            runCatching { json.decodeFromString<TripRoute>(rawJson) }.getOrDefault(TripRoute())
        }

    fun encodeFuelLog(log: FuelExpenseLog?): String =
        if (log == null) "" else json.encodeToString(log)

    fun decodeFuelLog(rawJson: String): FuelExpenseLog? =
        if (rawJson.isBlank()) {
            null
        } else {
            runCatching { json.decodeFromString<FuelExpenseLog>(rawJson) }.getOrNull()
        }

    fun buildOutgoingPayload(
        trip: Trip,
        participants: List<Participant>,
        expenses: List<Expense>,
        receiptPhotoEncoder: (String) -> String? = { null },
        localDeviceId: String = "",
        settlements: List<SettlementRecord> = emptyList()
    ): SyncTripPayload {
        val sharedOnly = expenses.filter { it.visibility == ExpenseVisibility.SHARED }
        val effectiveCreatorId = trip.creatorDeviceId.ifBlank {
            if (trip.isCreatorDevice) localDeviceId else ""
        }
        return SyncTripPayload(
            protocolVersion = 1,
            tripId = trip.id,
            syncCode = SyncCrypto.normalizeSyncCode(trip.syncCode),
            name = trip.name,
            destination = trip.destination,
            currencyCode = trip.currencyCode,
            createdAt = trip.createdAt,
            updatedAt = trip.updatedAt,
            syncReceiptImages = trip.syncReceiptImages,
            syncReceiptImagesUpdatedAt = trip.syncReceiptImagesUpdatedAt,
            creatorDeviceId = effectiveCreatorId,
            tripDetailsUpdatedAt = trip.tripDetailsUpdatedAt,
            routeJson = encodeRoute(trip.route),
            routeUpdatedAt = trip.routeUpdatedAt,
            participants = participants.map { p ->
                SyncParticipantDto(
                    id = p.id,
                    name = p.name,
                    colorIndex = p.colorIndex,
                    updatedAt = p.updatedAt,
                    deleted = p.deleted,
                    pixKey = p.pixKey
                )
            },
            sharedExpenses = sharedOnly.map { e ->
                val encodedPhoto = if (trip.syncReceiptImages && !e.deleted && !e.receiptImagePath.isNullOrBlank()) {
                    receiptPhotoEncoder(e.receiptImagePath)
                } else {
                    null
                }
                SyncExpenseDto(
                    id = e.id,
                    title = e.title,
                    amountCents = e.amountCents,
                    category = e.category.name,
                    paidByParticipantId = e.paidByParticipantId,
                    splitParticipantIds = e.splitParticipantIds,
                    notes = e.notes,
                    receiptItems = e.receiptItems.map { item ->
                        SyncReceiptItemDto(
                            id = item.id,
                            name = item.name,
                            amountCents = item.amountCents,
                            discountCents = item.discountCents
                        )
                    },
                    receiptUrl = e.receiptUrl,
                    receiptImageBase64 = encodedPhoto,
                    fuelLogJson = encodeFuelLog(e.fuelLog),
                    createdByDeviceId = e.createdByDeviceId,
                    lastModifiedByDeviceId = e.lastModifiedByDeviceId,
                    spentAt = e.spentAt,
                    updatedAt = e.updatedAt,
                    deleted = e.deleted
                )
            },
            settlements = settlements.map { s ->
                SyncSettlementDto(
                    id = s.id,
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

    fun encodePayload(payload: SyncTripPayload): String = json.encodeToString(payload)

    fun decodePayload(rawJson: String): SyncTripPayload? =
        runCatching { json.decodeFromString<SyncTripPayload>(rawJson) }.getOrNull()

    fun merge(
        localTrip: Trip?,
        localParticipants: List<Participant>,
        localExpenses: List<Expense>,
        incoming: SyncTripPayload,
        preferredUserName: String,
        receiptPhotoSaver: (expenseId: String, base64: String) -> String? = { _, _ -> null },
        localDeviceId: String = "",
        localSettlements: List<SettlementRecord> = emptyList(),
        preferredUserPixKey: String = ""
    ): MergeOutcome {
        val photoPolicyUpdated = localTrip == null ||
            incoming.syncReceiptImagesUpdatedAt > localTrip.syncReceiptImagesUpdatedAt

        val effectiveSyncReceiptImages = when {
            localTrip == null -> incoming.syncReceiptImages
            incoming.syncReceiptImagesUpdatedAt > localTrip.syncReceiptImagesUpdatedAt -> incoming.syncReceiptImages
            else -> localTrip.syncReceiptImages
        }
        val effectiveSyncReceiptImagesUpdatedAt = when {
            localTrip == null -> incoming.syncReceiptImagesUpdatedAt
            incoming.syncReceiptImagesUpdatedAt > localTrip.syncReceiptImagesUpdatedAt -> incoming.syncReceiptImagesUpdatedAt
            else -> localTrip.syncReceiptImagesUpdatedAt
        }

        val effectiveCreatorDeviceId = when {
            localTrip != null && localTrip.creatorDeviceId.isNotBlank() -> localTrip.creatorDeviceId
            localTrip != null && localTrip.isCreatorDevice && localDeviceId.isNotBlank() -> localDeviceId
            incoming.creatorDeviceId.isNotBlank() -> incoming.creatorDeviceId
            else -> ""
        }

        val incomingDetailsNewer = localTrip != null && incoming.tripDetailsUpdatedAt > localTrip.tripDetailsUpdatedAt
        val legacyMetadataNewer = localTrip != null &&
            incoming.tripDetailsUpdatedAt == 0L &&
            localTrip.tripDetailsUpdatedAt == 0L &&
            incoming.updatedAt > localTrip.updatedAt

        val incomingRouteNewer = localTrip != null && incoming.routeUpdatedAt > localTrip.routeUpdatedAt
        val effectiveRoute = when {
            localTrip == null -> decodeRoute(incoming.routeJson)
            incomingRouteNewer -> decodeRoute(incoming.routeJson)
            else -> localTrip.route
        }
        val effectiveRouteUpdatedAt = when {
            localTrip == null -> incoming.routeUpdatedAt
            incomingRouteNewer -> incoming.routeUpdatedAt
            else -> localTrip.routeUpdatedAt
        }

        val tripMetadataUpdated = localTrip == null ||
            incomingDetailsNewer ||
            legacyMetadataNewer ||
            incomingRouteNewer ||
            photoPolicyUpdated ||
            (localTrip.creatorDeviceId.isBlank() && effectiveCreatorDeviceId.isNotBlank())

        val mergedTrip = if (localTrip == null) {
            Trip(
                id = incoming.tripId,
                name = incoming.name,
                destination = incoming.destination,
                currencyCode = incoming.currencyCode,
                syncCode = SyncCrypto.normalizeSyncCode(incoming.syncCode),
                createdAt = incoming.createdAt,
                updatedAt = incoming.updatedAt,
                isCreatorDevice = effectiveCreatorDeviceId.isNotBlank() && effectiveCreatorDeviceId == localDeviceId,
                creatorDeviceId = effectiveCreatorDeviceId,
                tripDetailsUpdatedAt = incoming.tripDetailsUpdatedAt,
                syncReceiptImages = effectiveSyncReceiptImages,
                syncReceiptImagesUpdatedAt = effectiveSyncReceiptImagesUpdatedAt,
                route = effectiveRoute,
                routeUpdatedAt = effectiveRouteUpdatedAt
            )
        } else {
            val base = if (incomingDetailsNewer || legacyMetadataNewer) {
                localTrip.copy(
                    name = incoming.name,
                    destination = incoming.destination,
                    currencyCode = incoming.currencyCode,
                    tripDetailsUpdatedAt = maxOf(localTrip.tripDetailsUpdatedAt, incoming.tripDetailsUpdatedAt),
                    updatedAt = maxOf(localTrip.updatedAt, incoming.updatedAt)
                )
            } else {
                localTrip.copy(
                    updatedAt = maxOf(localTrip.updatedAt, incoming.updatedAt)
                )
            }
            base.copy(
                creatorDeviceId = effectiveCreatorDeviceId,
                syncReceiptImages = effectiveSyncReceiptImages,
                syncReceiptImagesUpdatedAt = effectiveSyncReceiptImagesUpdatedAt,
                route = effectiveRoute,
                routeUpdatedAt = effectiveRouteUpdatedAt
            )
        }

        val localParticipantMap = localParticipants.associateBy { it.id }
        val mergedParticipantMap = localParticipantMap.toMutableMap()
        var addedParticipants = 0

        for (remote in incoming.participants) {
            val existing = mergedParticipantMap[remote.id]
            if (existing == null) {
                addedParticipants++
                mergedParticipantMap[remote.id] = Participant(
                    id = remote.id,
                    tripId = mergedTrip.id,
                    name = remote.name,
                    colorIndex = remote.colorIndex,
                    isCurrentUser = false,
                    updatedAt = remote.updatedAt,
                    deleted = remote.deleted,
                    pixKey = remote.pixKey
                )
            } else if (remote.updatedAt > existing.updatedAt) {
                mergedParticipantMap[remote.id] = existing.copy(
                    name = remote.name,
                    colorIndex = remote.colorIndex,
                    updatedAt = remote.updatedAt,
                    deleted = remote.deleted,
                    pixKey = remote.pixKey
                )
            }
        }

        // Ensure local device always has one active participant selected as "Você"
        val mergedParticipantsList = mergedParticipantMap.values.toMutableList()
        val hasCurrentUser = mergedParticipantsList.any { it.isCurrentUser && !it.deleted }
        if (!hasCurrentUser) {
            val active = mergedParticipantsList.filterNot { it.deleted }
            val matched = active.firstOrNull {
                it.name.equals(preferredUserName.trim(), ignoreCase = true)
            } ?: active.firstOrNull()
            if (matched != null) {
                val idx = mergedParticipantsList.indexOfFirst { it.id == matched.id }
                if (idx >= 0) {
                    mergedParticipantsList[idx] = mergedParticipantsList[idx].copy(isCurrentUser = true)
                }
            }
        }

        // If this device has a preferred PIX key configured and its own participant doesn't have one yet,
        // automatically attach it so friends receive it on the next outgoing sync push.
        val cleanSelfPix = preferredUserPixKey.trim()
        if (cleanSelfPix.isNotBlank()) {
            val selfIdx = mergedParticipantsList.indexOfFirst { it.isCurrentUser && !it.deleted }
            if (selfIdx >= 0 && mergedParticipantsList[selfIdx].pixKey.isBlank()) {
                val self = mergedParticipantsList[selfIdx]
                mergedParticipantsList[selfIdx] = self.copy(
                    pixKey = cleanSelfPix,
                    updatedAt = maxOf(self.updatedAt + 1L, System.currentTimeMillis())
                )
            }
        }

        val localExpenseMap = localExpenses.associateBy { it.id }
        val mergedSharedMap = localExpenses
            .filter { it.visibility == ExpenseVisibility.SHARED }
            .associateBy { it.id }
            .toMutableMap()

        var addedExpenses = 0
        var updatedExpenses = 0

        for (remote in incoming.sharedExpenses) {
            val localAny = localExpenseMap[remote.id]
            // Defensive guard: never allow remote payload to overwrite a local PRIVATE expense
            if (localAny != null && localAny.visibility == ExpenseVisibility.PRIVATE) {
                continue
            }

            if (localAny == null) {
                addedExpenses++
                val savedPhotoPath = if (effectiveSyncReceiptImages && !remote.deleted && !remote.receiptImageBase64.isNullOrBlank()) {
                    receiptPhotoSaver(remote.id, remote.receiptImageBase64)
                } else null
                mergedSharedMap[remote.id] = remote.toDomain(
                    tripId = mergedTrip.id,
                    localReceiptPath = savedPhotoPath,
                    preservedAuthorDeviceId = remote.createdByDeviceId
                )
            } else if (remote.updatedAt > localAny.updatedAt) {
                // Enforce ownership rule: only expense author OR trip creator may edit/delete an existing expense
                val authorId = localAny.createdByDeviceId
                val modifierId = remote.lastModifiedByDeviceId
                val isAuthorizedUpdate = when {
                    authorId.isBlank() || modifierId.isBlank() -> true
                    modifierId == authorId -> true
                    effectiveCreatorDeviceId.isNotBlank() && modifierId == effectiveCreatorDeviceId -> true
                    else -> false
                }
                if (!isAuthorizedUpdate) {
                    continue
                }

                updatedExpenses++
                val savedPhotoPath = if (effectiveSyncReceiptImages && !remote.deleted && !remote.receiptImageBase64.isNullOrBlank()) {
                    receiptPhotoSaver(remote.id, remote.receiptImageBase64) ?: localAny.receiptImagePath
                } else {
                    localAny.receiptImagePath
                }
                mergedSharedMap[remote.id] = remote.toDomain(
                    tripId = mergedTrip.id,
                    localReceiptPath = savedPhotoPath,
                    preservedAuthorDeviceId = localAny.createdByDeviceId.ifBlank { remote.createdByDeviceId }
                )
            } else if (
                effectiveSyncReceiptImages &&
                !localAny.deleted &&
                localAny.receiptImagePath.isNullOrBlank() &&
                !remote.receiptImageBase64.isNullOrBlank()
            ) {
                // Hydrate missing receipt photo if creator enabled photo sync after expense creation
                val savedPhotoPath = receiptPhotoSaver(remote.id, remote.receiptImageBase64)
                if (savedPhotoPath != null) {
                    updatedExpenses++
                    mergedSharedMap[remote.id] = localAny.copy(receiptImagePath = savedPhotoPath)
                }
            }
        }

        val mergedSettlementMap = localSettlements.associateBy { it.id }.toMutableMap()
        var addedSettlements = 0

        for (remote in incoming.settlements) {
            val local = mergedSettlementMap[remote.id]
            if (local == null) {
                addedSettlements++
                mergedSettlementMap[remote.id] = remote.toDomain(mergedTrip.id)
            } else if (remote.updatedAt > local.updatedAt) {
                val isAuthorized = when {
                    local.createdByDeviceId.isBlank() || remote.createdByDeviceId.isBlank() -> true
                    remote.createdByDeviceId == local.createdByDeviceId -> true
                    effectiveCreatorDeviceId.isNotBlank() && remote.createdByDeviceId == effectiveCreatorDeviceId -> true
                    else -> false
                }
                if (isAuthorized) {
                    mergedSettlementMap[remote.id] = remote.toDomain(mergedTrip.id)
                }
            }
        }

        return MergeOutcome(
            mergedTrip = mergedTrip,
            mergedParticipants = mergedParticipantsList,
            mergedSharedExpenses = mergedSharedMap.values.toList(),
            mergedSettlements = mergedSettlementMap.values.toList(),
            stats = MergeStats(
                addedExpenses = addedExpenses,
                updatedExpenses = updatedExpenses,
                addedParticipants = addedParticipants,
                tripMetadataUpdated = tripMetadataUpdated,
                addedSettlements = addedSettlements
            )
        )
    }

    private fun SyncSettlementDto.toDomain(tripId: String): SettlementRecord = SettlementRecord(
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

    private fun SyncExpenseDto.toDomain(
        tripId: String,
        localReceiptPath: String?,
        preservedAuthorDeviceId: String
    ): Expense = Expense(
        id = id,
        tripId = tripId,
        title = title,
        amountCents = amountCents,
        category = ExpenseCategory.fromNameOrDefault(category),
        visibility = ExpenseVisibility.SHARED,
        paidByParticipantId = paidByParticipantId,
        splitParticipantIds = splitParticipantIds,
        notes = notes,
        receiptImagePath = localReceiptPath,
        receiptUrl = receiptUrl,
        receiptItems = receiptItems.map { item ->
            ReceiptItem(
                id = item.id,
                name = item.name,
                amountCents = item.amountCents,
                discountCents = item.discountCents
            )
        },
        fuelLog = decodeFuelLog(fuelLogJson),
        createdByDeviceId = preservedAuthorDeviceId,
        lastModifiedByDeviceId = lastModifiedByDeviceId,
        spentAt = spentAt,
        updatedAt = updatedAt,
        deleted = deleted
    )
}
