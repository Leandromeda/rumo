package com.leandromeda.rumo.route

import com.leandromeda.rumo.domain.model.RoutePoint
import com.leandromeda.rumo.domain.model.TripRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class RouteCalculationResult(
    val route: TripRoute,
    val warningMessage: String? = null
)

/**
 * 100% free, zero-API-key route search & calculation client using:
 * - Photon (Komoot) + Nominatim (OpenStreetMap) for city/place autocomplete & geocoding
 * - OSRM public driving router for road distance, duration, and route polylines (outbound + return)
 * - Official Google Maps universal URLs (zero key required) for turn-by-turn GPS navigation
 */
object TripRouteClient {

    private const val USER_AGENT = "RumoAndroid/1.5.0 (https://github.com/Leandromeda/rumo)"

    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun searchPlaces(rawQuery: String): List<RoutePoint> = withContext(Dispatchers.IO) {
        val query = rawQuery.trim()
        if (query.length < 2) return@withContext emptyList()

        val photonResults = runCatching { searchViaPhoton(query) }.getOrDefault(emptyList())
        if (photonResults.isNotEmpty()) return@withContext photonResults

        runCatching { searchViaNominatim(query) }.getOrDefault(emptyList())
    }

    private fun searchViaPhoton(query: String): List<RoutePoint> {
        val encoded = encodeUrl(query)
        val url = "https://photon.komoot.io/api/?q=$encoded&limit=6&lang=default"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            return parsePhotonResponse(body)
        }
    }

    internal fun parsePhotonResponse(rawJson: String): List<RoutePoint> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val features = root["features"]?.jsonArray ?: return emptyList()
        val seen = mutableSetOf<String>()
        val results = mutableListOf<RoutePoint>()

        for (element in features) {
            val feature = element.jsonObject
            val coords = feature["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: continue
            if (coords.size < 2) continue
            val lon = coords[0].jsonPrimitive.doubleOrNull ?: continue
            val lat = coords[1].jsonPrimitive.doubleOrNull ?: continue

            val props = feature["properties"]?.jsonObject ?: continue
            val name = props.str("name")
                ?: props.str("city")
                ?: props.str("town")
                ?: props.str("village")
                ?: continue
            val city = props.str("city")
            val state = props.str("state")
            val country = props.str("country")

            val primaryTitle = when {
                !city.isNullOrBlank() && !city.equals(name, ignoreCase = true) -> "$name, $city"
                !state.isNullOrBlank() && !name.contains(state, ignoreCase = true) -> "$name, ${abbreviateBrState(state)}"
                else -> name
            }
            val subtitle = listOfNotNull(
                state?.takeIf { it.isNotBlank() && !primaryTitle.contains(it, ignoreCase = true) },
                country?.takeIf { it.isNotBlank() }
            ).joinToString(", ")

            val dedupKey = "${primaryTitle.lowercase()}|${subtitle.lowercase()}"
            if (seen.add(dedupKey)) {
                results += RoutePoint(
                    id = UUID.randomUUID().toString(),
                    name = primaryTitle,
                    subtitle = subtitle,
                    latitude = lat,
                    longitude = lon
                )
            }
        }
        return results
    }

    private fun searchViaNominatim(query: String): List<RoutePoint> {
        val encoded = encodeUrl(query)
        val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=jsonv2&addressdetails=1&limit=6&accept-language=pt-BR"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()

            val items = json.parseToJsonElement(body).jsonArray
            val seen = mutableSetOf<String>()
            val results = mutableListOf<RoutePoint>()
            for (el in items) {
                val obj = el.jsonObject
                val lat = obj.str("lat")?.toDoubleOrNull() ?: continue
                val lon = obj.str("lon")?.toDoubleOrNull() ?: continue
                val addr = obj["address"]?.jsonObject
                val baseName = obj.str("name")
                    ?: addr?.str("city")
                    ?: addr?.str("town")
                    ?: addr?.str("municipality")
                    ?: obj.str("display_name")?.substringBefore(",")
                    ?: continue
                val state = addr?.str("state")
                val country = addr?.str("country")
                val title = if (!state.isNullOrBlank() && !baseName.contains(state, ignoreCase = true)) {
                    "$baseName, ${abbreviateBrState(state)}"
                } else {
                    baseName
                }
                val subtitle = listOfNotNull(
                    state?.takeIf { it.isNotBlank() && !title.contains(it, ignoreCase = true) },
                    country?.takeIf { it.isNotBlank() }
                ).joinToString(", ")

                val key = "${title.lowercase()}|${subtitle.lowercase()}"
                if (seen.add(key)) {
                    results += RoutePoint(
                        id = UUID.randomUUID().toString(),
                        name = title,
                        subtitle = subtitle,
                        latitude = lat,
                        longitude = lon
                    )
                }
            }
            return results
        }
    }

    /**
     * Geocodes any missing coordinates and calculates real driving polylines, distances,
     * and durations for outbound (and return if round-trip) via OSRM.
     */
    suspend fun calculateRoute(rawRoute: TripRoute): RouteCalculationResult = withContext(Dispatchers.IO) {
        suspend fun resolvePoint(point: RoutePoint?): RoutePoint? {
            if (point == null) return null
            if (point.hasCoordinates) return point
            val match = searchPlaces(point.name).firstOrNull() ?: return point
            return point.copy(
                subtitle = point.subtitle.ifBlank { match.subtitle },
                latitude = match.latitude,
                longitude = match.longitude
            )
        }

        val resolvedOrigin = resolvePoint(rawRoute.origin)
        val resolvedDestination = resolvePoint(rawRoute.destination)
        val resolvedOutboundStops = rawRoute.outboundStops.mapNotNull { resolvePoint(it) }
        val resolvedReturnStops = rawRoute.returnStops.mapNotNull { resolvePoint(it) }

        var updated = rawRoute.copy(
            origin = resolvedOrigin,
            outboundStops = resolvedOutboundStops,
            destination = resolvedDestination,
            returnStops = resolvedReturnStops,
            outboundDistanceMeters = null,
            outboundDurationSeconds = null,
            outboundPolyline = null,
            returnDistanceMeters = null,
            returnDurationSeconds = null,
            returnPolyline = null
        )

        if (resolvedOrigin == null || resolvedDestination == null) {
            return@withContext RouteCalculationResult(
                route = updated,
                warningMessage = "Informe a partida e o destino para calcular a rota."
            )
        }

        val outboundWaypoints = listOf(resolvedOrigin) + resolvedOutboundStops + listOf(resolvedDestination)
        val missingCoords = outboundWaypoints.filterNot { it.hasCoordinates }
        if (missingCoords.isNotEmpty()) {
            return@withContext RouteCalculationResult(
                route = updated,
                warningMessage = "Não foi possível localizar no mapa: ${missingCoords.joinToString { it.name }}."
            )
        }

        val outboundLeg = runCatching { queryOsrmDriving(outboundWaypoints) }.getOrNull()
        if (outboundLeg != null) {
            updated = updated.copy(
                outboundDistanceMeters = outboundLeg.distanceMeters,
                outboundDurationSeconds = outboundLeg.durationSeconds,
                outboundPolyline = outboundLeg.polyline
            )
        }

        var warning: String? = null
        if (outboundLeg == null) {
            warning = "Pontos salvos no mapa, mas o servidor de rotas (OSRM) não respondeu agora. Você ainda pode abrir no Google Maps."
        } else if (updated.isRoundTrip) {
            val returnPoints = listOf(resolvedDestination) + updated.effectiveReturnStops + listOf(resolvedOrigin)
            if (returnPoints.all { it.hasCoordinates }) {
                val returnLeg = runCatching { queryOsrmDriving(returnPoints) }.getOrNull()
                if (returnLeg != null) {
                    updated = updated.copy(
                        returnDistanceMeters = returnLeg.distanceMeters,
                        returnDurationSeconds = returnLeg.durationSeconds,
                        returnPolyline = returnLeg.polyline
                    )
                }
            }
        }

        RouteCalculationResult(route = updated, warningMessage = warning)
    }

    internal data class OsrmRouteLeg(
        val distanceMeters: Long,
        val durationSeconds: Long,
        val polyline: String
    )

    private fun queryOsrmDriving(points: List<RoutePoint>): OsrmRouteLeg? {
        if (points.size < 2) return null
        val coordPath = points.joinToString(";") { p ->
            String.format(Locale.US, "%.6f,%.6f", p.longitude!!, p.latitude!!)
        }
        val url = "https://router.project-osrm.org/route/v1/driving/$coordPath?overview=full&geometries=polyline"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return null
            return parseOsrmResponse(body)
        }
    }

    internal fun parseOsrmResponse(rawJson: String): OsrmRouteLeg? {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val routes = root["routes"]?.jsonArray ?: return null
        val first = routes.firstOrNull()?.jsonObject ?: return null
        val distance = first["distance"]?.jsonPrimitive?.doubleOrNull?.roundToLong() ?: return null
        val duration = first["duration"]?.jsonPrimitive?.doubleOrNull?.roundToLong() ?: return null
        val geometry = first["geometry"]?.jsonPrimitive?.content ?: return null
        return OsrmRouteLeg(
            distanceMeters = distance,
            durationSeconds = duration,
            polyline = geometry
        )
    }

    /**
     * Decodes a precision-5 encoded polyline (OSRM / Google format) into (latitude, longitude) pairs.
     */
    fun decodePolyline(encoded: String): List<Pair<Double, Double>> {
        if (encoded.isBlank()) return emptyList()
        val points = ArrayList<Pair<Double, Double>>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0

        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                if (index >= len) return points
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dLat

            shift = 0
            result = 0
            do {
                if (index >= len) return points
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dLng

            points.add((lat / 1e5) to (lng / 1e5))
        }
        return points
    }

    /**
     * Builds an official free Google Maps universal directions URL (zero API key required).
     */
    fun buildGoogleMapsDirectionsUrl(
        origin: RoutePoint,
        waypoints: List<RoutePoint>,
        destination: RoutePoint
    ): String {
        val sb = StringBuilder("https://www.google.com/maps/dir/?api=1&travelmode=driving")
        sb.append("&origin=").append(encodeUrl(pointToMapsParam(origin)))
        sb.append("&destination=").append(encodeUrl(pointToMapsParam(destination)))
        if (waypoints.isNotEmpty()) {
            val joined = waypoints.joinToString("|") { pointToMapsParam(it) }
            sb.append("&waypoints=").append(encodeUrl(joined))
        }
        return sb.toString()
    }

    private fun pointToMapsParam(point: RoutePoint): String {
        val cleanName = point.name.trim()
        val cleanSub = point.subtitle.trim()
        return when {
            cleanName.isNotBlank() && cleanSub.isNotBlank() && !cleanName.contains(cleanSub, ignoreCase = true) ->
                "$cleanName, $cleanSub"
            cleanName.isNotBlank() -> cleanName
            point.hasCoordinates -> String.format(Locale.US, "%.6f,%.6f", point.latitude!!, point.longitude!!)
            else -> ""
        }
    }

    fun formatDistance(meters: Long): String {
        val km = meters / 1000.0
        return when {
            km < 10.0 -> String.format(Locale("pt", "BR"), "%.1f km", km)
            else -> "${km.roundToInt()} km"
        }
    }

    fun formatDuration(seconds: Long): String {
        val totalMinutes = (seconds / 60L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours == 0L -> "${mins} min"
            mins == 0L -> "${hours}h"
            else -> "${hours}h ${mins.toString().padStart(2, '0')}min"
        }
    }

    private fun encodeUrl(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.toString())

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }

    private fun abbreviateBrState(state: String): String = when (state.trim().lowercase()) {
        "acre" -> "AC"
        "alagoas" -> "AL"
        "amapá", "amapa" -> "AP"
        "amazonas" -> "AM"
        "bahia" -> "BA"
        "ceará", "ceara" -> "CE"
        "distrito federal" -> "DF"
        "espírito santo", "espirito santo" -> "ES"
        "goiás", "goias" -> "GO"
        "maranhão", "maranhao" -> "MA"
        "mato grosso" -> "MT"
        "mato grosso do sul" -> "MS"
        "minas gerais" -> "MG"
        "pará", "para" -> "PA"
        "paraíba", "paraiba" -> "PB"
        "paraná", "parana" -> "PR"
        "pernambuco" -> "PE"
        "piauí", "piaui" -> "PI"
        "rio de janeiro" -> "RJ"
        "rio grande do norte" -> "RN"
        "rio grande do sul" -> "RS"
        "rondônia", "rondonia" -> "RO"
        "roraima" -> "RR"
        "santa catarina" -> "SC"
        "são paulo", "sao paulo" -> "SP"
        "sergipe" -> "SE"
        "tocantins" -> "TO"
        else -> state
    }
}
