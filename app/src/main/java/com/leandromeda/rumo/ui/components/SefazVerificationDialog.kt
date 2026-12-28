package com.leandromeda.rumo.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.leandromeda.rumo.receipt.NfceQrClient
import com.leandromeda.rumo.receipt.ParsedReceipt
import com.leandromeda.rumo.receipt.QrReceiptResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONTokener

/**
 * In-app viewer for official Brazilian SEFAZ NFC-e pages that require human verification
 * (such as Santa Catarina's checkbox / reCAPTCHA gate).
 *
 * The user completes any human verification directly inside the visible WebView; the app never
 * clicks or bypasses verification widgets. Once SEFAZ renders the fiscal receipt on screen,
 * read-only DOM inspection extracts the items, discounts, merchant name, date, and total.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SefazVerificationDialog(
    url: String,
    onDismiss: () -> Unit,
    onReceiptExtracted: (ParsedReceipt) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(true) }
    var statusHint by remember { mutableStateOf("Confirme a verificação na página para carregar a nota") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var alreadyExtracted by remember { mutableStateOf(false) }
    var isInspecting by remember { mutableStateOf(false) }

    fun inspectDom(view: WebView?, manualTrigger: Boolean) {
        if (view == null || alreadyExtracted || isInspecting) return
        isInspecting = true
        view.evaluateJavascript(
            "(function(){return document.documentElement ? document.documentElement.outerHTML : '';})()"
        ) { rawJsResult ->
            scope.launch {
                try {
                    val html = withContext(Dispatchers.Default) {
                        decodeJsString(rawJsResult)
                    }
                    if (!html.isNullOrBlank()) {
                        val parsed = withContext(Dispatchers.Default) {
                            NfceQrClient.parseNfceHtml(
                                html = html,
                                sourceUrl = url,
                                allowWebViewFallback = false
                            )
                        }
                        when (parsed) {
                            is QrReceiptResult.Success -> {
                                if (!alreadyExtracted) {
                                    alreadyExtracted = true
                                    onReceiptExtracted(parsed.receipt)
                                }
                            }
                            is QrReceiptResult.VerificationRequired -> {
                                if (manualTrigger) {
                                    statusHint = "Complete a verificação na página antes de importar"
                                }
                            }
                            is QrReceiptResult.Error -> {
                                if (manualTrigger) {
                                    statusHint = "Aguardando a nota aparecer na tela..."
                                }
                            }
                        }
                    }
                } finally {
                    isInspecting = false
                }
            }
        }
    }

    // Read-only poll so AJAX/in-place receipt loads (without full page navigation) are imported automatically
    LaunchedEffect(url) {
        while (isActive && !alreadyExtracted) {
            delay(1500L)
            if (!isLoading) {
                inspectDom(webViewRef, manualTrigger = false)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.webViewClient = WebViewClient()
                wv.destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Fechar"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Verificação SEFAZ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { inspectDom(webViewRef, manualTrigger = true) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Ler nota", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, true)

                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                settings.userAgentString = settings.userAgentString
                                    .replace("; wv", "")
                                    .replace("Version/4.0 ", "")

                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val scheme = request?.url?.scheme?.lowercase()
                                        return scheme != "http" && scheme != "https"
                                    }

                                    override fun onPageStarted(
                                        view: WebView?,
                                        pageUrl: String?,
                                        favicon: Bitmap?
                                    ) {
                                        isLoading = true
                                    }

                                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                        isLoading = false
                                        inspectDom(view, manualTrigger = false)
                                    }
                                }
                                webViewRef = this
                                loadUrl(url)
                            }
                        }
                    )
                }
            }
        }
    }
}

private fun decodeJsString(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching {
        JSONTokener(raw).nextValue() as? String
    }.getOrNull()
}
