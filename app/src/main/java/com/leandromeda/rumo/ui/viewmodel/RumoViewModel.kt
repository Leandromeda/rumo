package com.leandromeda.rumo.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.leandromeda.rumo.AppContainer
import com.leandromeda.rumo.data.local.AppPreferences
import com.leandromeda.rumo.data.local.PreferencesStore
import com.leandromeda.rumo.data.repository.TripRepository
import com.leandromeda.rumo.domain.logic.BalanceCalculator
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.domain.model.FuelExpenseLog
import com.leandromeda.rumo.domain.model.FuelType
import com.leandromeda.rumo.domain.model.Participant
import com.leandromeda.rumo.domain.model.SettlementRecord
import com.leandromeda.rumo.domain.model.SettlementTransfer
import com.leandromeda.rumo.domain.model.SyncStatus
import com.leandromeda.rumo.domain.model.SyncTransport
import com.leandromeda.rumo.domain.model.ThemeMode
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.domain.model.TripFinancialSummary
import com.leandromeda.rumo.domain.model.TripOverview
import com.leandromeda.rumo.sync.NearbyBluetoothPeer
import com.leandromeda.rumo.update.AppUpdateInfo
import com.leandromeda.rumo.update.AppUpdateManager
import com.leandromeda.rumo.update.AppUpdateState
import com.leandromeda.rumo.update.InstallLaunchResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class TripDetailState(
    val trip: Trip? = null,
    val participants: List<Participant> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val recordedSettlements: List<SettlementRecord> = emptyList(),
    val summary: TripFinancialSummary = TripFinancialSummary(
        sharedTotalCents = 0L,
        privateTotalCents = 0L,
        mySharedPaidCents = 0L,
        mySharedQuotaCents = 0L,
        myTotalTripCostCents = 0L,
        myNetBalanceCents = 0L,
        participantBalances = emptyList(),
        settlements = emptyList()
    )
)

data class SavedExpenseHighlight(
    val tripId: String,
    val expenseId: String,
    val token: Long
)

class RumoViewModel(
    private val appContext: Context,
    private val repository: TripRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    val tripOverviews: StateFlow<List<TripOverview>> =
        repository.observeTripOverviews()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<AppPreferences> = preferencesStore.state

    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _savedExpenseHighlight = MutableStateFlow<SavedExpenseHighlight?>(null)
    val savedExpenseHighlight: StateFlow<SavedExpenseHighlight?> = _savedExpenseHighlight.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    val bluetoothPeers: StateFlow<List<NearbyBluetoothPeer>> =
        repository.bluetoothSyncManager.peers

    val isBluetoothHosting: StateFlow<Boolean> =
        repository.bluetoothSyncManager.isHosting

    val isBluetoothDiscovering: StateFlow<Boolean> =
        repository.bluetoothSyncManager.isDiscovering

    private var bluetoothHostJob: Job? = null
    private var updateDownloadJob: Job? = null

    init {
        checkForUpdates(manual = false)
    }

    fun observeTripDetail(tripId: String): Flow<TripDetailState> {
        viewModelScope.launch {
            repository.ensureAtLeastOneParticipant(tripId)
        }
        return combine(
            repository.observeTrip(tripId),
            repository.observeParticipants(tripId),
            repository.observeExpenses(tripId),
            repository.observeSettlements(tripId)
        ) { trip, participants, expenses, settlements ->
            TripDetailState(
                trip = trip,
                participants = participants,
                expenses = expenses,
                recordedSettlements = settlements,
                summary = BalanceCalculator.computeTripSummary(participants, expenses, settlements)
            )
        }
    }

    fun createTrip(
        name: String,
        destination: String,
        currencyCode: String,
        friendNames: List<String>,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val trip = repository.createTrip(name, destination, currencyCode, friendNames)
            onCreated(trip.id)
            if (preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(trip.id) }
            }
        }
    }

    fun joinTripByCode(
        code: String,
        onResult: (Result<Trip>) -> Unit
    ) {
        viewModelScope.launch {
            _syncStatus.value = SyncStatus.InProgress(
                SyncTransport.INTERNET,
                "Buscando viagem criptografada..."
            )
            val result = repository.joinTripByInternetCode(code)
            result.fold(
                onSuccess = { trip ->
                    _syncStatus.value = SyncStatus.Success(
                        SyncTransport.INTERNET,
                        "Viagem \"${trip.name}\" sincronizada!",
                        System.currentTimeMillis()
                    )
                    if (preferences.value.autoInternetSync && preferences.value.userPixKey.isNotBlank()) {
                        launch { repository.syncTripOverInternet(trip.id) }
                    }
                },
                onFailure = { err ->
                    _syncStatus.value = SyncStatus.Error(
                        SyncTransport.INTERNET,
                        err.message ?: "Não foi possível entrar na viagem."
                    )
                }
            )
            onResult(result)
        }
    }

    fun updateTripDetails(
        tripId: String,
        name: String,
        destination: String,
        currencyCode: String
    ) {
        viewModelScope.launch {
            val updated = repository.updateTripDetails(tripId, name, destination, currencyCode)
            if (updated && preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun updateTripRoute(
        tripId: String,
        route: com.leandromeda.rumo.domain.model.TripRoute
    ) {
        viewModelScope.launch {
            val updated = repository.updateTripRoute(tripId, route)
            if (updated && preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun deleteTrip(tripId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteTrip(tripId)
            onDeleted()
        }
    }

    fun saveExpense(
        tripId: String,
        expenseId: String?,
        title: String,
        amountCents: Long,
        category: ExpenseCategory,
        visibility: ExpenseVisibility,
        paidByParticipantId: String,
        splitParticipantIds: List<String>,
        notes: String,
        spentAt: Long,
        receiptImagePath: String? = null,
        receiptUrl: String? = null,
        receiptItems: List<com.leandromeda.rumo.domain.model.ReceiptItem> = emptyList(),
        fuelLog: FuelExpenseLog? = null
    ) {
        viewModelScope.launch {
            val saved = repository.saveExpense(
                tripId = tripId,
                expenseId = expenseId,
                title = title,
                amountCents = amountCents,
                category = category,
                visibility = visibility,
                paidByParticipantId = paidByParticipantId,
                splitParticipantIds = splitParticipantIds,
                notes = notes,
                spentAt = spentAt,
                receiptImagePath = receiptImagePath,
                receiptUrl = receiptUrl,
                receiptItems = receiptItems,
                fuelLog = fuelLog
            )
            _savedExpenseHighlight.value = SavedExpenseHighlight(
                tripId = tripId,
                expenseId = saved.id,
                token = System.currentTimeMillis()
            )
            // Only shared expenses trigger automatic internet sync
            if (visibility == ExpenseVisibility.SHARED && preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun recordSettlement(
        tripId: String,
        fromParticipantId: String,
        toParticipantId: String,
        amountCents: Long,
        note: String = "PIX"
    ) {
        viewModelScope.launch {
            val created = repository.recordSettlement(
                tripId = tripId,
                fromParticipantId = fromParticipantId,
                toParticipantId = toParticipantId,
                amountCents = amountCents,
                note = note
            )
            if (created != null && preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun recordFullSettlement(
        tripId: String,
        transfers: List<SettlementTransfer>,
        note: String = "Acerto total"
    ) {
        viewModelScope.launch {
            val created = repository.recordFullSettlement(tripId, transfers, note)
            if (created.isNotEmpty() && preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun deleteSettlement(tripId: String, settlementId: String) {
        viewModelScope.launch {
            val deleted = repository.deleteSettlement(tripId, settlementId)
            if (deleted && preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun saveFuelCalculatorDefaults(
        fuelType: FuelType,
        priceText: String,
        autonomyText: String,
        vehicleName: String
    ) {
        preferencesStore.saveFuelCalculatorDefaults(fuelType, priceText, autonomyText, vehicleName)
    }

    fun clearSavedExpenseHighlight(token: Long) {
        if (_savedExpenseHighlight.value?.token == token) {
            _savedExpenseHighlight.value = null
        }
    }

    fun deleteExpense(tripId: String, expenseId: String, wasShared: Boolean) {
        viewModelScope.launch {
            repository.deleteExpense(tripId, expenseId)
            if (wasShared && preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun addParticipant(tripId: String, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addParticipant(tripId, name)
            if (preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun removeParticipant(tripId: String, participantId: String) {
        viewModelScope.launch {
            repository.removeParticipant(tripId, participantId)
            if (preferences.value.autoInternetSync) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun setCurrentUser(tripId: String, participantId: String) {
        viewModelScope.launch {
            repository.setCurrentUser(tripId, participantId)
            if (preferences.value.autoInternetSync && preferences.value.userPixKey.isNotBlank()) {
                launch { repository.syncTripOverInternet(tripId) }
            }
        }
    }

    fun syncOverInternet(tripId: String) {
        viewModelScope.launch {
            _syncStatus.value = SyncStatus.InProgress(
                SyncTransport.INTERNET,
                "Sincronizando gastos compartilhados..."
            )
            val result = repository.syncTripOverInternet(tripId)
            _syncStatus.value = result.fold(
                onSuccess = { stats ->
                    SyncStatus.Success(
                        SyncTransport.INTERNET,
                        "Internet (E2EE): ${stats.summaryPt()}",
                        System.currentTimeMillis()
                    )
                },
                onFailure = { err ->
                    SyncStatus.Error(
                        SyncTransport.INTERNET,
                        err.message ?: "Falha ao sincronizar via Internet."
                    )
                }
            )
        }
    }

    fun isBluetoothAvailable(): Boolean = repository.bluetoothSyncManager.isBluetoothAvailable()
    fun isBluetoothEnabled(): Boolean = repository.bluetoothSyncManager.isBluetoothEnabled()

    fun refreshBluetoothPeers() {
        repository.bluetoothSyncManager.refreshPairedDevices()
    }

    fun startBluetoothDiscovery() {
        repository.bluetoothSyncManager.startDiscovery()
    }

    fun stopBluetoothDiscovery() {
        repository.bluetoothSyncManager.stopDiscovery()
    }

    fun startBluetoothHost(onTripMerged: (String) -> Unit = {}) {
        bluetoothHostJob?.cancel()
        bluetoothHostJob = viewModelScope.launch {
            _syncStatus.value = SyncStatus.InProgress(
                SyncTransport.BLUETOOTH,
                "Aguardando conexão de um amigo via Bluetooth..."
            )
            val result = repository.hostBluetoothSync()
            _syncStatus.value = result.fold(
                onSuccess = { (tripId, stats) ->
                    if (tripId.isNotBlank()) onTripMerged(tripId)
                    SyncStatus.Success(
                        SyncTransport.BLUETOOTH,
                        "Bluetooth: ${stats.summaryPt()}",
                        System.currentTimeMillis()
                    )
                },
                onFailure = { err ->
                    SyncStatus.Error(
                        SyncTransport.BLUETOOTH,
                        err.message ?: "Falha ao receber via Bluetooth."
                    )
                }
            )
        }
    }

    fun stopBluetoothHost() {
        repository.bluetoothSyncManager.stopHosting()
        bluetoothHostJob?.cancel()
        if (_syncStatus.value is SyncStatus.InProgress) {
            _syncStatus.value = SyncStatus.Idle
        }
    }

    fun connectAndSyncBluetooth(tripId: String, peer: NearbyBluetoothPeer) {
        viewModelScope.launch {
            _syncStatus.value = SyncStatus.InProgress(
                SyncTransport.BLUETOOTH,
                "Conectando a ${peer.name}..."
            )
            val result = repository.connectAndSyncBluetooth(tripId, peer.address)
            _syncStatus.value = result.fold(
                onSuccess = { stats ->
                    SyncStatus.Success(
                        SyncTransport.BLUETOOTH,
                        "Bluetooth (${peer.name}): ${stats.summaryPt()}",
                        System.currentTimeMillis()
                    )
                },
                onFailure = { err ->
                    SyncStatus.Error(
                        SyncTransport.BLUETOOTH,
                        err.message ?: "Não foi possível conectar a ${peer.name}. Verifique se o amigo está em \"Aguardar amigo\"."
                    )
                }
            )
        }
    }

    fun clearSyncStatus() {
        _syncStatus.value = SyncStatus.Idle
    }

    fun completeOnboarding(name: String) {
        preferencesStore.completeOnboarding(name)
        viewModelScope.launch {
            repository.renameDefaultSelfParticipants(name)
        }
    }

    fun setUserDisplayName(name: String) {
        preferencesStore.setUserDisplayName(name)
        viewModelScope.launch {
            repository.renameDefaultSelfParticipants(name)
        }
    }

    fun setUserPixKey(pixKey: String) {
        val clean = pixKey.trim()
        preferencesStore.setUserPixKey(clean)
        viewModelScope.launch {
            val tripIds = repository.updateCurrentUserPixKey(clean)
            if (preferences.value.autoInternetSync) {
                tripIds.forEach { tripId ->
                    launch { repository.syncTripOverInternet(tripId) }
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) = preferencesStore.setThemeMode(mode)
    fun setRelayServerUrl(url: String) = preferencesStore.setRelayServerUrl(url)
    fun setAutoInternetSync(enabled: Boolean) = preferencesStore.setAutoInternetSync(enabled)

    fun setSyncReceiptImages(enabled: Boolean) {
        preferencesStore.setSyncReceiptImages(enabled)
        viewModelScope.launch {
            val creatorTripIds = repository.updateCreatorReceiptPhotoSync(enabled)
            if (preferences.value.autoInternetSync) {
                creatorTripIds.forEach { tripId ->
                    launch { repository.syncTripOverInternet(tripId) }
                }
            }
        }
    }

    fun checkForUpdates(manual: Boolean) {
        val current = _updateState.value
        if (current is AppUpdateState.Downloading || current is AppUpdateState.ReadyToInstall) {
            if (manual) _showUpdateDialog.value = true
            return
        }
        viewModelScope.launch {
            if (manual) {
                _updateState.value = AppUpdateState.Checking
            }
            AppUpdateManager.checkLatestRelease().fold(
                onSuccess = { info ->
                    if (info != null) {
                        _updateState.value = AppUpdateState.Available(info)
                        if (manual) {
                            _showUpdateDialog.value = true
                        }
                    } else if (manual) {
                        _updateState.value = AppUpdateState.UpToDate
                    }
                },
                onFailure = { err ->
                    if (manual) {
                        _updateState.value = AppUpdateState.Error(
                            message = err.message ?: "Não foi possível verificar atualizações."
                        )
                        _showUpdateDialog.value = true
                    }
                }
            )
        }
    }

    fun openUpdateDialog() {
        _showUpdateDialog.value = true
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
        if (_updateState.value is AppUpdateState.Error) {
            _updateState.value = AppUpdateState.Idle
        }
    }

    fun downloadAndInstallUpdate(info: AppUpdateInfo) {
        if (updateDownloadJob?.isActive == true) return
        _showUpdateDialog.value = true
        updateDownloadJob = viewModelScope.launch {
            _updateState.value = AppUpdateState.Downloading(info, 0L, info.apkSizeBytes)
            val result = AppUpdateManager.downloadUpdateApk(
                context = appContext,
                info = info,
                onProgress = { downloaded, total ->
                    _updateState.value = AppUpdateState.Downloading(info, downloaded, total)
                }
            )
            result.fold(
                onSuccess = { file ->
                    installReadyApk(info, file.absolutePath)
                },
                onFailure = { err ->
                    _updateState.value = AppUpdateState.Error(
                        message = err.message ?: "Falha ao baixar a atualização.",
                        fallbackUrl = info.releaseHtmlUrl
                    )
                }
            )
        }
    }

    fun installReadyApk(info: AppUpdateInfo, apkPath: String) {
        when (val result = AppUpdateManager.launchApkInstaller(appContext, File(apkPath))) {
            InstallLaunchResult.Launched -> {
                _updateState.value = AppUpdateState.ReadyToInstall(
                    info = info,
                    apkPath = apkPath,
                    needsPermission = false
                )
            }
            InstallLaunchResult.NeedsPermission -> {
                _updateState.value = AppUpdateState.ReadyToInstall(
                    info = info,
                    apkPath = apkPath,
                    needsPermission = true
                )
            }
            is InstallLaunchResult.Failed -> {
                _updateState.value = AppUpdateState.Error(
                    message = result.message,
                    fallbackUrl = info.releaseHtmlUrl
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        updateDownloadJob?.cancel()
        repository.bluetoothSyncManager.stopHosting()
        repository.bluetoothSyncManager.stopDiscovery()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RumoViewModel(
                        appContext = container.appContext,
                        repository = container.tripRepository,
                        preferencesStore = container.preferencesStore
                    ) as T
            }
    }
}
