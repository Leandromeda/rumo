package com.leandromeda.rumo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.SyncStatus
import com.leandromeda.rumo.ui.screens.SettingsScreen
import com.leandromeda.rumo.ui.screens.SyncHubScreen
import com.leandromeda.rumo.ui.screens.TripDetailScreen
import com.leandromeda.rumo.ui.screens.TripsListScreen
import com.leandromeda.rumo.ui.viewmodel.RumoViewModel
import com.leandromeda.rumo.ui.viewmodel.TripDetailState

private object Routes {
    const val TRIPS = "trips"
    const val TRIP_DETAIL = "trip/{tripId}"
    const val SYNC_HUB = "sync/{tripId}"
    const val SETTINGS = "settings"

    fun tripDetail(tripId: String) = "trip/$tripId"
    fun syncHub(tripId: String) = "sync/$tripId"
}

@Composable
fun RumoNavHost(viewModel: RumoViewModel) {
    val navController = rememberNavController()
    val trips by viewModel.tripOverviews.collectAsState()
    val preferences by viewModel.preferences.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val bluetoothPeers by viewModel.bluetoothPeers.collectAsState()
    val isBluetoothHosting by viewModel.isBluetoothHosting.collectAsState()
    val isBluetoothDiscovering by viewModel.isBluetoothDiscovering.collectAsState()

    var joinError by remember { mutableStateOf<String?>(null) }

    NavHost(
        navController = navController,
        startDestination = Routes.TRIPS
    ) {
        composable(Routes.TRIPS) {
            TripsListScreen(
                trips = trips,
                selfDisplayName = preferences.userDisplayName,
                isJoining = syncStatus is SyncStatus.InProgress,
                joinError = joinError,
                onOpenTrip = { tripId ->
                    navController.navigate(Routes.tripDetail(tripId))
                },
                onCreateTrip = { name, destination, currency, friends ->
                    viewModel.createTrip(name, destination, currency, friends) { createdId ->
                        navController.navigate(Routes.tripDetail(createdId))
                    }
                },
                onJoinTripByCode = { code, onSuccessDismiss ->
                    joinError = null
                    viewModel.joinTripByCode(code) { result ->
                        result.fold(
                            onSuccess = { trip ->
                                onSuccessDismiss()
                                navController.navigate(Routes.tripDetail(trip.id))
                            },
                            onFailure = { err ->
                                joinError = err.message ?: "Erro ao buscar viagem."
                            }
                        )
                    }
                },
                onOpenSettings = {
                    navController.navigate(Routes.SETTINGS)
                }
            )
        }

        composable(
            route = Routes.TRIP_DETAIL,
            arguments = listOf(navArgument("tripId") { type = NavType.StringType })
        ) { entry ->
            val tripId = entry.arguments?.getString("tripId") ?: return@composable
            val detailFlow = remember(tripId) { viewModel.observeTripDetail(tripId) }
            val detailState by detailFlow.collectAsState(initial = TripDetailState())

            TripDetailScreen(
                state = detailState,
                onBack = { navController.popBackStack() },
                onOpenSyncHub = { navController.navigate(Routes.syncHub(tripId)) },
                onDeleteTrip = {
                    viewModel.deleteTrip(tripId) {
                        navController.popBackStack(Routes.TRIPS, inclusive = false)
                    }
                },
                onSaveExpense = { id, title, amount, cat, vis, payer, splits, notes, spentAt ->
                    viewModel.saveExpense(
                        tripId = tripId,
                        expenseId = id,
                        title = title,
                        amountCents = amount,
                        category = cat,
                        visibility = vis,
                        paidByParticipantId = payer,
                        splitParticipantIds = splits,
                        notes = notes,
                        spentAt = spentAt
                    )
                },
                onDeleteExpense = { expense ->
                    viewModel.deleteExpense(
                        tripId = tripId,
                        expenseId = expense.id,
                        wasShared = expense.visibility == ExpenseVisibility.SHARED
                    )
                },
                onAddParticipant = { name -> viewModel.addParticipant(tripId, name) },
                onRemoveParticipant = { pid -> viewModel.removeParticipant(tripId, pid) },
                onSetCurrentUser = { pid -> viewModel.setCurrentUser(tripId, pid) }
            )
        }

        composable(
            route = Routes.SYNC_HUB,
            arguments = listOf(navArgument("tripId") { type = NavType.StringType })
        ) { entry ->
            val tripId = entry.arguments?.getString("tripId") ?: return@composable
            val detailFlow = remember(tripId) { viewModel.observeTripDetail(tripId) }
            val detailState by detailFlow.collectAsState(initial = TripDetailState())

            SyncHubScreen(
                trip = detailState.trip,
                syncStatus = syncStatus,
                autoInternetSync = preferences.autoInternetSync,
                bluetoothAvailable = viewModel.isBluetoothAvailable(),
                bluetoothPeers = bluetoothPeers,
                isBluetoothHosting = isBluetoothHosting,
                isBluetoothDiscovering = isBluetoothDiscovering,
                onBack = { navController.popBackStack() },
                onToggleAutoSync = viewModel::setAutoInternetSync,
                onSyncInternetNow = { viewModel.syncOverInternet(tripId) },
                onRefreshBluetoothPeers = viewModel::refreshBluetoothPeers,
                onStartBluetoothDiscovery = viewModel::startBluetoothDiscovery,
                onStopBluetoothDiscovery = viewModel::stopBluetoothDiscovery,
                onStartBluetoothHost = { viewModel.startBluetoothHost() },
                onStopBluetoothHost = viewModel::stopBluetoothHost,
                onConnectBluetoothPeer = { peer -> viewModel.connectAndSyncBluetooth(tripId, peer) },
                onClearStatus = viewModel::clearSyncStatus
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                preferences = preferences,
                onBack = { navController.popBackStack() },
                onSaveDisplayName = viewModel::setUserDisplayName,
                onSelectTheme = viewModel::setThemeMode,
                onSaveRelayUrl = viewModel::setRelayServerUrl,
                onToggleAutoSync = viewModel::setAutoInternetSync
            )
        }
    }
}
