package com.leandromeda.rumo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.BuildConfig
import com.leandromeda.rumo.update.AppUpdateInfo
import com.leandromeda.rumo.update.AppUpdateManager
import com.leandromeda.rumo.update.AppUpdateState
import kotlin.math.roundToInt

@Composable
fun AppUpdateDialog(
    state: AppUpdateState,
    onStartDownload: (AppUpdateInfo) -> Unit,
    onInstallReadyApk: (AppUpdateInfo, String) -> Unit,
    onDismiss: () -> Unit
) {
    val uriHandler = LocalUriHandler.current

    val info = when (state) {
        is AppUpdateState.Available -> state.info
        is AppUpdateState.Downloading -> state.info
        is AppUpdateState.ReadyToInstall -> state.info
        else -> null
    }

    val errorState = state as? AppUpdateState.Error
    if (info == null && errorState == null) return

    val isDownloading = state is AppUpdateState.Downloading

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = when (state) {
                    is AppUpdateState.Downloading -> "Baixando atualização..."
                    is AppUpdateState.ReadyToInstall -> "Pronto para instalar"
                    is AppUpdateState.Error -> "Erro na atualização"
                    else -> "Nova versão disponível"
                },
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (info != null) {
                    val sizeSuffix = AppUpdateManager.formatBytesMb(info.apkSizeBytes)
                        .takeIf { it.isNotBlank() }
                        ?.let { " · $it" }
                        .orEmpty()
                    Text(
                        text = "Versão atual: v${BuildConfig.VERSION_NAME} → Nova: v${info.versionName}$sizeSuffix",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    when (state) {
                        is AppUpdateState.Available -> {
                            Text(
                                text = "Atualize diretamente pelo aplicativo — todos os seus dados, viagens e gastos serão mantidos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        is AppUpdateState.Downloading -> {
                            val pct = (state.progress * 100f).roundToInt()
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            val dlMb = AppUpdateManager.formatBytesMb(state.downloadedBytes)
                            val totMb = AppUpdateManager.formatBytesMb(state.totalBytes)
                            Text(
                                text = if (totMb.isNotBlank()) "$pct% · $dlMb de $totMb" else "Baixando ($dlMb)...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        is AppUpdateState.ReadyToInstall -> {
                            Text(
                                text = if (state.needsPermission) {
                                    "Ative \"Permitir desta fonte\" nas configurações do Android para o Rumo, volte para cá e toque em \"Instalar agora\"."
                                } else {
                                    "Download concluído! Toque em \"Instalar agora\" para atualizar o Rumo mantendo todos os seus dados."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        else -> Unit
                    }
                } else if (errorState != null) {
                    Text(
                        text = errorState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                val releaseUrl = info?.releaseHtmlUrl ?: errorState?.fallbackUrl
                if (!releaseUrl.isNullOrBlank() && !isDownloading) {
                    TextButton(
                        onClick = { runCatching { uriHandler.openUri(releaseUrl) } }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ver release no GitHub")
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is AppUpdateState.Available -> {
                    Button(
                        onClick = {
                            if (!state.info.apkDownloadUrl.isNullOrBlank()) {
                                onStartDownload(state.info)
                            } else {
                                runCatching { uriHandler.openUri(state.info.releaseHtmlUrl) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Baixar e atualizar")
                    }
                }

                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallReadyApk(state.info, state.apkPath) }
                    ) {
                        Text("Instalar agora")
                    }
                }

                else -> Unit
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = onDismiss) {
                    Text(if (state is AppUpdateState.Error) "Fechar" else "Depois")
                }
            }
        }
    )
}
