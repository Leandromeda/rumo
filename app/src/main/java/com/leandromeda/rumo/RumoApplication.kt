package com.leandromeda.rumo

import android.app.Application
import com.leandromeda.rumo.data.local.PreferencesStore
import com.leandromeda.rumo.data.local.RumoDatabase
import com.leandromeda.rumo.data.repository.TripRepository
import com.leandromeda.rumo.sync.BluetoothSyncManager
import com.leandromeda.rumo.sync.InternetSyncClient
import org.osmdroid.config.Configuration
import java.io.File

class AppContainer(application: Application) {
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
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = "RumoAndroid/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"
        val osmBase = File(cacheDir, "osmdroid").apply { mkdirs() }
        val osmTiles = File(osmBase, "tiles").apply { mkdirs() }
        osmConfig.osmdroidBasePath = osmBase
        osmConfig.osmdroidTileCache = osmTiles
        container = AppContainer(this)
    }
}
