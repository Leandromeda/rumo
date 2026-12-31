package com.leandromeda.rumo.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.SyncStatus
import com.leandromeda.rumo.ui.components.AppUpdateDialog
import com.leandromeda.rumo.ui.help.HelpContent
import com.leandromeda.rumo.ui.help.HelpScreen
import com.leandromeda.rumo.ui.help.InteractiveTutorialOverlay
import com.leandromeda.rumo.ui.help.TutorialTarget
import com.leandromeda.rumo.ui.screens.AddEditExpenseScreen
import com.leandromeda.rumo.ui.screens.SettingsScreen
import com.leandromeda.rumo.ui.screens.SyncHubScreen
import com.leandromeda.rumo.ui.screens.TripDetailScreen
import com.leandromeda.rumo.ui.screens.TripsListScreen
import com.leandromeda.rumo.ui.viewmodel.RumoViewModel
import com.leandromeda.rumo.ui.viewmodel.TripDetailState
import com.leandromeda.rumo.update.AppUpdateState

private object Routes {
    const val TRIPS = "trips"
    const val TRIP_DETAIL = "trip/{tripId}"
    const val ADD_EXPENSE = "trip/{tripId}/expense/new"
    const val EDIT_EXPENSE = "trip/{tripId}/expense/{expenseId}"
    const val SYNC_HUB = "sync/{tripId}"
    const val SETTINGS = "settings"
    const val HELP = "help"

    fun tripDetail(tripId: String) = "trip/$tripId"
    fun addExpense(tripId: String) = "trip/$tripId/expense/new"
    fun editExpense(tripId: String, expenseId: String) = "trip/$tripId/expense/$expenseId"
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
    val savedExpenseHighlight by viewModel.savedExpenseHighlight.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsState()

    val availableUpdate = when (val st = updateState) {
        is AppUpdateState.Available -> st.info
        is AppUpdateState.Downloading -> st.info
        is AppUpdateState.ReadyToInstall -> st.info
        else -> null
    }

    var joinError by remember { mutableStateOf<String?>(null) }
    var tutorialStepIndex by remember { mutableStateOf<Int?>(null) }
    var forcedTutorialTab by remember { mutableStateOf<Int?>(null) }
    var createTripTrigger by remember { mutableIntStateOf(0) }

    fun navigateSingleTop(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.TRIPS) { inclusive = false }
            launchSingleTop = true
        }
    }

    // Drive live app screens as the user advances through the interactive tutorial
    LaunchedEffect(tutorialStepIndex) {
        val idx = tutorialStepIndex ?: run {
            forcedTutorialTab = null
            return@LaunchedEffect
        }
        val step = HelpContent.interactiveTutorialSteps.getOrNull(idx) ?: return@LaunchedEffect
        val firstTripId = trips.firstOrNull()?.trip?.id
        when (step.target) {
            TutorialTarget.TRIPS_HOME,
            TutorialTarget.CREATE_TRIP_GUIDE -> {
                forcedTutorialTab = null
                navController.popBackStack(Routes.TRIPS, inclusive = false)
            }
            TutorialTarget.TRIP_EXPENSES -> {
                forcedTutorialTab = 0
                if (firstTripId != null) {
                    navigateSingleTop(Routes.tripDetail(firstTripId))
                } else {
                    navController.popBackStack(Routes.TRIPS, inclusive = false)
                }
            }
            TutorialTarget.ADD_EXPENSE_RECEIPT -> {
                forcedTutorialTab = null
                if (firstTripId != null) {
                    navigateSingleTop(Routes.addExpense(firstTripId))
                } else {
                    navController.popBackStack(Routes.TRIPS, inclusive = false)
                }
            }
            TutorialTarget.TRIP_SETTLEMENTS -> {
                forcedTutorialTab = 1
                if (firstTripId != null) {
                    navigateSingleTop(Routes.tripDetail(firstTripId))
                } else {
                    navController.popBackStack(Routes.TRIPS, inclusive = false)
                }
            }
            TutorialTarget.SYNC_HUB -> {
                forcedTutorialTab = null
                if (firstTripId != null) {
                    navigateSingleTop(Routes.syncHub(firstTripId))
                } else {
                    navController.popBackStack(Routes.TRIPS, inclusive = false)
                }
            }
            TutorialTarget.SETTINGS_OVERVIEW -> {
                forcedTutorialTab = null
                navigateSingleTop(Routes.SETTINGS)
            }
        }
    }

    fun startInteractiveTutorial() {
        tutorialStepIndex = 0
    }

    fun finishInteractiveTutorial() {
        tutorialStepIndex = null
        forcedTutorialTab = null
        navController.popBackStack(Routes.TRIPS, inclusive = false)
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                    availableUpdate = availableUpdate,
                    onOpenUpdateClick = viewModel::openUpdateDialog,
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
                    onOpenHelp = {
                        navController.navigate(Routes.HELP)
                    },
                    onStartTutorial = ::startInteractiveTutorial,
                    onOpenSettings = {
                        navController.navigate(Routes.SETTINGS)
                    },
                    openCreateDialogTrigger = createTripTrigger
                )
            }

            composable(
                route = Routes.TRIP_DETAIL,
                arguments = listOf(navArgument("tripId") { type = NavType.StringType })
            ) { entry ->
                val tripId = entry.arguments?.getString("tripId") ?: return@composable
                val detailFlow = remember(tripId) { viewModel.observeTripDetail(tripId) }
                val detailState by detailFlow.collectAsState(initial = TripDetailState())
                val activeHighlight = savedExpenseHighlight?.takeIf { it.tripId == tripId }
                val canEditTrip = detailState.trip?.let { trip ->
                    com.leandromeda.rumo.domain.model.ExpensePermissions.canEditTripDetails(
                        trip = trip,
                        localDeviceId = preferences.deviceId
                    )
                } ?: false

                TripDetailScreen(
                    state = detailState,
                    savedExpenseHighlight = activeHighlight,
                    localDeviceId = preferences.deviceId,
                    canEditTrip = canEditTrip,
                    onEditTripDetails = { name, destination, currency ->
                        viewModel.updateTripDetails(tripId, name, destination, currency)
                    },
                    onSaveRoute = { route ->
                        viewModel.updateTripRoute(tripId, route)
                    },
                    onRecordSettlement = { fromId, toId, amountCents, note ->
                        viewModel.recordSettlement(tripId, fromId, toId, amountCents, note)
                    },
                    onRecordFullSettlement = { transfers, note ->
                        viewModel.recordFullSettlement(tripId, transfers, note)
                    },
                    onDeleteSettlement = { settlementId ->
                        viewModel.deleteSettlement(tripId, settlementId)
                    },
                    onClearSavedHighlight = viewModel::clearSavedExpenseHighlight,
                    onBack = { navController.popBackStack() },
                    onOpenSyncHub = { navController.navigate(Routes.syncHub(tripId)) },
                    onDeleteTrip = {
                        viewModel.deleteTrip(tripId) {
                            navController.popBackStack(Routes.TRIPS, inclusive = false)
                        }
                    },
                    onAddExpenseClick = {
                        navController.navigate(Routes.addExpense(tripId))
                    },
                    onEditExpenseClick = { expenseId ->
                        navController.navigate(Routes.editExpense(tripId, expenseId))
                    },
                    onAddParticipant = { name -> viewModel.addParticipant(tripId, name) },
                    onRemoveParticipant = { pid -> viewModel.removeParticipant(tripId, pid) },
                    onSetCurrentUser = { pid -> viewModel.setCurrentUser(tripId, pid) },
                    forcedTab = forcedTutorialTab
                )
            }

            composable(
                route = Routes.ADD_EXPENSE,
                arguments = listOf(navArgument("tripId") { type = NavType.StringType })
            ) { entry ->
                val tripId = entry.arguments?.getString("tripId") ?: return@composable
                val detailFlow = remember(tripId) { viewModel.observeTripDetail(tripId) }
                val detailState by detailFlow.collectAsState(initial = TripDetailState())
                val trip = detailState.trip ?: return@composable

                AddEditExpenseScreen(
                    currencyCode = trip.currencyCode,
                    participants = detailState.participants,
                    editingExpenseId = null,
                    editingExpense = null,
                    tripRoute = trip.route,
                    defaultFuelType = preferences.lastFuelType,
                    defaultFuelPriceText = preferences.lastFuelPriceText,
                    defaultVehicleAutonomyText = preferences.lastVehicleAutonomyText,
                    defaultVehicleName = preferences.lastVehicleName,
                    onSaveFuelDefaults = viewModel::saveFuelCalculatorDefaults,
                    onBack = { navController.popBackStack() },
                    onSave = { id, title, amount, cat, vis, payer, splits, notes, spentAt, receiptPath, receiptUrl, receiptItems, fuelLog ->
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
                            spentAt = spentAt,
                            receiptImagePath = receiptPath,
                            receiptUrl = receiptUrl,
                            receiptItems = receiptItems,
                            fuelLog = fuelLog
                        )
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = Routes.EDIT_EXPENSE,
                arguments = listOf(
                    navArgument("tripId") { type = NavType.StringType },
                    navArgument("expenseId") { type = NavType.StringType }
                )
            ) { entry ->
                val tripId = entry.arguments?.getString("tripId") ?: return@composable
                val expenseId = entry.arguments?.getString("expenseId") ?: return@composable
                val detailFlow = remember(tripId) { viewModel.observeTripDetail(tripId) }
                val detailState by detailFlow.collectAsState(initial = TripDetailState())
                val trip = detailState.trip ?: return@composable
                val editingExpense = detailState.expenses.firstOrNull { it.id == expenseId }
                val canEdit = editingExpense == null ||
                    com.leandromeda.rumo.domain.model.ExpensePermissions.canEditOrDelete(
                        expense = editingExpense,
                        trip = trip,
                        localDeviceId = preferences.deviceId
                    )

                AddEditExpenseScreen(
                    currencyCode = trip.currencyCode,
                    participants = detailState.participants,
                    editingExpenseId = expenseId,
                    editingExpense = editingExpense,
                    tripRoute = trip.route,
                    defaultFuelType = preferences.lastFuelType,
                    defaultFuelPriceText = preferences.lastFuelPriceText,
                    defaultVehicleAutonomyText = preferences.lastVehicleAutonomyText,
                    defaultVehicleName = preferences.lastVehicleName,
                    onSaveFuelDefaults = viewModel::saveFuelCalculatorDefaults,
                    canEdit = canEdit,
                    onBack = { navController.popBackStack() },
                    onSave = { id, title, amount, cat, vis, payer, splits, notes, spentAt, receiptPath, receiptUrl, receiptItems, fuelLog ->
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
                            spentAt = spentAt,
                            receiptImagePath = receiptPath,
                            receiptUrl = receiptUrl,
                            receiptItems = receiptItems,
                            fuelLog = fuelLog
                        )
                        navController.popBackStack()
                    },
                    onDelete = { expense ->
                        viewModel.deleteExpense(
                            tripId = tripId,
                            expenseId = expense.id,
                            wasShared = expense.visibility == ExpenseVisibility.SHARED
                        )
                        navController.popBackStack()
                    }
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
                    updateState = updateState,
                    onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                    onOpenUpdateDialog = viewModel::openUpdateDialog,
                    onBack = { navController.popBackStack() },
                    onOpenHelp = { navController.navigate(Routes.HELP) },
                    onStartTutorial = ::startInteractiveTutorial,
                    onSaveDisplayName = viewModel::setUserDisplayName,
                    onSavePixKey = viewModel::setUserPixKey,
                    onSelectTheme = viewModel::setThemeMode,
                    onSaveRelayUrl = viewModel::setRelayServerUrl,
                    onToggleAutoSync = viewModel::setAutoInternetSync,
                    onToggleSyncReceiptImages = viewModel::setSyncReceiptImages
                )
            }

            composable(Routes.HELP) {
                HelpScreen(
                    onBack = { navController.popBackStack() },
                    onStartInteractiveTutorial = ::startInteractiveTutorial
                )
            }
        }

        if (showUpdateDialog) {
            AppUpdateDialog(
                state = updateState,
                onStartDownload = viewModel::downloadAndInstallUpdate,
                onInstallReadyApk = viewModel::installReadyApk,
                onDismiss = viewModel::dismissUpdateDialog
            )
        }

        InteractiveTutorialOverlay(
            stepIndex = tutorialStepIndex,
            hasAnyTrip = trips.isNotEmpty(),
            onPrevious = {
                tutorialStepIndex = tutorialStepIndex?.let { (it - 1).coerceAtLeast(0) }
            },
            onNext = {
                val current = tutorialStepIndex ?: return@InteractiveTutorialOverlay
                if (current < HelpContent.interactiveTutorialSteps.lastIndex) {
                    tutorialStepIndex = current + 1
                } else {
                    finishInteractiveTutorial()
                }
            },
            onDismiss = ::finishInteractiveTutorial,
            onLaunchCreateTripNow = {
                tutorialStepIndex = null
                forcedTutorialTab = null
                navController.popBackStack(Routes.TRIPS, inclusive = false)
                createTripTrigger++
            }
        )
    }
}
