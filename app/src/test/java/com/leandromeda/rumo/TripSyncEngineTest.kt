package com.leandromeda.rumo

import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.sync.InternetSyncClient
import com.leandromeda.rumo.sync.SyncCrypto
import com.leandromeda.rumo.sync.TripSyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripSyncEngineTest {

    @Test
    fun outgoingPayload_strictlyExcludesPrivateExpenses() {
        val trip = Trip(
            id = "t1",
            name = "Ubatuba",
            destination = "SP",
            currencyCode = "BRL",
            syncCode = "RUMO-AB12-CD34",
            createdAt = 1L,
            updatedAt = 10L
        )
        val p1 = Participant("p1", "t1", "Eu", 0, true, 1L)
        val shared = Expense(
            id = "e-shared",
            tripId = "t1",
            title = "Gasolina",
            amountCents = 20_000L,
            category = ExpenseCategory.FUEL,
            visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = "p1",
            splitParticipantIds = listOf("p1"),
            spentAt = 5L,
            updatedAt = 5L
        )
        val priv = Expense(
            id = "e-private",
            tripId = "t1",
            title = "Segredo individual",
            amountCents = 9_900L,
            category = ExpenseCategory.SHOPPING,
            visibility = ExpenseVisibility.PRIVATE,
            paidByParticipantId = "p1",
            splitParticipantIds = emptyList(),
            spentAt = 6L,
            updatedAt = 6L
        )

        val payload = TripSyncEngine.buildOutgoingPayload(trip, listOf(p1), listOf(shared, priv))
        assertEquals(1, payload.sharedExpenses.size)
        assertEquals("e-shared", payload.sharedExpenses.first().id)
    }

    @Test
    fun syncCrypto_roundTripsE2eeAndRejectsWrongCode() {
        val code = SyncCrypto.generateSyncCode()
        val plaintext = """{"hello":"viagem","value":12345}"""
        val encrypted = SyncCrypto.encrypt(plaintext, code)

        assertTrue(encrypted.startsWith("v1:"))
        assertEquals(plaintext, SyncCrypto.decrypt(encrypted, code))
        assertNull(SyncCrypto.decrypt(encrypted, "RUMO-XXXX-YYYY"))
    }

    @Test
    fun internetChunking_reassemblesLargeEncryptedStrings() {
        val client = InternetSyncClient()
        val bigPayload = "v1:" + "A".repeat(8_500)
        val frames = client.frameForRelay(bigPayload)
        assertTrue(frames.size >= 3)

        val reassembled = client.reassembleFrames(frames.shuffled())
        assertEquals(1, reassembled.size)
        assertEquals(bigPayload, reassembled.first())
    }

    @Test
    fun crdtMerge_preservesLocalCurrentUserAndAppliesNewerSharedUpdates() {
        val trip = Trip("t1", "Serra", "MG", "BRL", "RUMO-1111-2222", 1L, 10L)
        val localSelf = Participant("p1", "t1", "Leandro", 0, isCurrentUser = true, updatedAt = 1L)
        val friend = Participant("p2", "t1", "Bia", 1, isCurrentUser = false, updatedAt = 1L)

        val localExp = Expense(
            id = "e1", tripId = "t1", title = "Almoço", amountCents = 10_000L,
            category = ExpenseCategory.FOOD, visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = "p1", splitParticipantIds = listOf("p1", "p2"),
            spentAt = 2L, updatedAt = 20L
        )

        val remoteNewer = localExp.copy(title = "Almoço na estrada", amountCents = 12_000L, updatedAt = 50L)
        val remoteAdded = Expense(
            id = "e2", tripId = "t1", title = "Pedágio", amountCents = 4_500L,
            category = ExpenseCategory.TRANSPORT, visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = "p2", splitParticipantIds = listOf("p1", "p2"),
            spentAt = 3L, updatedAt = 60L
        )
        val incoming = TripSyncEngine.buildOutgoingPayload(
            trip = trip.copy(updatedAt = 60L),
            participants = listOf(localSelf.copy(isCurrentUser = false), friend),
            expenses = listOf(remoteNewer, remoteAdded)
        )

        val merged = TripSyncEngine.merge(
            localTrip = trip,
            localParticipants = listOf(localSelf, friend),
            localExpenses = listOf(localExp),
            incoming = incoming,
            preferredUserName = "Leandro"
        )

        val mergedSelf = merged.mergedParticipants.firstOrNull { it.id == "p1" }
        assertNotNull(mergedSelf)
        assertTrue(mergedSelf!!.isCurrentUser)
        assertEquals(2, merged.mergedSharedExpenses.size)
        assertEquals(12_000L, merged.mergedSharedExpenses.first { it.id == "e1" }.amountCents)
        assertEquals(1, merged.stats.addedExpenses)
        assertEquals(1, merged.stats.updatedExpenses)
    }

    @Test
    fun receiptPhotoSync_defaultsOff_andCreatorSettingPrevails() {
        val p1 = Participant("p1", "t1", "Criador", 0, true, 1L)
        val sharedWithPhoto = Expense(
            id = "e1", tripId = "t1", title = "Mercado", amountCents = 15_000L,
            category = ExpenseCategory.GROCERIES, visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = "p1", splitParticipantIds = listOf("p1"),
            receiptImagePath = "/local/receipt1.jpg",
            spentAt = 10L, updatedAt = 10L
        )

        // 1. Default OFF: photo must NOT be included
        val defaultTrip = Trip("t1", "Viagem", "SC", "BRL", "RUMO-1234-5678", 1L, 10L)
        val payloadOff = TripSyncEngine.buildOutgoingPayload(
            trip = defaultTrip,
            participants = listOf(p1),
            expenses = listOf(sharedWithPhoto),
            receiptPhotoEncoder = { "ENCODED_WEBP_BASE64" }
        )
        assertNull(payloadOff.sharedExpenses.first().receiptImageBase64)

        // 2. Creator enables photo sync: photo IS included and friend inherits creator policy
        val creatorEnabledTrip = defaultTrip.copy(
            isCreatorDevice = true,
            syncReceiptImages = true,
            syncReceiptImagesUpdatedAt = 50L
        )
        val payloadOn = TripSyncEngine.buildOutgoingPayload(
            trip = creatorEnabledTrip,
            participants = listOf(p1),
            expenses = listOf(sharedWithPhoto),
            receiptPhotoEncoder = { "ENCODED_WEBP_BASE64" }
        )
        assertEquals("ENCODED_WEBP_BASE64", payloadOn.sharedExpenses.first().receiptImageBase64)

        // Friend joins trip -> isCreatorDevice = false, syncReceiptImages = true, photo saved locally
        val friendJoin = TripSyncEngine.merge(
            localTrip = null,
            localParticipants = emptyList(),
            localExpenses = emptyList(),
            incoming = payloadOn,
            preferredUserName = "Amigo",
            receiptPhotoSaver = { id, _ -> "/friend/synced_$id.webp" }
        )
        assertEquals(false, friendJoin.mergedTrip.isCreatorDevice)
        assertTrue(friendJoin.mergedTrip.syncReceiptImages)
        assertEquals("/friend/synced_e1.webp", friendJoin.mergedSharedExpenses.first().receiptImagePath)

        // 3. Creator later disables photo sync -> propagates to friend
        val creatorDisabledPayload = payloadOn.copy(
            syncReceiptImages = false,
            syncReceiptImagesUpdatedAt = 90L
        )
        val friendUpdated = TripSyncEngine.merge(
            localTrip = friendJoin.mergedTrip,
            localParticipants = friendJoin.mergedParticipants,
            localExpenses = friendJoin.mergedSharedExpenses,
            incoming = creatorDisabledPayload,
            preferredUserName = "Amigo"
        )
        assertEquals(false, friendUpdated.mergedTrip.syncReceiptImages)
    }

    @Test
    fun receiptUrl_syncsForSharedExpensesEvenWhenPhotoSyncIsOff() {
        val sefazUrl = "https://sat.sef.sc.gov.br/nfce/consulta?p=42261212345678000199650010000123451123456789|2|1|1|HASH"
        val p1 = Participant("p1", "t1", "Criador", 0, true, 1L)
        val shared = Expense(
            id = "e1", tripId = "t1", title = "Mercado SC", amountCents = 8_500L,
            category = ExpenseCategory.GROCERIES, visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = "p1", splitParticipantIds = listOf("p1"),
            receiptUrl = sefazUrl,
            spentAt = 10L, updatedAt = 10L
        )
        val trip = Trip("t1", "Floripa", "SC", "BRL", "RUMO-1234-5678", 1L, 10L, syncReceiptImages = false)

        val outgoing = TripSyncEngine.buildOutgoingPayload(trip, listOf(p1), listOf(shared))
        assertEquals(sefazUrl, outgoing.sharedExpenses.first().receiptUrl)

        val wire = TripSyncEngine.encodePayload(outgoing)
        val decoded = TripSyncEngine.decodePayload(wire)!!
        val merged = TripSyncEngine.merge(
            localTrip = null,
            localParticipants = emptyList(),
            localExpenses = emptyList(),
            incoming = decoded,
            preferredUserName = "Amigo"
        )
        assertEquals(sefazUrl, merged.mergedSharedExpenses.first().receiptUrl)
    }

    @Test
    fun expensePermissions_allowsAuthorAndTripCreator_andSyncRejectsUnauthorizedEdits() {
        val creatorId = "dev-creator"
        val authorId = "dev-author"
        val otherPeerId = "dev-other"

        val tripAsCreator = Trip(
            id = "t1", name = "SC", destination = "Floripa", currencyCode = "BRL",
            syncCode = "RUMO-1111-2222", createdAt = 1L, updatedAt = 1L,
            isCreatorDevice = true, creatorDeviceId = creatorId
        )
        val tripAsAuthor = tripAsCreator.copy(isCreatorDevice = false)
        val tripAsOther = tripAsCreator.copy(isCreatorDevice = false)

        val authoredExpense = Expense(
            id = "e1", tripId = "t1", title = "Almoço", amountCents = 10_000L,
            category = ExpenseCategory.FOOD, visibility = ExpenseVisibility.SHARED,
            paidByParticipantId = "p2", splitParticipantIds = listOf("p1", "p2", "p3"),
            createdByDeviceId = authorId, lastModifiedByDeviceId = authorId,
            spentAt = 10L, updatedAt = 10L
        )

        // 1. UI/Repository permission checks
        assertTrue(com.leandromeda.rumo.domain.model.ExpensePermissions.canEditOrDelete(authoredExpense, tripAsAuthor, authorId))
        assertTrue(com.leandromeda.rumo.domain.model.ExpensePermissions.canEditOrDelete(authoredExpense, tripAsCreator, creatorId))
        assertEquals(
            false,
            com.leandromeda.rumo.domain.model.ExpensePermissions.canEditOrDelete(authoredExpense, tripAsOther, otherPeerId)
        )

        val p1 = Participant("p1", "t1", "Criador", 0, true, 1L)
        val p2 = Participant("p2", "t1", "Autor", 1, false, 1L)

        // 2. Unauthorized third-party remote edit/delete is REJECTED during sync merge
        val unauthorizedEdit = authoredExpense.copy(
            title = "Alterado indevidamente",
            amountCents = 99_999L,
            deleted = true,
            lastModifiedByDeviceId = otherPeerId,
            updatedAt = 20L
        )
        val badPayload = TripSyncEngine.buildOutgoingPayload(tripAsOther, listOf(p1, p2), listOf(unauthorizedEdit))
        val rejectedMerge = TripSyncEngine.merge(
            localTrip = tripAsCreator,
            localParticipants = listOf(p1, p2),
            localExpenses = listOf(authoredExpense),
            incoming = badPayload,
            preferredUserName = "Criador",
            localDeviceId = creatorId
        )
        assertEquals("Almoço", rejectedMerge.mergedSharedExpenses.first().title)
        assertEquals(10_000L, rejectedMerge.mergedSharedExpenses.first().amountCents)
        assertEquals(false, rejectedMerge.mergedSharedExpenses.first().deleted)

        // 3. Trip creator's remote edit IS accepted and preserves original authorId
        val creatorEdit = authoredExpense.copy(
            title = "Almoço corrigido pelo criador",
            amountCents = 12_000L,
            lastModifiedByDeviceId = creatorId,
            updatedAt = 30L
        )
        val creatorPayload = TripSyncEngine.buildOutgoingPayload(tripAsCreator, listOf(p1, p2), listOf(creatorEdit), localDeviceId = creatorId)
        val acceptedCreatorMerge = TripSyncEngine.merge(
            localTrip = tripAsAuthor,
            localParticipants = listOf(p1, p2),
            localExpenses = listOf(authoredExpense),
            incoming = creatorPayload,
            preferredUserName = "Autor",
            localDeviceId = authorId
        )
        assertEquals("Almoço corrigido pelo criador", acceptedCreatorMerge.mergedSharedExpenses.first().title)
        assertEquals(12_000L, acceptedCreatorMerge.mergedSharedExpenses.first().amountCents)
        assertEquals(authorId, acceptedCreatorMerge.mergedSharedExpenses.first().createdByDeviceId)

        // 4. Expense author's own remote edit IS accepted
        val authorEdit = authoredExpense.copy(
            title = "Almoço atualizado pelo autor",
            amountCents = 11_000L,
            lastModifiedByDeviceId = authorId,
            updatedAt = 40L
        )
        val authorPayload = TripSyncEngine.buildOutgoingPayload(tripAsAuthor, listOf(p1, p2), listOf(authorEdit))
        val acceptedAuthorMerge = TripSyncEngine.merge(
            localTrip = tripAsCreator,
            localParticipants = listOf(p1, p2),
            localExpenses = acceptedCreatorMerge.mergedSharedExpenses,
            incoming = authorPayload,
            preferredUserName = "Criador",
            localDeviceId = creatorId
        )
        assertEquals("Almoço atualizado pelo autor", acceptedAuthorMerge.mergedSharedExpenses.first().title)
        assertEquals(11_000L, acceptedAuthorMerge.mergedSharedExpenses.first().amountCents)
    }

    @Test
    fun tripDetailsEdit_creatorOnlyAndProtectedAgainstPeerExpenseTimestamps() {
        val creatorId = "dev-creator"
        val friendId = "dev-friend"

        val creatorTrip = Trip(
            id = "t1",
            name = "Floripa 2026",
            destination = "Florianópolis, SC",
            currencyCode = "BRL",
            syncCode = "RUMO-1111-2222",
            createdAt = 10L,
            updatedAt = 50L,
            isCreatorDevice = true,
            creatorDeviceId = creatorId,
            tripDetailsUpdatedAt = 50L
        )
        val friendTrip = creatorTrip.copy(
            name = "Floripa",
            destination = "SC",
            updatedAt = 100L, // friend added a newer expense later!
            isCreatorDevice = false,
            tripDetailsUpdatedAt = 10L
        )

        // Creator can edit details; friend cannot
        assertTrue(com.leandromeda.rumo.domain.model.ExpensePermissions.canEditTripDetails(creatorTrip, creatorId))
        assertEquals(
            false,
            com.leandromeda.rumo.domain.model.ExpensePermissions.canEditTripDetails(friendTrip, friendId)
        )

        val p1 = Participant("p1", "t1", "Criador", 0, true, 1L)
        val p2 = Participant("p2", "t1", "Amigo", 1, false, 1L)

        // 1. Friend pushes payload with newer updatedAt (100L) but older tripDetailsUpdatedAt (10L):
        // Creator's renamed trip must NOT be reverted!
        val friendPayload = TripSyncEngine.buildOutgoingPayload(friendTrip, listOf(p1, p2), emptyList())
        val mergedOnCreator = TripSyncEngine.merge(
            localTrip = creatorTrip,
            localParticipants = listOf(p1, p2),
            localExpenses = emptyList(),
            incoming = friendPayload,
            preferredUserName = "Criador",
            localDeviceId = creatorId
        )
        assertEquals("Floripa 2026", mergedOnCreator.mergedTrip.name)
        assertEquals("Florianópolis, SC", mergedOnCreator.mergedTrip.destination)
        assertEquals(50L, mergedOnCreator.mergedTrip.tripDetailsUpdatedAt)

        // 2. Creator pushes payload with tripDetailsUpdatedAt = 50L to friend:
        // Friend receives the updated trip name & destination even though friend's trip.updatedAt was 100L!
        val creatorPayload = TripSyncEngine.buildOutgoingPayload(creatorTrip, listOf(p1, p2), emptyList(), localDeviceId = creatorId)
        val mergedOnFriend = TripSyncEngine.merge(
            localTrip = friendTrip,
            localParticipants = listOf(p1, p2),
            localExpenses = emptyList(),
            incoming = creatorPayload,
            preferredUserName = "Amigo",
            localDeviceId = friendId
        )
        assertEquals("Floripa 2026", mergedOnFriend.mergedTrip.name)
        assertEquals("Florianópolis, SC", mergedOnFriend.mergedTrip.destination)
        assertEquals(50L, mergedOnFriend.mergedTrip.tripDetailsUpdatedAt)
    }
}
