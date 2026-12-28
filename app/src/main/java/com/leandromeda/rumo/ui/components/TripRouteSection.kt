package com.leandromeda.rumo.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.leandromeda.rumo.domain.model.RoutePoint
import com.leandromeda.rumo.domain.model.TripRoute
import com.leandromeda.rumo.route.TripRouteClient
import com.leandromeda.rumo.ui.theme.LocalRumoDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.UUID

private const val STYLE_OPENFREEMAP_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_OPENFREEMAP_DARK = "https://tiles.openfreemap.org/styles/dark"

private const val SOURCE_OUTBOUND = "rumo-route-outbound-src"
private const val SOURCE_RETURN = "rumo-route-return-src"
private const val SOURCE_PINS = "rumo-route-pins-src"

private const val LAYER_OUTBOUND_CASING = "rumo-route-outbound-casing"
private const val LAYER_OUTBOUND_CORE = "rumo-route-outbound-core"
private const val LAYER_RETURN_CASING = "rumo-route-return-casing"
private const val LAYER_RETURN_CORE = "rumo-route-return-core"
private const val LAYER_PINS = "rumo-route-pins-layer"

private val ColorOrigin = Color(0xFF0F766E)
private val ColorOutboundStop = Color(0xFF0D9488)
private val ColorDestination = Color(0xFFDC2626)
private val ColorReturn = Color(0xFF7C3AED)

private enum class RouteViewFilter(val label: String) {
    ALL("Todos"),
    OUTBOUND("Só Ida"),
    RETURN("Só Volta")
}

/**
 * Interactive round-trip route planner & GPU vector map viewer for a Rumo trip.
 * 100% free (Photon/Nominatim autocomplete + OSRM driving router + MapLibre Native & OpenFreeMap
 * + official free Google Maps turn-by-turn directions links).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripRouteSection(
    tripDestinationHint: String,
    savedRoute: TripRoute,
    onSaveRoute: (TripRoute) -> Unit
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val focusManager = LocalFocusManager.current

    var originPoint by remember(savedRoute) { mutableStateOf(savedRoute.origin) }
    var originText by remember(savedRoute) { mutableStateOf(savedRoute.origin?.name.orEmpty()) }

    var destinationPoint by remember(savedRoute) { mutableStateOf(savedRoute.destination) }
    var destinationText by remember(savedRoute) {
        mutableStateOf(savedRoute.destination?.name ?: tripDestinationHint)
    }

    var outboundStops by remember(savedRoute) { mutableStateOf(savedRoute.outboundStops) }
    var newOutboundStopText by remember { mutableStateOf("") }

    var isRoundTrip by remember(savedRoute) { mutableStateOf(savedRoute.isRoundTrip) }
    var sameReturnRoute by remember(savedRoute) { mutableStateOf(savedRoute.sameReturnRoute) }
    var returnStops by remember(savedRoute) { mutableStateOf(savedRoute.returnStops) }
    var newReturnStopText by remember { mutableStateOf("") }

    var routeViewFilter by remember(savedRoute.isRoundTrip) { mutableStateOf(RouteViewFilter.ALL) }
    var isCalculating by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showFullScreenMap by remember { mutableStateOf(false) }

    val hasMapPoints = remember(savedRoute) {
        listOfNotNull(savedRoute.origin, savedRoute.destination).any { it.hasCoordinates } ||
            savedRoute.outboundStops.any { it.hasCoordinates } ||
            savedRoute.returnStops.any { it.hasCoordinates }
    }

    fun calculateAndSave() {
        focusManager.clearFocus()
        val cleanOrigin = originPoint?.takeIf { it.name.equals(originText.trim(), ignoreCase = true) }
            ?: originText.trim().takeIf { it.isNotBlank() }?.let {
                RoutePoint(id = UUID.randomUUID().toString(), name = it)
            }
        val cleanDest = destinationPoint?.takeIf { it.name.equals(destinationText.trim(), ignoreCase = true) }
            ?: destinationText.trim().takeIf { it.isNotBlank() }?.let {
                RoutePoint(id = UUID.randomUUID().toString(), name = it)
            }

        val draft = TripRoute(
            origin = cleanOrigin,
            outboundStops = outboundStops,
            destination = cleanDest,
            isRoundTrip = isRoundTrip,
            sameReturnRoute = sameReturnRoute,
            returnStops = if (isRoundTrip && !sameReturnRoute) returnStops else emptyList()
        )

        scope.launch {
            isCalculating = true
            statusMessage = null
            val outcome = TripRouteClient.calculateRoute(draft)
            isCalculating = false
            onSaveRoute(outcome.route)
            statusMessage = outcome.warningMessage ?: "Rota atualizada e sincronizada!"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Interactive MapLibre + OpenFreeMap Vector Map + Leg Filter + Itinerary + Metrics
        if (hasMapPoints) {
            MinimalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Route,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Mapa da rota",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(
                        onClick = { showFullScreenMap = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Expandir mapa",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Clear interactive filter: Todos | Só Ida | Só Volta
                if (savedRoute.isRoundTrip) {
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        RouteViewFilter.entries.forEachIndexed { idx, filter ->
                            SegmentedButton(
                                selected = routeViewFilter == filter,
                                onClick = { routeViewFilter = filter },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = RouteViewFilter.entries.size
                                ),
                                icon = {}
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(264.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    MapLibreTripMapView(
                        route = savedRoute,
                        viewFilter = if (savedRoute.isRoundTrip) routeViewFilter else RouteViewFilter.OUTBOUND,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Clear unified legend
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (routeViewFilter != RouteViewFilter.RETURN) {
                        MapLegendLine(color = ColorOrigin, dashed = false, label = "Ida")
                    }
                    if (savedRoute.isRoundTrip && routeViewFilter != RouteViewFilter.OUTBOUND) {
                        MapLegendLine(color = ColorReturn, dashed = true, label = "Volta")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "OpenFreeMap · MapLibre",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Clear Visual Itinerary Summary (Ida & Volta step-by-step)
                val origin = savedRoute.origin
                val dest = savedRoute.destination
                if (origin != null && dest != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    RouteItineraryOverview(
                        route = savedRoute,
                        activeFilter = if (savedRoute.isRoundTrip) routeViewFilter else RouteViewFilter.OUTBOUND
                    )
                }

                // Distance & duration metrics
                val outDist = savedRoute.outboundDistanceMeters
                val outDur = savedRoute.outboundDurationSeconds
                if (outDist != null && outDur != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RouteMetricTile(
                            label = "Ida",
                            accentColor = ColorOrigin,
                            distance = TripRouteClient.formatDistance(outDist),
                            duration = TripRouteClient.formatDuration(outDur),
                            modifier = Modifier.weight(1f)
                        )
                        if (savedRoute.isRoundTrip) {
                            val retDist = savedRoute.returnDistanceMeters ?: outDist
                            val retDur = savedRoute.returnDurationSeconds ?: outDur
                            RouteMetricTile(
                                label = "Volta",
                                accentColor = ColorReturn,
                                distance = TripRouteClient.formatDistance(retDist),
                                duration = TripRouteClient.formatDuration(retDur),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (savedRoute.isRoundTrip) {
                        val totalDist = savedRoute.totalDistanceMeters
                        val totalDur = savedRoute.totalDurationSeconds
                        if (totalDist != null && totalDur != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DirectionsCar,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Total ida e volta",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = "${TripRouteClient.formatDistance(totalDist)} · ${TripRouteClient.formatDuration(totalDur)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Free Google Maps turn-by-turn navigation buttons (no API key needed)
                if (origin != null && dest != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val url = TripRouteClient.buildGoogleMapsDirectionsUrl(
                                    origin = origin,
                                    waypoints = savedRoute.outboundStops,
                                    destination = dest
                                )
                                runCatching { uriHandler.openUri(url) }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (savedRoute.isRoundTrip) "Ida no Maps" else "Abrir no Maps",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }

                        if (savedRoute.isRoundTrip) {
                            OutlinedButton(
                                onClick = {
                                    val url = TripRouteClient.buildGoogleMapsDirectionsUrl(
                                        origin = dest,
                                        waypoints = savedRoute.effectiveReturnStops,
                                        destination = origin
                                    )
                                    runCatching { uriHandler.openUri(url) }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Volta no Maps",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Route Builder Card (Origin, Outbound Waypoints, Destination, Round-Trip & Return Waypoints)
        MinimalCard {
            Text(
                text = "Roteiro da viagem",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Defina partida, paradas e destino. Busca de cidades e cálculo de rota 100% gratuitos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Partida
            PlaceAutocompleteField(
                label = "Partida",
                placeholder = "Ex.: Curitiba, PR",
                value = originText,
                isConfirmed = originPoint != null,
                resetKey = savedRoute.origin,
                onValueChange = {
                    originText = it
                    if (originPoint != null && !originPoint!!.name.equals(it.trim(), ignoreCase = true)) {
                        originPoint = null
                    }
                },
                onPlaceSelected = { selected ->
                    originPoint = selected
                    originText = selected.name
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = ColorOrigin,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Paradas na ida
            Text(
                text = "Cidades de passagem (ida)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (outboundStops.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    outboundStops.forEachIndexed { idx, stop ->
                        RouteStopRow(
                            badgeLabel = "Ida ${idx + 1}",
                            badgeColor = ColorOutboundStop,
                            point = stop,
                            canMoveUp = idx > 0,
                            canMoveDown = idx < outboundStops.lastIndex,
                            onMoveUp = {
                                val mutable = outboundStops.toMutableList()
                                val item = mutable.removeAt(idx)
                                mutable.add(idx - 1, item)
                                outboundStops = mutable
                            },
                            onMoveDown = {
                                val mutable = outboundStops.toMutableList()
                                val item = mutable.removeAt(idx)
                                mutable.add(idx + 1, item)
                                outboundStops = mutable
                            },
                            onRemove = {
                                outboundStops = outboundStops.filterIndexed { i, _ -> i != idx }
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            PlaceAutocompleteField(
                label = "Parada na ida",
                placeholder = "Ex.: Joinville, SC",
                value = newOutboundStopText,
                isConfirmed = false,
                resetKey = outboundStops.size,
                onValueChange = { newOutboundStopText = it },
                onPlaceSelected = { selected ->
                    outboundStops = outboundStops + selected
                    newOutboundStopText = ""
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = ColorOutboundStop,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingAddAction = if (newOutboundStopText.trim().length >= 2) {
                    {
                        outboundStops = outboundStops + RoutePoint(
                            id = UUID.randomUUID().toString(),
                            name = newOutboundStopText.trim()
                        )
                        newOutboundStopText = ""
                    }
                } else null
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Destino
            PlaceAutocompleteField(
                label = "Destino",
                placeholder = "Ex.: Florianópolis, SC",
                value = destinationText,
                isConfirmed = destinationPoint != null,
                resetKey = savedRoute.destination,
                onValueChange = {
                    destinationText = it
                    if (destinationPoint != null && !destinationPoint!!.name.equals(it.trim(), ignoreCase = true)) {
                        destinationPoint = null
                    }
                },
                onPlaceSelected = { selected ->
                    destinationPoint = selected
                    destinationText = selected.name
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = ColorDestination,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(10.dp))

            // Ida e volta toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Ida e volta",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Calcula também o trajeto de retorno até a partida",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = isRoundTrip,
                    onCheckedChange = { isRoundTrip = it }
                )
            }

            AnimatedVisibility(visible = isRoundTrip) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mesmo trajeto na volta",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (sameReturnRoute) {
                                    "Retorna pelas mesmas paradas na ordem inversa"
                                } else {
                                    "Escolha paradas diferentes para a volta"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = sameReturnRoute,
                            onCheckedChange = { sameReturnRoute = it }
                        )
                    }

                    AnimatedVisibility(visible = !sameReturnRoute) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            Text(
                                text = "Cidades de passagem (volta)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (returnStops.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    returnStops.forEachIndexed { idx, stop ->
                                        RouteStopRow(
                                            badgeLabel = "Volta ${idx + 1}",
                                            badgeColor = ColorReturn,
                                            point = stop,
                                            canMoveUp = idx > 0,
                                            canMoveDown = idx < returnStops.lastIndex,
                                            onMoveUp = {
                                                val mutable = returnStops.toMutableList()
                                                val item = mutable.removeAt(idx)
                                                mutable.add(idx - 1, item)
                                                returnStops = mutable
                                            },
                                            onMoveDown = {
                                                val mutable = returnStops.toMutableList()
                                                val item = mutable.removeAt(idx)
                                                mutable.add(idx + 1, item)
                                                returnStops = mutable
                                            },
                                            onRemove = {
                                                returnStops = returnStops.filterIndexed { i, _ -> i != idx }
                                            }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            PlaceAutocompleteField(
                                label = "Parada na volta",
                                placeholder = "Ex.: Blumenau, SC",
                                value = newReturnStopText,
                                isConfirmed = false,
                                resetKey = returnStops.size,
                                onValueChange = { newReturnStopText = it },
                                onPlaceSelected = { selected ->
                                    returnStops = returnStops + selected
                                    newReturnStopText = ""
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.LocationOn,
                                        contentDescription = null,
                                        tint = ColorReturn,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingAddAction = if (newReturnStopText.trim().length >= 2) {
                                    {
                                        returnStops = returnStops + RoutePoint(
                                            id = UUID.randomUUID().toString(),
                                            name = newReturnStopText.trim()
                                        )
                                        newReturnStopText = ""
                                    }
                                } else null
                            )
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = ::calculateAndSave,
                enabled = !isCalculating && originText.isNotBlank() && destinationText.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (isCalculating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Calculando rota no mapa...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Route,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Salvar e traçar rota")
                }
            }

            if (savedRoute.hasAnyPoint) {
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = {
                        originPoint = null
                        originText = ""
                        destinationPoint = null
                        destinationText = ""
                        outboundStops = emptyList()
                        returnStops = emptyList()
                        statusMessage = null
                        onSaveRoute(TripRoute())
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = "Limpar roteiro",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (showFullScreenMap && hasMapPoints) {
        Dialog(
            onDismissRequest = { showFullScreenMap = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    MapLibreTripMapView(
                        route = savedRoute,
                        viewFilter = if (savedRoute.isRoundTrip) routeViewFilter else RouteViewFilter.OUTBOUND,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                    ) {
                        IconButton(onClick = { showFullScreenMap = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Fechar mapa")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteItineraryOverview(
    route: TripRoute,
    activeFilter: RouteViewFilter
) {
    val origin = route.origin ?: return
    val dest = route.destination ?: return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (activeFilter != RouteViewFilter.RETURN) {
            val outboundNodes = buildList {
                add("Partida: ${shortCityName(origin.name)}")
                route.outboundStops.forEachIndexed { idx, stop ->
                    add("Ida ${idx + 1}: ${shortCityName(stop.name)}")
                }
                add("Destino: ${shortCityName(dest.name)}")
            }
            LegSequenceRow(
                legTitle = "IDA",
                legColor = ColorOrigin,
                nodes = outboundNodes
            )
        }

        if (route.isRoundTrip && activeFilter != RouteViewFilter.OUTBOUND) {
            if (activeFilter == RouteViewFilter.ALL) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            }
            val returnNodes = buildList {
                add("Saída: ${shortCityName(dest.name)}")
                if (route.sameReturnRoute) {
                    if (route.outboundStops.isEmpty()) {
                        add("Mesmo trajeto inverso")
                    } else {
                        route.outboundStops.reversed().forEachIndexed { idx, stop ->
                            add("Volta ${idx + 1}: ${shortCityName(stop.name)}")
                        }
                    }
                } else {
                    route.returnStops.forEachIndexed { idx, stop ->
                        add("Volta ${idx + 1}: ${shortCityName(stop.name)}")
                    }
                }
                add("Chegada: ${shortCityName(origin.name)}")
            }
            LegSequenceRow(
                legTitle = "VOLTA",
                legColor = ColorReturn,
                nodes = returnNodes
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegSequenceRow(
    legTitle: String,
    legColor: Color,
    nodes: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(legColor.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = legTitle,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = legColor
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            nodes.forEachIndexed { idx, nodeLabel ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = nodeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (idx == 0 || idx == nodes.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (idx < nodes.lastIndex) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = legColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaceAutocompleteField(
    label: String,
    placeholder: String,
    value: String,
    isConfirmed: Boolean,
    resetKey: Any?,
    onValueChange: (String) -> Unit,
    onPlaceSelected: (RoutePoint) -> Unit,
    leadingIcon: @Composable () -> Unit,
    trailingAddAction: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    var suggestions by remember(resetKey) { mutableStateOf<List<RoutePoint>>(emptyList()) }
    var isSearching by remember(resetKey) { mutableStateOf(false) }
    var userHasTyped by remember(resetKey) { mutableStateOf(false) }

    // ONLY search when the user actively edited this field and hasn't confirmed a location yet
    LaunchedEffect(value, userHasTyped, isConfirmed) {
        if (!userHasTyped || isConfirmed) {
            suggestions = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        val query = value.trim()
        if (query.length < 3) {
            suggestions = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        delay(420)
        isSearching = true
        suggestions = TripRouteClient.searchPlaces(query)
        isSearching = false
    }

    // Keep field + suggestion list scrolled cleanly above the keyboard whenever results appear
    LaunchedEffect(suggestions.size) {
        if (suggestions.isNotEmpty()) {
            delay(80)
            bringIntoViewRequester.bringIntoView()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { updated ->
                userHasTyped = true
                onValueChange(updated)
            },
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            },
            placeholder = {
                Text(
                    text = placeholder,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = leadingIcon,
            trailingIcon = {
                when {
                    isSearching -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    trailingAddAction != null -> IconButton(onClick = {
                        userHasTyped = false
                        suggestions = emptyList()
                        trailingAddAction()
                        focusManager.clearFocus()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Adicionar parada",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    value.isNotBlank() -> IconButton(onClick = {
                        userHasTyped = false
                        suggestions = emptyList()
                        onValueChange("")
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Limpar",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        scope.launch {
                            delay(280)
                            bringIntoViewRequester.bringIntoView()
                        }
                    }
                }
        )

        if (suggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            ) {
                suggestions.forEachIndexed { idx, place ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                userHasTyped = false
                                suggestions = emptyList()
                                onPlaceSelected(place)
                                focusManager.clearFocus()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = place.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (place.subtitle.isNotBlank()) {
                                Text(
                                    text = place.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (idx < suggestions.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteStopRow(
    badgeLabel: String,
    badgeColor: Color,
    point: RoutePoint,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(badgeColor)
                .padding(horizontal = 7.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                softWrap = false
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = point.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (point.subtitle.isNotBlank()) {
                Text(
                    text = point.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (canMoveUp) {
            IconButton(onClick = onMoveUp, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir", modifier = Modifier.size(16.dp))
            }
        }
        if (canMoveDown) {
            IconButton(onClick = onMoveDown, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Descer", modifier = Modifier.size(16.dp))
            }
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Remover parada",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RouteMetricTile(
    label: String,
    accentColor: Color,
    distance: String,
    duration: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = distance,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = duration,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun MapLegendLine(color: Color, dashed: Boolean, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dashed) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 6.dp, height = 3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(color)
                )
                Box(
                    modifier = Modifier
                        .size(width = 6.dp, height = 3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(color)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(width = 14.dp, height = 3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun MapLibreTripMapView(
    route: TripRoute,
    viewFilter: RouteViewFilter,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDark = LocalRumoDarkTheme.current
    val styleUrl = if (isDark) STYLE_OPENFREEMAP_DARK else STYLE_OPENFREEMAP_LIGHT

    val latestRoute by rememberUpdatedState(route)
    val latestFilter by rememberUpdatedState(viewFilter)
    val latestIsDark by rememberUpdatedState(isDark)

    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyleUrl by remember { mutableStateOf<String?>(null) }
    var is3DTilt by remember { mutableStateOf(false) }
    var selectedPinInfo by remember { mutableStateOf<String?>(null) }

    val mapView = remember {
        runCatching { MapLibre.getInstance(context.applicationContext) }
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
        MapView(context, options).apply {
            onCreate(null)
            setOnTouchListener { v, event ->
                val active = event.action != MotionEvent.ACTION_UP && event.action != MotionEvent.ACTION_CANCEL
                v.parent?.requestDisallowInterceptTouchEvent(active)
                false
            }
            getMapAsync { map ->
                map.uiSettings.apply {
                    isRotateGesturesEnabled = true
                    isTiltGesturesEnabled = true
                    isCompassEnabled = false
                    isLogoEnabled = false
                    isAttributionEnabled = true
                }
                map.addOnMapClickListener { latLng ->
                    val screenPt = map.projection.toScreenLocation(latLng)
                    val features = map.queryRenderedFeatures(screenPt, LAYER_PINS)
                    selectedPinInfo = features.firstOrNull()?.getStringProperty("title")
                    features.isNotEmpty()
                }
                mapInstance = map
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        val state = lifecycleOwner.lifecycle.currentState
        if (state.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (state.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Load or switch OpenFreeMap style when map becomes ready or Light/Dark theme changes
    LaunchedEffect(mapInstance, styleUrl) {
        val map = mapInstance ?: return@LaunchedEffect
        if (loadedStyleUrl != styleUrl) {
            loadedStyleUrl = styleUrl
            map.setStyle(Style.Builder().fromUri(styleUrl)) { style ->
                applyRouteOverlays(context, style, latestRoute, latestFilter, latestIsDark)
                frameCameraForRoute(map, latestRoute, latestFilter, is3DTilt, animate = false)
            }
        }
    }

    // Update GeoJSON route & pins smoothly when route or Ida/Volta filter changes
    LaunchedEffect(mapInstance, route, viewFilter, isDark) {
        val map = mapInstance ?: return@LaunchedEffect
        val style = map.style ?: return@LaunchedEffect
        if (style.isFullyLoaded && loadedStyleUrl == styleUrl) {
            selectedPinInfo = null
            applyRouteOverlays(context, style, route, viewFilter, isDark)
            frameCameraForRoute(map, route, viewFilter, is3DTilt, animate = true)
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        // Sleek 3D / 2D camera pitch toggle (highlights OpenFreeMap Liberty's 3D buildings!)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            shadowElevation = 3.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable {
                    val nextTilt = !is3DTilt
                    is3DTilt = nextTilt
                    mapInstance?.let { map ->
                        val current = map.cameraPosition
                        val updated = CameraPosition.Builder(current)
                            .tilt(if (nextTilt) 48.0 else 0.0)
                            .build()
                        map.animateCamera(CameraUpdateFactory.newCameraPosition(updated), 450)
                    }
                }
        ) {
            Text(
                text = if (is3DTilt) "2D" else "3D",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
            )
        }

        // Pin tap info banner
        if (!selectedPinInfo.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clickable { selectedPinInfo = null }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = selectedPinInfo.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Fechar",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private fun applyRouteOverlays(
    context: Context,
    style: Style,
    route: TripRoute,
    viewFilter: RouteViewFilter,
    isDark: Boolean
) {
    val showOutbound = viewFilter != RouteViewFilter.RETURN
    val showReturn = route.isRoundTrip && (
        viewFilter == RouteViewFilter.RETURN ||
            (viewFilter == RouteViewFilter.ALL && !route.sameReturnRoute && route.returnStops.isNotEmpty())
        )

    // 1. Outbound route GeoJSON
    val outboundPoints = if (showOutbound) {
        route.outboundPolyline
            ?.let { TripRouteClient.decodePolyline(it) }
            .orEmpty()
            .map { (lat, lon) -> Point.fromLngLat(lon, lat) }
    } else emptyList()
    val outboundFc = if (outboundPoints.size >= 2) {
        FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(outboundPoints)))
    } else {
        FeatureCollection.fromFeatures(emptyList())
    }

    // 2. Return route GeoJSON (uses returnPolyline, falling back to outboundPolyline when viewing "Só Volta" on same-path round trips)
    val returnEncoded = route.returnPolyline ?: if (viewFilter == RouteViewFilter.RETURN) route.outboundPolyline else null
    val returnPoints = if (showReturn) {
        returnEncoded
            ?.let { TripRouteClient.decodePolyline(it) }
            .orEmpty()
            .map { (lat, lon) -> Point.fromLngLat(lon, lat) }
    } else emptyList()
    val returnFc = if (returnPoints.size >= 2) {
        FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(returnPoints)))
    } else {
        FeatureCollection.fromFeatures(emptyList())
    }

    // 3. Readable labeled pill markers registered directly in MapLibre style
    val pinFeatures = mutableListOf<Feature>()
    fun registerPin(
        point: RoutePoint?,
        iconId: String,
        tagText: String,
        titlePrefix: String,
        argb: Int
    ) {
        if (point == null || !point.hasCoordinates) return
        val cityShort = shortCityName(point.name)
        style.addImage(iconId, createLabeledPinBitmap(context, tagText, cityShort, argb, isDark))
        val feature = Feature.fromGeometry(Point.fromLngLat(point.longitude!!, point.latitude!!))
        feature.addStringProperty("icon", iconId)
        val fullDetail = if (point.subtitle.isNotBlank()) "${point.name} · ${point.subtitle}" else point.name
        feature.addStringProperty("title", "$titlePrefix: $fullDetail")
        pinFeatures += feature
    }

    if (viewFilter == RouteViewFilter.RETURN) {
        registerPin(route.destination, "rumo-pin-ret-start", "Saída", "Saída da volta", 0xFFDC2626.toInt())
        route.effectiveReturnStops.forEachIndexed { idx, stop ->
            registerPin(stop, "rumo-pin-ret-stop-$idx", "Volta ${idx + 1}", "Parada da volta ${idx + 1}", 0xFF7C3AED.toInt())
        }
        registerPin(route.origin, "rumo-pin-ret-end", "Chegada", "Chegada (Partida)", 0xFF0F766E.toInt())
    } else {
        registerPin(route.origin, "rumo-pin-origin", "Partida", "Partida", 0xFF0F766E.toInt())
        route.outboundStops.forEachIndexed { idx, stop ->
            registerPin(stop, "rumo-pin-out-$idx", "Ida ${idx + 1}", "Parada da ida ${idx + 1}", 0xFF0D9488.toInt())
        }
        registerPin(route.destination, "rumo-pin-dest", "Destino", "Destino", 0xFFDC2626.toInt())
        if (viewFilter == RouteViewFilter.ALL && route.isRoundTrip && !route.sameReturnRoute) {
            route.returnStops.forEachIndexed { idx, stop ->
                registerPin(stop, "rumo-pin-ret-$idx", "Volta ${idx + 1}", "Parada da volta ${idx + 1}", 0xFF7C3AED.toInt())
            }
        }
    }
    val pinsFc = FeatureCollection.fromFeatures(pinFeatures)

    fun upsertSource(id: String, fc: FeatureCollection) {
        val existing = style.getSourceAs<GeoJsonSource>(id)
        if (existing != null) {
            existing.setGeoJson(fc)
        } else {
            style.addSource(GeoJsonSource(id, fc))
        }
    }
    upsertSource(SOURCE_OUTBOUND, outboundFc)
    upsertSource(SOURCE_RETURN, returnFc)
    upsertSource(SOURCE_PINS, pinsFc)

    val casingColor = if (isDark) "#0F172A" else "#FFFFFF"
    val outboundCoreColor = if (isDark) "#2DD4BF" else "#0F766E"
    val returnCoreColor = if (isDark) "#A78BFA" else "#7C3AED"

    // Add layers once (order: return casing -> return core -> outbound casing -> outbound core -> pins)
    if (style.getLayer(LAYER_RETURN_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_RETURN_CASING, SOURCE_RETURN).withProperties(
                PropertyFactory.lineColor(casingColor),
                PropertyFactory.lineWidth(8.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_RETURN_CORE) == null) {
        style.addLayer(
            LineLayer(LAYER_RETURN_CORE, SOURCE_RETURN).withProperties(
                PropertyFactory.lineColor(returnCoreColor),
                PropertyFactory.lineWidth(5.0f),
                PropertyFactory.lineDasharray(arrayOf(2.2f, 1.5f)),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_OUTBOUND_CASING) == null) {
        style.addLayer(
            LineLayer(LAYER_OUTBOUND_CASING, SOURCE_OUTBOUND).withProperties(
                PropertyFactory.lineColor(casingColor),
                PropertyFactory.lineWidth(9.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_OUTBOUND_CORE) == null) {
        style.addLayer(
            LineLayer(LAYER_OUTBOUND_CORE, SOURCE_OUTBOUND).withProperties(
                PropertyFactory.lineColor(outboundCoreColor),
                PropertyFactory.lineWidth(5.5f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }
    if (style.getLayer(LAYER_PINS) == null) {
        style.addLayer(
            SymbolLayer(LAYER_PINS, SOURCE_PINS).withProperties(
                PropertyFactory.iconImage(Expression.get("icon")),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true)
            )
        )
    }
}

private fun frameCameraForRoute(
    map: MapLibreMap,
    route: TripRoute,
    viewFilter: RouteViewFilter,
    is3DTilt: Boolean,
    animate: Boolean
) {
    val allLatLngs = mutableListOf<LatLng>()

    if (viewFilter != RouteViewFilter.RETURN) {
        route.outboundPolyline
            ?.let { TripRouteClient.decodePolyline(it) }
            .orEmpty()
            .forEach { (lat, lon) -> allLatLngs += LatLng(lat, lon) }
    }

    if (route.isRoundTrip && viewFilter != RouteViewFilter.OUTBOUND) {
        val retPoly = route.returnPolyline ?: if (viewFilter == RouteViewFilter.RETURN) route.outboundPolyline else null
        retPoly
            ?.let { TripRouteClient.decodePolyline(it) }
            .orEmpty()
            .forEach { (lat, lon) -> allLatLngs += LatLng(lat, lon) }
    }

    listOfNotNull(route.origin, route.destination)
        .plus(if (viewFilter != RouteViewFilter.RETURN) route.outboundStops else emptyList())
        .plus(if (route.isRoundTrip && viewFilter != RouteViewFilter.OUTBOUND) route.effectiveReturnStops else emptyList())
        .filter { it.hasCoordinates }
        .forEach { p -> allLatLngs += LatLng(p.latitude!!, p.longitude!!) }

    if (allLatLngs.isEmpty()) return

    val update = if (allLatLngs.size >= 2) {
        val bounds = LatLngBounds.Builder().includes(allLatLngs).build()
        if (bounds.latitudeSpan < 1e-4 && bounds.longitudeSpan < 1e-4) {
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(allLatLngs.first())
                    .zoom(11.5)
                    .tilt(if (is3DTilt) 48.0 else 0.0)
                    .build()
            )
        } else {
            CameraUpdateFactory.newLatLngBounds(bounds, 108)
        }
    } else {
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(allLatLngs.first())
                .zoom(11.5)
                .tilt(if (is3DTilt) 48.0 else 0.0)
                .build()
        )
    }

    if (animate) {
        map.animateCamera(update, 650)
    } else {
        map.moveCamera(update)
    }
}

private fun shortCityName(raw: String): String {
    val clean = raw.substringBefore(",").trim()
    return if (clean.length > 13) clean.take(12).trimEnd() + "…" else clean
}

/**
 * Renders a modern readable map capsule marker:
 * [Tag badge (e.g. "Partida" / "Ida 1" / "Volta 1" / "Destino")] + City name + pointer dot.
 */
private fun createLabeledPinBitmap(
    context: Context,
    tagText: String,
    cityText: String,
    accentColor: Int,
    isDark: Boolean
): Bitmap {
    val d = context.resources.displayMetrics.density

    val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 10.5f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val cityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDark) android.graphics.Color.WHITE else 0xFF111827.toInt()
        textSize = 11f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    val tagPadH = 6f * d
    val tagW = tagPaint.measureText(tagText) + tagPadH * 2f
    val cityW = cityPaint.measureText(cityText)
    val outerPadL = 4f * d
    val gap = 5f * d
    val outerPadR = 8f * d
    val pillH = 26f * d
    val pillW = outerPadL + tagW + gap + cityW + outerPadR
    val pointerGap = 4f * d
    val dotR = 4.5f * d
    val shadowPad = 3f * d

    val totalW = (pillW + shadowPad * 2f).toInt().coerceAtLeast(48)
    val totalH = (pillH + pointerGap + dotR * 2f + shadowPad * 2f).toInt().coerceAtLeast(40)

    val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val pillRect = RectF(shadowPad, shadowPad, shadowPad + pillW, shadowPad + pillH)
    val corner = pillH / 2f

    // Soft drop shadow behind pill
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x35000000
        style = Paint.Style.FILL
    }
    val shadowRect = RectF(pillRect.left, pillRect.top + 1.5f * d, pillRect.right, pillRect.bottom + 1.5f * d)
    canvas.drawRoundRect(shadowRect, corner, corner, shadowPaint)

    // Pill background
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDark) 0xF21E293B.toInt() else 0xF8FFFFFF.toInt()
        style = Paint.Style.FILL
    }
    canvas.drawRoundRect(pillRect, corner, corner, bgPaint)

    // Subtle colored outline
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * d
    }
    canvas.drawRoundRect(pillRect, corner, corner, strokePaint)

    // Left colored tag pill
    val tagMargin = 3.5f * d
    val tagRect = RectF(
        pillRect.left + outerPadL,
        pillRect.top + tagMargin,
        pillRect.left + outerPadL + tagW,
        pillRect.bottom - tagMargin
    )
    val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    canvas.drawRoundRect(tagRect, tagRect.height() / 2f, tagRect.height() / 2f, tagBgPaint)

    // Tag text
    val tagTextX = tagRect.left + tagPadH
    val tagTextY = tagRect.centerY() - (tagPaint.descent() + tagPaint.ascent()) / 2f
    canvas.drawText(tagText, tagTextX, tagTextY, tagPaint)

    // City text
    val cityTextX = tagRect.right + gap
    val cityTextY = pillRect.centerY() - (cityPaint.descent() + cityPaint.ascent()) / 2f
    canvas.drawText(cityText, cityTextX, cityTextY, cityPaint)

    // Anchor pin dot centered at bottom
    val dotCx = totalW / 2f
    val dotCy = pillRect.bottom + pointerGap + dotR
    val dotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    canvas.drawCircle(dotCx, dotCy, dotR + 1.8f * d, dotOuter)
    val dotInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(dotCx, dotCy, dotR, dotInner)

    return bmp
}
