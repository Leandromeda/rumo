package com.leandromeda.rumo.sync

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.UUID

data class NearbyBluetoothPeer(
    val name: String,
    val address: String,
    val isPaired: Boolean
)

/**
 * Offline peer-to-peer Bluetooth Classic RFCOMM bidirectional sync manager.
 * Exchanges framed JSON [SyncTripPayload] snapshots directly between friends' Android phones
 * with zero internet connectivity required.
 */
class BluetoothSyncManager(private val context: Context) {

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter
    }

    private var activeServerSocket: BluetoothServerSocket? = null
    private var discoveryReceiver: BroadcastReceiver? = null

    private val _isHosting = MutableStateFlow(false)
    val isHosting: StateFlow<Boolean> = _isHosting.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _peers = MutableStateFlow<List<NearbyBluetoothPeer>>(emptyList())
    val peers: StateFlow<List<NearbyBluetoothPeer>> = _peers.asStateFlow()

    fun isBluetoothAvailable(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        val adapter = bluetoothAdapter ?: return
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val pairedPeers = bonded.map { device ->
            NearbyBluetoothPeer(
                name = device.name?.takeIf { it.isNotBlank() } ?: "Dispositivo Bluetooth",
                address = device.address,
                isPaired = true
            )
        }.sortedBy { it.name.lowercase() }

        val existingDiscovered = _peers.value.filterNot { it.isPaired }
        val pairedAddresses = pairedPeers.map { it.address }.toSet()
        _peers.value = pairedPeers + existingDiscovered.filterNot { it.address in pairedAddresses }
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        val adapter = bluetoothAdapter ?: return
        refreshPairedDevices()
        stopDiscovery()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device: BluetoothDevice? =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                intent.getParcelableExtra(
                                    BluetoothDevice.EXTRA_DEVICE,
                                    BluetoothDevice::class.java
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                            }
                        if (device != null) {
                            val peer = NearbyBluetoothPeer(
                                name = device.name?.takeIf { it.isNotBlank() } ?: device.address,
                                address = device.address,
                                isPaired = device.bondState == BluetoothDevice.BOND_BONDED
                            )
                            val current = _peers.value
                            if (current.none { it.address == peer.address }) {
                                _peers.value = current + peer
                            }
                        }
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        _isDiscovering.value = false
                    }
                }
            }
        }

        discoveryReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        if (adapter.isDiscovering) adapter.cancelDiscovery()
        _isDiscovering.value = adapter.startDiscovery()
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        runCatching {
            discoveryReceiver?.let { context.unregisterReceiver(it) }
        }
        discoveryReceiver = null
        runCatching {
            if (bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter?.cancelDiscovery()
            }
        }
        _isDiscovering.value = false
    }

    /**
     * Opens an RFCOMM server socket and waits for a friend's phone running Rumo to connect.
     * Upon receiving the peer's payload, merges it via [onIncomingPayload] and replies with
     * the freshly merged state so both phones converge in one round-trip.
     */
    @SuppressLint("MissingPermission")
    suspend fun hostSingleSyncSession(
        onIncomingPayload: suspend (SyncTripPayload) -> SyncTripPayload
    ): Result<SyncTripPayload> = withContext(Dispatchers.IO) {
        val adapter = bluetoothAdapter
            ?: return@withContext Result.failure(IOException("Bluetooth não disponível neste aparelho."))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IOException("Ative o Bluetooth para receber conexões."))
        }

        stopHosting()
        _isHosting.value = true

        try {
            val serverSocket = adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            activeServerSocket = serverSocket

            val clientSocket = serverSocket.accept(HOST_TIMEOUT_MS)
            clientSocket.use { socket ->
                val input = DataInputStream(socket.inputStream)
                val output = DataOutputStream(socket.outputStream)

                val incomingJson = readFrame(input)
                val incomingPayload = TripSyncEngine.decodePayload(incomingJson)
                    ?: throw IOException("Pacote de sincronização inválido.")

                val replyPayload = onIncomingPayload(incomingPayload)
                val replyJson = TripSyncEngine.encodePayload(replyPayload)
                writeFrame(output, replyJson)
                output.flush()

                Result.success(incomingPayload)
            }
        } catch (e: Exception) {
            Result.failure(
                IOException(
                    when {
                        e.message?.contains("closed", ignoreCase = true) == true ->
                            "Modo de recebimento cancelado."
                        e.message?.contains("timed out", ignoreCase = true) == true ->
                            "Tempo esgotado aguardando conexão de um amigo."
                        else -> e.message ?: "Falha na sincronização via Bluetooth."
                    },
                    e
                )
            )
        } finally {
            stopHosting()
        }
    }

    fun stopHosting() {
        runCatching { activeServerSocket?.close() }
        activeServerSocket = null
        _isHosting.value = false
    }

    /**
     * Connects to a friend's phone currently running [hostSingleSyncSession],
     * sends [outgoingPayload], and returns the host's merged [SyncTripPayload] reply.
     */
    @SuppressLint("MissingPermission")
    suspend fun connectAndSync(
        deviceAddress: String,
        outgoingPayload: SyncTripPayload
    ): Result<SyncTripPayload> = withContext(Dispatchers.IO) {
        val adapter = bluetoothAdapter
            ?: return@withContext Result.failure(IOException("Bluetooth não disponível neste aparelho."))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IOException("Ative o Bluetooth para sincronizar."))
        }

        stopDiscovery()

        runCatching {
            val device = adapter.getRemoteDevice(deviceAddress)
            val socket = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
            socket.use { rfcomm ->
                rfcomm.connect()
                val output = DataOutputStream(rfcomm.outputStream)
                val input = DataInputStream(rfcomm.inputStream)

                writeFrame(output, TripSyncEngine.encodePayload(outgoingPayload))
                output.flush()

                val replyJson = readFrame(input)
                TripSyncEngine.decodePayload(replyJson)
                    ?: throw IOException("Resposta Bluetooth inválida do aparelho amigo.")
            }
        }
    }

    private fun writeFrame(output: DataOutputStream, jsonPayload: String) {
        val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
        output.write(MAGIC_HEADER)
        output.writeInt(bytes.size)
        output.write(bytes)
    }

    private fun readFrame(input: DataInputStream): String {
        val header = ByteArray(4)
        input.readFully(header)
        if (!header.contentEquals(MAGIC_HEADER)) {
            throw IOException("Protocolo Bluetooth incompatível.")
        }
        val length = input.readInt()
        if (length <= 0 || length > MAX_FRAME_BYTES) {
            throw IOException("Tamanho de pacote Bluetooth inválido ($length bytes).")
        }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return bytes.toString(Charsets.UTF_8)
    }

    companion object {
        private const val SERVICE_NAME = "RumoTripSync"
        val SERVICE_UUID: UUID = UUID.fromString("8e4f9c20-6b3d-4a1e-9f72-3c5d8a1b4e60")
        private val MAGIC_HEADER = "RUMO".toByteArray(Charsets.US_ASCII)
        private const val MAX_FRAME_BYTES = 10 * 1024 * 1024
        private const val HOST_TIMEOUT_MS = 90_000
    }
}
