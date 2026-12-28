package com.leandromeda.rumo.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.leandromeda.rumo.domain.model.SyncStatus
import com.leandromeda.rumo.domain.model.Trip
import com.leandromeda.rumo.sync.NearbyBluetoothPeer
import com.leandromeda.rumo.ui.components.Formatters
import com.leandromeda.rumo.ui.components.MinimalCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncHubScreen(
    trip: Trip?,
    syncStatus: SyncStatus,
    autoInternetSync: Boolean,
    bluetoothAvailable: Boolean,
    bluetoothPeers: List<NearbyBluetoothPeer>,
    isBluetoothHosting: Boolean,
    isBluetoothDiscovering: Boolean,
    onBack: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onSyncInternetNow: () -> Unit,
    onRefreshBluetoothPeers: () -> Unit,
    onStartBluetoothDiscovery: () -> Unit,
    onStopBluetoothDiscovery: () -> Unit,
    onStartBluetoothHost: () -> Unit,
    onStopBluetoothHost: () -> Unit,
    onConnectBluetoothPeer: (NearbyBluetoothPeer) -> Unit,
    onClearStatus: () -> Unit
) {
    if (trip == null) return
    val context = LocalContext.current

    val requiredBtPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    fun hasBtPermissions(): Boolean = requiredBtPermissions.all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    var btPermissionGranted by remember { mutableStateOf(hasBtPermissions()) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        btPermissionGranted = granted
        if (granted) {
            onRefreshBluetoothPeers()
            pendingAction?.invoke()
        } else {
            Toast.makeText(
                context,
                "Permissões de Bluetooth são necessárias para sincronização offline.",
                Toast.LENGTH_LONG
            ).show()
        }
        pendingAction = null
    }

    fun runWithBluetoothPermission(action: () -> Unit) {
        if (hasBtPermissions()) {
            btPermissionGranted = true
            action()
        } else {
            pendingAction = action
            btPermissionLauncher.launch(requiredBtPermissions)
        }
    }

    LaunchedEffect(btPermissionGranted) {
        if (btPermissionGranted && bluetoothAvailable) {
            onRefreshBluetoothPeers()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopBluetoothDiscovery()
            onStopBluetoothHost()
            onClearStatus()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
                    }
                },
                title = {
                    Column {
                        Text("Sincronização", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = trip.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Privacy guarantee notice
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = buildString {
                            append("Somente gastos compartilhados são sincronizados. Gastos particulares ficam 100% privados neste aparelho.")
                            append("\n")
                            val photoState = if (trip.syncReceiptImages) "ativada" else "desativada"
                            val authority = if (trip.isCreatorDevice) "configurável em Ajustes" else "definido por quem criou a viagem"
                            append("Fotos de notas fiscais nesta viagem: $photoState ($authority).")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            // Live Sync Status Banner
            if (syncStatus !is SyncStatus.Idle) {
                item {
                    SyncStatusBanner(syncStatus)
                }
            }

            // Card 1: Trip Sync Code
            item {
                MinimalCard {
                    Text(
                        text = "Código da viagem",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Envie este código aos amigos para que entrem na viagem e sincronizem os gastos compartilhados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = trip.syncCode,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Row {
                            IconButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("Código Rumo", trip.syncCode))
                                    Toast.makeText(context, "Código copiado!", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar código")
                            }
                            IconButton(
                                onClick = {
                                    val shareText = "Entre na viagem \"${trip.name}\" no app Rumo usando o código:\n${trip.syncCode}"
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Compartilhar código"))
                                }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Compartilhar código")
                            }
                        }
                    }
                }
            }

            // Card 2: Internet E2EE Sync
            item {
                MinimalCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Via Internet (Criptografada E2EE)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "AES-256-GCM derivado do código da viagem",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onSyncInternetNow,
                        enabled = syncStatus !is SyncStatus.InProgress,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sincronizar via Internet")
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sincronização automática",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Envia atualizações ao salvar gastos compartilhados",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoInternetSync,
                            onCheckedChange = onToggleAutoSync
                        )
                    }

                    if (trip.lastSyncedAt != null && trip.lastSyncTransport != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Última sincronização: ${trip.lastSyncTransport.labelPt} em ${Formatters.dateTime(trip.lastSyncedAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Card 3: Offline Bluetooth P2P Sync
            item {
                MinimalCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Via Bluetooth (Offline P2P)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Troca direta entre celulares sem precisar de internet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (!bluetoothAvailable) {
                        Text(
                            text = "Este aparelho não possui suporte a Bluetooth.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Text(
                            text = "1. Um amigo toca em \"Aguardar amigo\".\n2. O outro toca no dispositivo listado abaixo para sincronizar nos dois sentidos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isBluetoothHosting) {
                                OutlinedButton(
                                    onClick = onStopBluetoothHost,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Parar espera")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        runWithBluetoothPermission { onStartBluetoothHost() }
                                    },
                                    enabled = syncStatus !is SyncStatus.InProgress,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Aguardar amigo")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    runWithBluetoothPermission {
                                        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                                        }
                                        runCatching { context.startActivity(intent) }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Visível")
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                runWithBluetoothPermission {
                                    if (isBluetoothDiscovering) onStopBluetoothDiscovery()
                                    else onStartBluetoothDiscovery()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isBluetoothDiscovering) "Parar busca de aparelhos" else "Buscar aparelhos próximos")
                        }
                    }
                }
            }

            if (bluetoothAvailable && bluetoothPeers.isNotEmpty()) {
                item {
                    Text(
                        text = "Dispositivos Bluetooth (${bluetoothPeers.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }

                items(bluetoothPeers, key = { it.address }) { peer ->
                    MinimalCard(
                        onClick = {
                            if (syncStatus !is SyncStatus.InProgress) {
                                runWithBluetoothPermission {
                                    onConnectBluetoothPeer(peer)
                                }
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peer.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${if (peer.isPaired) "Pareado" else "Próximo"} · ${peer.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Sincronizar",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStatusBanner(status: SyncStatus) {
    val (bg, fg, icon) = when (status) {
        is SyncStatus.InProgress -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            null
        )
        is SyncStatus.Success -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.CheckCircle
        )
        is SyncStatus.Error -> Triple(
            MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
            MaterialTheme.colorScheme.error,
            Icons.Rounded.ErrorOutline
        )
        SyncStatus.Idle -> return
    }

    val message = when (status) {
        is SyncStatus.InProgress -> status.message
        is SyncStatus.Success -> status.message
        is SyncStatus.Error -> status.message
        SyncStatus.Idle -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon == null) {
            CircularProgressIndicator(
                color = fg,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = fg
        )
    }
}
