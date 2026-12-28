package com.leandromeda.rumo

import com.leandromeda.rumo.domain.model.RoutePoint
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.domain.model.TripRoute
import com.leandromeda.rumo.route.TripRouteClient
import com.leandromeda.rumo.sync.TripSyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripRouteClientTest {

    @Test
    fun decodePolyline_decodesStandardPrecision5Coordinates() {
        // Canonical Google polyline example: (38.5, -120.2), (40.7, -120.95), (43.252, -126.453)
        val decoded = TripRouteClient.decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, decoded.size)
        assertEquals(38.5, decoded[0].first, 1e-4)
        assertEquals(-120.2, decoded[0].second, 1e-4)
        assertEquals(40.7, decoded[1].first, 1e-4)
        assertEquals(-120.95, decoded[1].second, 1e-4)
        assertEquals(43.252, decoded[2].first, 1e-4)
        assertEquals(-126.453, decoded[2].second, 1e-4)
    }

    @Test
    fun buildGoogleMapsDirectionsUrl_includesOriginWaypointsAndDestination() {
        val origin = RoutePoint(name = "Curitiba, PR", subtitle = "Brasil", latitude = -25.4284, longitude = -49.2733)
        val stop = RoutePoint(name = "Joinville, SC", subtitle = "Brasil", latitude = -26.3045, longitude = -48.8487)
        val dest = RoutePoint(name = "Florianópolis, SC", subtitle = "Brasil", latitude = -27.5954, longitude = -48.5480)

        val url = TripRouteClient.buildGoogleMapsDirectionsUrl(origin, listOf(stop), dest)
        assertTrue(url.startsWith("https://www.google.com/maps/dir/?api=1&travelmode=driving"))
        assertTrue(url.contains("origin="))
        assertTrue(url.contains("destination="))
        assertTrue(url.contains("waypoints="))
        assertTrue(url.contains("Curitiba"))
        assertTrue(url.contains("Joinville"))
    }

    @Test
    fun parsePhotonResponse_extractsCleanBrazilianCityAndState() {
        val sampleJson = """
            {
              "features": [
                {
                  "geometry": { "coordinates": [-48.5480, -27.5954] },
                  "properties": {
                    "name": "Florianópolis",
                    "state": "Santa Catarina",
                    "country": "Brasil"
                  }
                }
              ]
            }
        """.trimIndent()

        val places = TripRouteClient.parsePhotonResponse(sampleJson)
        assertEquals(1, places.size)
        assertEquals("Florianópolis, SC", places[0].name)
        assertEquals(-27.5954, places[0].latitude!!, 1e-4)
        assertEquals(-48.5480, places[0].longitude!!, 1e-4)
    }

    @Test
    fun tripRoute_syncsAcrossDevicesUsingDedicatedRouteUpdatedAt() {
        val route = TripRoute(
            origin = RoutePoint("1", "Curitiba, PR", "Brasil", -25.4284, -49.2733),
            outboundStops = listOf(RoutePoint("2", "Joinville, SC", "Brasil", -26.3045, -48.8487)),
            destination = RoutePoint("3", "Florianópolis, SC", "Brasil", -27.5954, -48.5480),
            isRoundTrip = true,
            sameReturnRoute = false,
            returnStops = listOf(RoutePoint("4", "Blumenau, SC", "Brasil", -26.9194, -49.0661)),
            outboundDistanceMeters = 306_000L,
            outboundDurationSeconds = 15_000L,
            returnDistanceMeters = 325_000L,
            returnDurationSeconds = 16_200L
        )

        val tripWithRoute = Trip(
            id = "t1", name = "SC", destination = "Floripa", currencyCode = "BRL",
            syncCode = "RUMO-1111-2222", createdAt = 1L, updatedAt = 50L,
            route = route, routeUpdatedAt = 50L
        )
        val peerTripWithNewerExpense = tripWithRoute.copy(
            updatedAt = 200L,
            route = TripRoute(),
            routeUpdatedAt = 0L
        )

        val payload = TripSyncEngine.buildOutgoingPayload(tripWithRoute, emptyList(), emptyList())
        val merged = TripSyncEngine.merge(
            localTrip = peerTripWithNewerExpense,
            localParticipants = emptyList(),
            localExpenses = emptyList(),
            incoming = payload,
            preferredUserName = "Amigo"
        )

        assertEquals("Curitiba, PR", merged.mergedTrip.route.origin?.name)
        assertEquals("Florianópolis, SC", merged.mergedTrip.route.destination?.name)
        assertEquals(listOf("Joinville, SC"), merged.mergedTrip.route.outboundStops.map { it.name })
        assertEquals(listOf("Blumenau, SC"), merged.mergedTrip.route.returnStops.map { it.name })
        assertEquals(631_000L, merged.mergedTrip.route.totalDistanceMeters)
        assertEquals(50L, merged.mergedTrip.routeUpdatedAt)
    }
}
