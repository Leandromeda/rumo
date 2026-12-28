package com.leandromeda.rumo

import android.app.Application
import com.leandromeda.rumo.data.local.PreferencesStore
import com.leandromeda.rumo.data.local.RumoDatabase
import com.leandromeda.rumo.data.repository.TripRepository
import com.leandromeda.rumo.sync.BluetoothSyncManager
import com.leandromeda.rumo.sync.InternetSyncClient
import org.maplibre.android.MapLibre

class AppContainer(application: Application) {
    val appContext: android.content.Context = application.applicationContext
    val database: RumoDatabase = RumoDatabase.getInstance(application)
    val preferencesStore: PreferencesStore = PreferencesStore(application)
    val internetSyncClient: InternetSyncClient = InternetSyncClient()
    val bluetoothSyncManager: BluetoothSyncManager = BluetoothSyncManager(application)
    val tripRepository: TripRepository = TripRepository(
        appContext = application,
        dao = database.rumoDao(),
        preferencesStore = preferencesStore,
        internetSyncClient = internetSyncClient,
        bluetoothSyncManager = bluetoothSyncManager
    )
}

class RumoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        runCatching { MapLibre.getInstance(this) }
        container = AppContainer(this)
    }
}
