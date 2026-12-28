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
}
