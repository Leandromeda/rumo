package com.leandromeda.rumo

import com.leandromeda.rumo.domain.logic.PixKeyHelper
import com.leandromeda.rumo.domain.logic.PixKeyType
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.sync.TripSyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PixKeyHelperTest {

    @Test
    fun detectType_identifiesEmailPhoneCpfCnpjAndUuid() {
        assertEquals(PixKeyType.EMAIL, PixKeyHelper.detectType("leandro@exemplo.com"))
        assertEquals("E-mail", PixKeyHelper.typeLabelPt("leandro@exemplo.com"))

        assertEquals(PixKeyType.PHONE, PixKeyHelper.detectType("(48) 99988-7766"))
        assertEquals(PixKeyType.PHONE, PixKeyHelper.detectType("+5548999887766"))
        assertEquals("Celular", PixKeyHelper.typeLabelPt("48999887766"))

        // Valid CPF check digits (111.444.777-35 is a classic valid test CPF)
        assertTrue(PixKeyHelper.isValidCpf("11144477735"))
        assertEquals(PixKeyType.CPF_CNPJ, PixKeyHelper.detectType("111.444.777-35"))
        assertEquals(PixKeyType.CPF_CNPJ, PixKeyHelper.detectType("11144477735"))
        assertEquals("CPF", PixKeyHelper.typeLabelPt("111.444.777-35"))

        assertEquals(PixKeyType.CPF_CNPJ, PixKeyHelper.detectType("12.345.678/0001-99"))
        assertEquals("CNPJ", PixKeyHelper.typeLabelPt("12345678000199"))

        assertEquals(PixKeyType.RANDOM, PixKeyHelper.detectType("123e4567-e89b-12d3-a456-426614174000"))
        assertEquals("Aleatória", PixKeyHelper.typeLabelPt("123e4567-e89b-12d3-a456-426614174000"))

        assertFalse(PixKeyHelper.isValidCpf("00000000000"))
    }

    @Test
    fun syncMerge_preservesRemotePixKey_andAutoAttachesLocalPreferredPixKey() {
        val trip = Trip(
            id = "t1",
            name = "Viagem SC",
            destination = "Florianópolis, SC",
            currencyCode = "BRL",
            syncCode = "RUMO-9999",
            createdAt = 100L,
            updatedAt = 100L
        )
        val creator = Participant(
            id = "p-creator",
            tripId = "t1",
            name = "Ana",
            colorIndex = 0,
            isCurrentUser = true,
            updatedAt = 100L,
            pixKey = "ana@pix.com"
        )
        val friendPlaceholder = Participant(
            id = "p-friend",
            tripId = "t1",
            name = "Leandro",
            colorIndex = 1,
            isCurrentUser = false,
            updatedAt = 100L,
            pixKey = ""
        )

        val payload = TripSyncEngine.buildOutgoingPayload(
            trip = trip,
            participants = listOf(creator, friendPlaceholder),
            expenses = emptyList(),
            localDeviceId = "dev-ana"
        )
        val encoded = TripSyncEngine.encodePayload(payload)
        val decoded = TripSyncEngine.decodePayload(encoded)!!

        // Leandro joins on his phone with his preferred PIX key already set in Settings
        val outcome = TripSyncEngine.merge(
            localTrip = null,
            localParticipants = emptyList(),
            localExpenses = emptyList(),
            incoming = decoded,
            preferredUserName = "Leandro",
            localDeviceId = "dev-leandro",
            preferredUserPixKey = "leandro@pix.com"
        )

        val mergedAna = outcome.mergedParticipants.first { it.id == "p-creator" }
        val mergedLeandro = outcome.mergedParticipants.first { it.id == "p-friend" }

        assertEquals("ana@pix.com", mergedAna.pixKey)
        assertFalse(mergedAna.isCurrentUser)
        assertTrue(mergedLeandro.isCurrentUser)
        assertEquals("leandro@pix.com", mergedLeandro.pixKey)
        assertTrue(mergedLeandro.updatedAt > 100L)
    }
}
