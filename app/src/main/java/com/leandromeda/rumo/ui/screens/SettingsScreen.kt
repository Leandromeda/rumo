package com.leandromeda.rumo.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.BuildConfig
import com.leandromeda.rumo.R
import com.leandromeda.rumo.data.local.AppPreferences
import com.leandromeda.rumo.domain.logic.PixKeyHelper
import com.leandromeda.rumo.domain.logic.PixKeyType
import com.leandromeda.rumo.domain.model.ThemeMode
import com.leandromeda.rumo.ui.components.MinimalCard
import com.leandromeda.rumo.update.AppUpdateState

private const val RUMO_WEBSITE_URL = "https://leandromeda.github.io/rumo/"
private const val RUMO_AUTHOR_GITHUB_URL = "https://github.com/Leandromeda"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    updateState: AppUpdateState = AppUpdateState.Idle,
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onBack: () -> Unit,
    onOpenHelp: () -> Unit,
    onStartTutorial: () -> Unit,
    onSaveDisplayName: (String) -> Unit,
    onSavePixKey: (String) -> Unit = {},
    onSelectTheme: (ThemeMode) -> Unit,
    onSaveRelayUrl: (String) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onToggleSyncReceiptImages: (Boolean) -> Unit
) {
    var nameInput by remember(preferences.userDisplayName) {
        mutableStateOf(preferences.userDisplayName)
    }
    var pixKeyInput by remember(preferences.userPixKey) {
        mutableStateOf(preferences.userPixKey)
    }
    var selectedPixType by remember(preferences.userPixKey) {
        mutableStateOf(PixKeyHelper.detectType(preferences.userPixKey))
    }
    var pixSavedFeedback by remember {
        mutableStateOf(false)
    }
    var relayInput by remember(preferences.relayServerUrl) {
        mutableStateOf(preferences.relayServerUrl)
    }
    val uriHandler = LocalUriHandler.current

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
                title = { Text("Ajustes", style = MaterialTheme.typography.titleMedium) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                MinimalCard {
                    Text("Seu perfil", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Nome usado como padrão quando você cria novas viagens.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Seu nome") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onSaveDisplayName(nameInput) },
                        enabled = nameInput.isNotBlank() && nameInput.trim() != preferences.userDisplayName,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Salvar nome")
                    }
                }
            }

            item {
                val trimmedPix = pixKeyInput.trim()
                val hasPixChanges = trimmedPix != preferences.userPixKey
                val keyboardType = when (selectedPixType) {
                    PixKeyType.PHONE -> KeyboardType.Phone
                    PixKeyType.EMAIL -> KeyboardType.Email
                    PixKeyType.CPF_CNPJ -> KeyboardType.Number
                    PixKeyType.RANDOM -> KeyboardType.Text
                }
                MinimalCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Payments,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Chave PIX para recebimento",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sua chave preferencial para receber acertos. Ela é sincronizada com o grupo para facilitar o pagamento.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PixKeyType.entries.forEach { type ->
                            val selected = selectedPixType == type
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedPixType = type }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = type.labelPt,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pixKeyInput,
                        onValueChange = { next ->
                            pixKeyInput = next
                            pixSavedFeedback = false
                            if (next.trim().length >= 5) {
                                selectedPixType = PixKeyHelper.detectType(next)
                            }
                        },
                        label = { Text("Chave PIX (${selectedPixType.labelPt})") },
                        placeholder = {
                            Text(
                                text = selectedPixType.placeholderPt,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = if (pixKeyInput.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = {
                                        pixKeyInput = ""
                                        pixSavedFeedback = false
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Limpar chave PIX",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = keyboardType,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSavePixKey(trimmedPix)
                                pixSavedFeedback = true
                            },
                            enabled = hasPixChanges,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (trimmedPix.isEmpty() && preferences.userPixKey.isNotEmpty()) {
                                    "Remover chave"
                                } else {
                                    "Salvar chave PIX"
                                },
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (preferences.userPixKey.isNotBlank() && trimmedPix.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    pixKeyInput = ""
                                    onSavePixKey("")
                                    pixSavedFeedback = false
                                }
                            ) {
                                Text("Remover", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    if (pixSavedFeedback && preferences.userPixKey.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Chave PIX salva (${PixKeyHelper.typeLabelPt(preferences.userPixKey)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                MinimalCard {
                    Text("Aparência", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = preferences.themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = ThemeMode.entries.size
                                )
                            ) {
                                Text(mode.labelPt)
                            }
                        }
                    }
                }
            }

            item {
                MinimalCard {
                    Text("Sincronização", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Envio automático", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Sincroniza gastos compartilhados automaticamente ao salvar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.autoInternetSync,
                            onCheckedChange = onToggleAutoSync
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sincronizar fotos das notas fiscais", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Envia imagens compactadas (E2EE) dos gastos compartilhados nas viagens que você criar. Em viagens de amigos, prevalece a configuração de quem criou a viagem.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.syncReceiptImages,
                            onCheckedChange = onToggleSyncReceiptImages
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = relayInput,
                        onValueChange = { relayInput = it },
                        label = { Text("Servidor Relay HTTPS (ntfy compatível)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaveRelayUrl(relayInput) },
                            enabled = relayInput.trim().startsWith("https://") &&
                                relayInput.trim().trimEnd('/') != preferences.relayServerUrl,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Aplicar servidor")
                        }
                        if (preferences.relayServerUrl != AppPreferences.DEFAULT_RELAY_URL) {
                            TextButton(
                                onClick = {
                                    relayInput = AppPreferences.DEFAULT_RELAY_URL
                                    onSaveRelayUrl(AppPreferences.DEFAULT_RELAY_URL)
                                }
                            ) {
                                Text("Restaurar padrão")
                            }
                        }
                    }
                }
            }

            item {
                MinimalCard {
                    Text("Ajuda e tutorial", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Veja a explicação de todos os recursos do Rumo ou faça o mini tutorial guiado passo a passo dentro do app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenHelp,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Guia completo",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onStartTutorial,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Tour no app",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item {
                MinimalCard {
                    Text("Sobre o Rumo", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Versão ${BuildConfig.VERSION_NAME} · Offline-first com criptografia ponta a ponta AES-256-GCM para gastos compartilhados e isolamento local para gastos particulares.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val pendingUpdateInfo = when (updateState) {
                        is AppUpdateState.Available -> updateState.info
                        is AppUpdateState.Downloading -> updateState.info
                        is AppUpdateState.ReadyToInstall -> updateState.info
                        else -> null
                    }
                    if (pendingUpdateInfo != null) {
                        Button(
                            onClick = onOpenUpdateDialog,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Atualizar para v${pendingUpdateInfo.versionName}",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCheckForUpdates,
                            enabled = updateState !is AppUpdateState.Checking,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (updateState is AppUpdateState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Verificando...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Verificar atualizações",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    if (updateState is AppUpdateState.UpToDate) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Você já está na versão mais recente do Rumo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(RUMO_WEBSITE_URL) } },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Site oficial do Rumo",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(RUMO_AUTHOR_GITHUB_URL) } },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_github_logo),
                            contentDescription = "GitHub",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Desenvolvido por @Leandromeda",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
