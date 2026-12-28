package com.leandromeda.rumo.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.net.http.SslError
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
 * Full-screen IN-WINDOW overlay hosting an Android [WebView] for official Brazilian SEFAZ NFC-e
 * pages that require human verification (such as Santa Catarina's checkbox / reCAPTCHA gate).
 *
 * Rendered directly inside the Activity window (NOT a separate Compose Dialog window) with
 * explicit MATCH_PARENT LayoutParams, explicit error/SSL/HTTP diagnostics, iframe-aware read-only
 * DOM inspection, Reload, and Open-in-Browser fallback so it never silently stalls on a blank white screen.
 *
 * The user completes any human verification directly inside the visible WebView; the app never
 * clicks or bypasses verification widgets.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SefazVerificationDialog(
    url: String,
    onDismiss: () -> Unit,
    onReceiptExtracted: (ParsedReceipt) -> Unit
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(10) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var statusHint by remember { mutableStateOf("Carregando portal da SEFAZ...") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewInstanceKey by remember { mutableIntStateOf(0) }
    var alreadyExtracted by remember { mutableStateOf(false) }
    var isInspecting by remember { mutableStateOf(false) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    fun inspectDom(view: WebView?, manualTrigger: Boolean) {
        if (view == null || alreadyExtracted || isInspecting) return
        isInspecting = true

        // Read-only inspection of top-level HTML plus any accessible same-origin iframes
        val jsScript = """
            (function() {
                var out = document.documentElement ? document.documentElement.outerHTML : '';
                try {
                    var frames = document.querySelectorAll('iframe');
                    for (var i = 0; i < frames.length; i++) {
                        try {
                            var doc = frames[i].contentDocument || frames[i].contentWindow.document;
                            if (doc && doc.documentElement) {
                                out += '\n<!-- IFRAME -->\n' + doc.documentElement.outerHTML;
                            }
                        } catch (e) {}
                    }
                } catch (e) {}
                return out;
            })();
        """.trimIndent()

        view.evaluateJavascript(jsScript) { rawJsResult ->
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
                                statusHint = "Confirme a verificação na página para carregar a nota"
                            }
                            is QrReceiptResult.Error -> {
                                if (manualTrigger) {
                                    statusHint = "Nota ainda não detectada nesta tela. Aguarde carregar ou recarregue."
                                }
                            }
                        }
                    } else if (manualTrigger) {
                        statusHint = "A página ainda está vazia. Toque em Recarregar ou abrir no navegador."
                    }
                } finally {
                    isInspecting = false
                }
            }
        }
    }

    fun reloadPage(clearHostCache: Boolean = false) {
        pageError = null
        isLoading = true
        loadProgress = 10
        statusHint = "Recarregando portal da SEFAZ..."
        val wv = webViewRef
        if (wv != null) {
            if (clearHostCache) {
                wv.clearCache(true)
            }
            wv.stopLoading()
            wv.loadUrl(url)
        } else {
            webViewInstanceKey++
        }
    }

    // Read-only poll so AJAX/in-place receipt loads (without full page navigation) are imported automatically
    LaunchedEffect(url, webViewInstanceKey) {
        while (isActive && !alreadyExtracted) {
            delay(1500L)
            if (!isLoading && pageError == null) {
                inspectDom(webViewRef, manualTrigger = false)
            }
        }
    }

    DisposableEffect(webViewInstanceKey) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.webViewClient = WebViewClient()
                wv.webChromeClient = null
                wv.destroy()
            }
            webViewRef = null
        }
    }

    // Rendered directly in the Activity's own window (no separate Dialog window) to prevent
    // blank-white WebView GPU surface bugs on Samsung/Android 14+ after returning from QR camera.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                IconButton(onClick = { reloadPage(clearHostCache = true) }) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Recarregar página"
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
                LinearProgressIndicator(
                    progress = { (loadProgress.coerceIn(5, 100)) / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                key(webViewInstanceKey) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(Color.WHITE)

                                val cookieManager = CookieManager.getInstance()
                                cookieManager.setAcceptCookie(true)
                                cookieManager.setAcceptThirdPartyCookies(this, true)

                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.setSupportMultipleWindows(false)
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                settings.userAgentString = settings.userAgentString
                                    .replace("; wv", "")
                                    .replace("Version/4.0 ", "")

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                        if (newProgress >= 100) {
                                            isLoading = false
                                        }
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val scheme = request?.url?.scheme?.lowercase().orEmpty()
                                        // Allow standard web & internal iframe schemes; block external app intents
                                        val allowed = scheme == "http" || scheme == "https" ||
                                            scheme == "about" || scheme == "blob" || scheme == "data"
                                        return !allowed
                                    }

                                    override fun onPageStarted(
                                        view: WebView?,
                                        pageUrl: String?,
                                        favicon: Bitmap?
                                    ) {
                                        pageError = null
                                        isLoading = true
                                        loadProgress = 15
                                        statusHint = "Carregando portal da SEFAZ..."
                                    }

                                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                        isLoading = false
                                        loadProgress = 100
                                        if (pageError == null) {
                                            statusHint = "Confirme a verificação na página para carregar a nota"
                                            inspectDom(view, manualTrigger = false)
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            isLoading = false
                                            val desc = error?.description?.toString().orEmpty()
                                            pageError = "Não foi possível carregar o portal da SEFAZ ($desc)."
                                            statusHint = "Falha ao carregar a página"
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        errorResponse: WebResourceResponse?
                                    ) {
                                        if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                                            val code = errorResponse?.statusCode ?: 0
                                            // HTTP 403/503 may still render a Cloudflare/WAF interactive page; only flag 404/500+
                                            if (code == 404 || code >= 500 && code != 503) {
                                                pageError = "O portal da SEFAZ respondeu com erro HTTP $code."
                                                statusHint = "Erro HTTP $code na SEFAZ"
                                            }
                                        }
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?
                                    ) {
                                        // Never bypass SSL errors silently — cancel safely and inform user
                                        handler?.cancel()
                                        isLoading = false
                                        pageError = "O navegador interno não conseguiu validar o certificado de segurança desta SEFAZ. Você pode abrir no navegador padrão ou usar a Câmera/OCR."
                                        statusHint = "Certificado da SEFAZ recusado no WebView"
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?
                                    ): Boolean {
                                        webViewRef = null
                                        webViewInstanceKey++
                                        return true
                                    }
                                }

                                onResume()
                                resumeTimers()
                                webViewRef = this
                                post { loadUrl(url) }
                            }
                        }
                    )
                }

                // Clear actionable error overlay (never leaves a silent blank white screen!)
                val errorMessage = pageError
                if (errorMessage != null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Não foi possível exibir a página",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { reloadPage(clearHostCache = true) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tentar de novo")
                                }
                                OutlinedButton(
                                    onClick = { runCatching { uriHandler.openUri(url) } },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Navegador")
                                }
                            }
                        }
                    }
                }
            }

            // Compact footer bar so user can always open in browser if a portal blocks WebView
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val hostLabel = remember(url) {
                    runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull() ?: "Portal SEFAZ"
                }
                Text(
                    text = hostLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { runCatching { uriHandler.openUri(url) } },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Abrir no navegador", style = MaterialTheme.typography.labelSmall)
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
