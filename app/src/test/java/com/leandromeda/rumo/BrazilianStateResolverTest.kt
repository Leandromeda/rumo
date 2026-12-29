package com.leandromeda.rumo

import com.leandromeda.rumo.domain.logic.BrazilianState
import com.leandromeda.rumo.domain.logic.BrazilianStateResolver
import com.leandromeda.rumo.domain.model.RoutePoint
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.domain.model.TripRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrazilianStateResolverTest {

    private fun sampleTrip(
        name: String = "Férias",
        destination: String = "",
        routeDest: RoutePoint? = null
    ) = Trip(
        id = "t1",
        name = name,
        destination = destination,
        syncCode = "RUMO-1234-5678",
        createdAt = 1L,
        updatedAt = 1L,
        route = TripRoute(destination = routeDest)
    )

    @Test
    fun resolvesAll27UfCodesAndStateNames() {
        BrazilianState.entries.forEach { state ->
            assertEquals(state, BrazilianStateResolver.resolveFromText(state.uf))
            assertEquals(state, BrazilianStateResolver.resolveFromText(state.fullName))
            assertEquals(state, BrazilianStateResolver.resolveFromText("Viagem para ${state.fullName}"))
            assertEquals(state, BrazilianStateResolver.resolveFromText("Cidade, ${state.uf}"))
        }
    }

    @Test
    fun distinguishesMatoGrossoDoSulFromMatoGrossoAndRioStates() {
        assertEquals(BrazilianState.MS, BrazilianStateResolver.resolveFromText("Bonito, Mato Grosso do Sul"))
        assertEquals(BrazilianState.MT, BrazilianStateResolver.resolveFromText("Chapada dos Guimarães, Mato Grosso"))
        assertEquals(BrazilianState.RS, BrazilianStateResolver.resolveFromText("Gramado, Rio Grande do Sul"))
        assertEquals(BrazilianState.RN, BrazilianStateResolver.resolveFromText("Pipa, Rio Grande do Norte"))
        assertEquals(BrazilianState.RJ, BrazilianStateResolver.resolveFromText("Paraty, Rio de Janeiro"))
    }

    @Test
    fun resolvesPopularBrazilianCitiesWithoutExplicitUf() {
        assertEquals(BrazilianState.SC, BrazilianStateResolver.resolveFromText("Florianópolis"))
        assertEquals(BrazilianState.SC, BrazilianStateResolver.resolveFromText("Floripa"))
        assertEquals(BrazilianState.SC, BrazilianStateResolver.resolveFromText("Balneário Camboriú"))
        assertEquals(BrazilianState.RS, BrazilianStateResolver.resolveFromText("Gramado e Canela"))
        assertEquals(BrazilianState.PR, BrazilianStateResolver.resolveFromText("Foz do Iguaçu"))
        assertEquals(BrazilianState.BA, BrazilianStateResolver.resolveFromText("Porto Seguro"))
        assertEquals(BrazilianState.PE, BrazilianStateResolver.resolveFromText("Fernando de Noronha"))
        assertEquals(BrazilianState.CE, BrazilianStateResolver.resolveFromText("Jericoacoara"))
        assertEquals(BrazilianState.MG, BrazilianStateResolver.resolveFromText("Ouro Preto"))
        assertEquals(BrazilianState.GO, BrazilianStateResolver.resolveFromText("Caldas Novas"))
    }

    @Test
    fun doesNotFalselyMatchLowercasePortugueseWordsAsUfs() {
        assertNull(BrazilianStateResolver.resolveFromText("Viagem se der certo"))
        assertNull(BrazilianStateResolver.resolveFromText("Lisboa, Portugal"))
        assertNull(BrazilianStateResolver.resolveFromText("Buenos Aires"))
    }

    @Test
    fun prioritizesRouteDestinationSubtitleOverTripDestinationAndName() {
        val trip = sampleTrip(
            name = "Viagem de verão",
            destination = "Praia",
            routeDest = RoutePoint(name = "Bombinhas", subtitle = "Santa Catarina, Brasil")
        )
        assertEquals(BrazilianState.SC, BrazilianStateResolver.resolveForTrip(trip))
    }

    @Test
    fun fallsBackToTripNameWhenDestinationIsBlank() {
        val trip = sampleTrip(name = "Fim de semana em Campos do Jordão", destination = "")
        assertEquals(BrazilianState.SP, BrazilianStateResolver.resolveForTrip(trip))
    }
}
