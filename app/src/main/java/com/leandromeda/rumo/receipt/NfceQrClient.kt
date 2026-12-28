package com.leandromeda.rumo.receipt

import com.leandromeda.rumo.domain.model.ReceiptItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

sealed interface QrReceiptResult {
    data class Success(val receipt: ParsedReceipt, val sourceLabel: String) : QrReceiptResult
    data class VerificationRequired(val url: String, val message: String) : QrReceiptResult
    data class Error(val message: String) : QrReceiptResult
}

/**
 * Fetches and parses Brazilian NFC-e (SEFAZ portal URLs) and offline SAT-CF-e (SP) QR Codes.
 *
 * - For SAT-CF-e pipe-delimited QR codes (`<44-digits>|<YYYYMMDDHHMMSS>|<total>|...`), extracts
 *   exact total and purchase timestamp completely offline (strictly rejecting HTTP/HTTPS URLs so
 *   NFC-e v2 URLs like `...?p=<44-digits>|2|1|...` are never mistaken for SAT codes).
 * - For NFC-e SEFAZ URLs (SC / SVRS / SP / PR / RS / RJ / MG / etc.), fetches the public fiscal
 *   receipt HTML and parses merchant name, date, items, discounts, and final payable total.
 * - If a SEFAZ portal requires human verification (e.g. SC reCAPTCHA/Turnstile/image check) or
 *   client-side JavaScript rendering, returns [QrReceiptResult.VerificationRequired] with the URL
 *   so the user can complete the check directly in an in-app WebView and import the loaded receipt.
 */
object NfceQrClient {

    private val SAT_KEY_REGEX = Regex("""^\d{44}$""")
    private val SAT_DATETIME_REGEX = Regex("""^\d{14}$""")
    private val STRICT_DECIMAL_MONEY_REGEX = Regex("""^\d{1,6}[.,]\d{2}$""")
    private val HTML_MONEY_REGEX = Regex("""(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2})""")
    private val HTML_SIGNED_DISCOUNT_REGEX = Regex(
        """(?i)(?:desc(?:onto)?\.?\s*[:=-]?\s*)?(?:[-−–—]\s*(?:R\$\s*)?|(?:R\$\s*)[-−–—]\s*)(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2})"""
    )

    private val baseHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private fun newRequestClient(): OkHttpClient {
        val jarMap = mutableMapOf<String, Cookie>()
        return baseHttpClient.newBuilder()
            .cookieJar(object : CookieJar {
                override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                    for (cookie in cookies) {
                        val key = "${cookie.domain}|${cookie.path}|${cookie.name}"
                        if (cookie.expiresAt < System.currentTimeMillis()) {
                            jarMap.remove(key)
                        } else {
                            jarMap[key] = cookie
                        }
                    }
                }

                override fun loadForRequest(url: HttpUrl): List<Cookie> {
                    val now = System.currentTimeMillis()
                    return jarMap.values.filter { it.expiresAt >= now && it.matches(url) }
                }
            })
            .build()
    }

    suspend fun resolveQrContent(rawQr: String): QrReceiptResult = withContext(Dispatchers.IO) {
        val trimmed = rawQr.trim()
        if (trimmed.isBlank()) {
            return@withContext QrReceiptResult.Error("QR Code vazio.")
        }

        val isHttpUrl = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)

        // 1. Offline SAT-CF-e (SP) pipe-delimited format (never match HTTP/HTTPS NFC-e URLs)
        if (!isHttpUrl) {
            parseSatPipeQr(trimmed)?.let { satReceipt ->
                return@withContext QrReceiptResult.Success(satReceipt, "Cupom SAT (offline)")
            }
            return@withContext QrReceiptResult.Error(
                "Este QR Code não parece ser de uma nota fiscal (NFC-e ou SAT)."
            )
        }

        // 2. Online NFC-e SEFAZ URL using a clean, isolated session per scan
        val client = newRequestClient()
        val html = try {
            val request = Request.Builder()
                .url(trimmed)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Cache-Control", "no-cache")
                .header("Upgrade-Insecure-Requests", "1")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", "none")
                .header("Sec-Fetch-User", "?1")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 403 || response.code == 429 || response.code == 503) {
                    return@withContext QrReceiptResult.VerificationRequired(
                        url = trimmed,
                        message = "O portal da SEFAZ pediu verificação de segurança (HTTP ${response.code}). Confirme na tela a seguir para carregar a nota."
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext QrReceiptResult.Error(
                        "Portal da SEFAZ indisponível no momento (HTTP ${response.code}). Use a foto/OCR."
                    )
                }
                response.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            // If offline and this is a contingency NFC-e v2 QR code, extract offline total if present
            parseContingencyNfceUrl(trimmed)?.let { offlineReceipt ->
                return@withContext QrReceiptResult.Success(offlineReceipt, "QR Code NFC-e (contingência offline)")
            }
            return@withContext QrReceiptResult.Error(
                "Sem conexão com o portal da SEFAZ. Verifique a internet ou use a câmera/OCR offline."
            )
        }

        parseNfceHtml(html = html, sourceUrl = trimmed, allowWebViewFallback = true)
    }

    /**
     * Parses Brazilian SAT-CF-e (SP) QR code content offline:
     * `35241212345678000199590001234567890123456789|20261227193000|148.50|12345678901|base64...`
     *
     * Strictly requires:
     * - Not an HTTP/HTTPS URL
     * - Field 0: exact 44-digit access key
     * - Field 1: exact 14-digit timestamp (yyyyMMddHHmmss)
     * - Field 2: decimal monetary value with 2 decimal digits (e.g. `148.50` or `148,50`)
     */
    internal fun parseSatPipeQr(raw: String): ParsedReceipt? {
        if (raw.contains("://")) return null
        val parts = raw.split("|")
        if (parts.size < 3) return null
        val key = parts[0].trim()
        val dateRaw = parts[1].trim()
        val amountRaw = parts[2].trim()

        if (!SAT_KEY_REGEX.matches(key)) return null
        if (!SAT_DATETIME_REGEX.matches(dateRaw)) return null
        if (!STRICT_DECIMAL_MONEY_REGEX.matches(amountRaw)) return null

        val totalCents = ReceiptParser.parseMoneyMatchToCents(amountRaw) ?: return null
        val spentAtMillis = runCatching {
            val ldt = LocalDateTime.parse(dateRaw, DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
            ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()

        return ParsedReceipt(
            totalCents = totalCents,
            items = emptyList(),
            rawRows = listOf(raw),
            spentAtMillis = spentAtMillis
        )
    }

    /**
     * Offline contingency NFC-e v2 QR Code format has 8 pipe-delimited params inside `p=`:
     * `p=<44-digit-key>|2|<tpAmb>|<day>|<vNF>|<digVal>|<cIdToken>|<cHashQRCode>`
     */
    internal fun parseContingencyNfceUrl(url: String): ParsedReceipt? {
        val pIndex = url.indexOf("p=", ignoreCase = true)
        if (pIndex < 0) return null
        val paramPart = url.substring(pIndex + 2).substringBefore("&")
        val parts = paramPart.split("|")
        if (parts.size < 7) return null
        if (!SAT_KEY_REGEX.matches(parts[0].trim())) return null
        val vNfRaw = parts[4].trim()
        if (!STRICT_DECIMAL_MONEY_REGEX.matches(vNfRaw)) return null
        val totalCents = ReceiptParser.parseMoneyMatchToCents(vNfRaw) ?: return null
        return ParsedReceipt(
            totalCents = totalCents,
            items = emptyList(),
            rawRows = listOf(url)
        )
    }

    internal fun parseNfceHtml(
        html: String,
        sourceUrl: String = "",
        allowWebViewFallback: Boolean = false
    ): QrReceiptResult {
        if (html.isBlank()) {
            return if (allowWebViewFallback && sourceUrl.isNotBlank()) {
                QrReceiptResult.VerificationRequired(
                    url = sourceUrl,
                    message = "Abra a nota na página oficial da SEFAZ para concluir a verificação."
                )
            } else {
                QrReceiptResult.Error("Resposta vazia do portal da SEFAZ.")
            }
        }

        val lower = html.lowercase()
        val hasVerificationGate = lower.contains("g-recaptcha") ||
            lower.contains("recaptcha") ||
            lower.contains("hcaptcha") ||
            lower.contains("cf-turnstile") ||
            lower.contains("turnstile") ||
            lower.contains("captcha") ||
            lower.contains("digite os caracteres") ||
            lower.contains("nao sou um robo") ||
            lower.contains("não sou um robô") ||
            lower.contains("verificação de segurança") ||
            lower.contains("verificacao de seguranca") ||
            lower.contains("sou humano")

        val doc = Jsoup.parse(html)

        // Extract merchant name across common SEFAZ layouts (SVRS, SC, SP, PR, RS, RJ, MG)
        val merchantName = listOf(
            "#u20",
            "#conteudo .txtTopo",
            "div.txtCenter > div.txtTopo",
            ".txtTopo",
            ".NFCCabecalho_SubTitulo"
        ).firstNotNullOfOrNull { sel ->
            doc.selectFirst(sel)?.text()?.trim()?.takeIf {
                it.length >= 2 && !it.contains("CONSULTA", ignoreCase = true) && !it.contains("SEFAZ", ignoreCase = true)
            }
        }?.let(::cleanMerchantName)

        // Extract items from standard SEFAZ tables (#tabResult / tr[id^=Item])
        val parsedItems = extractStructuredItems(doc)

        // Extract totals & global discounts from leaf summary rows ONLY (never match container divs or integer item counts!)
        val totals = extractStructuredTotals(doc)

        // Extract issue date from visible body text (excluding script/style)
        val visibleText = extractVisibleText(doc)
        val spentAtMillis = extractBrazilianIssueDate(visibleText)

        // 1. Primary path: structured SEFAZ receipt elements found
        if (parsedItems.isNotEmpty() || totals.payableCents != null || totals.grossTotalCents != null) {
            val resolvedTotal = totals.payableCents
                ?: totals.grossTotalCents
                ?: parsedItems.sumOf { it.amountCents }.takeIf { it > 0L }

            val adjustedItems = if (
                parsedItems.isNotEmpty() &&
                totals.globalDiscountCents > 0L &&
                parsedItems.sumOf { it.discountCents } == 0L &&
                resolvedTotal != null
            ) {
                val sum = parsedItems.sumOf { it.amountCents }
                if (sum > resolvedTotal && abs((sum - totals.globalDiscountCents) - resolvedTotal) <= 5L) {
                    ReceiptParser.distributeGlobalDiscount(parsedItems, totals.globalDiscountCents)
                } else parsedItems
            } else {
                parsedItems
            }

            return QrReceiptResult.Success(
                receipt = ParsedReceipt(
                    totalCents = resolvedTotal,
                    items = adjustedItems,
                    rawRows = emptyList(),
                    totalDiscountCents = maxOf(adjustedItems.sumOf { it.discountCents }, totals.globalDiscountCents),
                    merchantName = merchantName,
                    spentAtMillis = spentAtMillis
                ),
                sourceLabel = "QR Code (SEFAZ)"
            )
        }

        // 2. If a verification / CAPTCHA gate is present and no structured receipt was loaded yet,
        // NEVER run a greedy fallback parser on the verification page!
        if (hasVerificationGate) {
            return QrReceiptResult.VerificationRequired(
                url = sourceUrl,
                message = "Este portal da SEFAZ pede confirmação humana (ex.: marcar a caixa de verificação). Confirme na tela a seguir para importar a nota."
            )
        }

        // 3. Secondary path for non-standard SEFAZ portals without CAPTCHA:
        // Parse cleaned visible text WITHOUT fallback max-number guessing (only explicit receipt totals or items)
        val textParsed = ReceiptParser.parseFromText(visibleText, allowFallbackMaxTotal = false)
        if (textParsed.items.isNotEmpty() || textParsed.totalCents != null) {
            return QrReceiptResult.Success(
                receipt = textParsed.copy(
                    merchantName = merchantName ?: textParsed.merchantName,
                    spentAtMillis = spentAtMillis ?: textParsed.spentAtMillis
                ),
                sourceLabel = "QR Code (SEFAZ)"
            )
        }

        // 4. Page probably requires JavaScript execution or interactive verification (common in SC / SP / MG portals)
        if (allowWebViewFallback && sourceUrl.isNotBlank()) {
            return QrReceiptResult.VerificationRequired(
                url = sourceUrl,
                message = "Abra a nota na página oficial da SEFAZ para concluir o carregamento ou verificação."
            )
        }

        return QrReceiptResult.Error(
            "Ainda não foram encontrados itens ou total da nota nesta página."
        )
    }

    private fun extractStructuredItems(doc: Document): List<ReceiptItem> {
        val parsedItems = mutableListOf<ReceiptItem>()
        val itemRows = doc.select("table#tabResult tr, tr[id^=Item], tr[id^=item]")
        for (row in itemRows) {
            val titleEl = row.selectFirst(".txtTit, .txtTit2, td.txtTit")
            val rawName = titleEl?.text()?.trim().orEmpty()
            val valueEl = row.select("span.valor, td.valor").lastOrNull()
            val rawValue = valueEl?.text()?.trim().orEmpty()
            val grossCents = parseStrictDecimalMoney(rawValue)

            if (rawName.isNotBlank() && grossCents != null && grossCents > 0L) {
                val rowText = row.text()
                val itemDiscMatch = HTML_SIGNED_DISCOUNT_REGEX.find(rowText)
                val itemDiscCents = itemDiscMatch?.let { parseStrictDecimalMoney(it.groupValues[1]) } ?: 0L
                val netCents = if (itemDiscCents in 1L until grossCents) grossCents - itemDiscCents else grossCents

                parsedItems += ReceiptItem(
                    id = UUID.randomUUID().toString(),
                    name = cleanMerchantName(rawName),
                    amountCents = netCents,
                    discountCents = if (itemDiscCents in 1L until grossCents) itemDiscCents else 0L
                )
            }
        }
        return parsedItems
    }

    private data class StructuredTotals(
        val payableCents: Long? = null,
        val grossTotalCents: Long? = null,
        val globalDiscountCents: Long = 0L
    )

    private fun extractStructuredTotals(doc: Document): StructuredTotals {
        var payableCents: Long? = null
        var grossTotalCents: Long? = null
        var globalDiscountCents = 0L

        // Select only leaf summary rows (never outer #totalNota containers that wrap multiple lines!)
        val candidateRows = doc.select("#totalNota > div, #linhaTotal, #totalNota tr, table.tottab tr, tr")
        for (el in candidateRows) {
            // Skip container elements that hold multiple nested summary rows
            if (el.select("#linhaTotal").size > 1 || el.select(".totalNumb").size > 1) continue

            val text = el.text().trim()
            if (text.isBlank() || text.length > 140) continue
            val upper = text.uppercase()

            // Never parse item counts, taxes, or change as totals
            if (
                upper.contains("QTD") ||
                upper.contains("QUANT") ||
                upper.contains("TRIBUT") ||
                upper.contains("IMPOST") ||
                upper.contains("TROCO")
            ) {
                continue
            }

            // Require strict decimal formatting (e.g. `85,90`), so integer counts like `1` are never R$ 1,00
            val numEl = el.selectFirst(".totalNumb, .txtMax, span.valor")
            val valueCents = numEl?.text()?.let(::parseStrictDecimalMoney)
                ?: HTML_MONEY_REGEX.findAll(text).lastOrNull()?.groupValues?.get(1)?.let(::parseStrictDecimalMoney)
                ?: continue

            when {
                upper.contains("VALOR A PAGAR") || upper.contains("TOTAL A PAGAR") -> {
                    payableCents = valueCents
                }
                upper.contains("VALOR TOTAL") || upper.contains("TOTAL DOS PRODUTOS") -> {
                    if (grossTotalCents == null) grossTotalCents = valueCents
                }
                upper.contains("DESCONTO") -> {
                    globalDiscountCents = valueCents
                }
            }
        }
        return StructuredTotals(
            payableCents = payableCents,
            grossTotalCents = grossTotalCents,
            globalDiscountCents = globalDiscountCents
        )
    }

    private fun extractVisibleText(doc: Document): String {
        val clone = doc.clone()
        clone.select("script, style, noscript, iframe, svg, head").remove()
        return clone.body()?.wholeText()?.lines()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.joinToString("\n")
            .orEmpty()
    }

    private fun parseStrictDecimalMoney(raw: String): Long? {
        val match = HTML_MONEY_REGEX.find(raw.trim()) ?: return null
        return ReceiptParser.parseMoneyMatchToCents(match.groupValues[1])
    }

    private fun extractBrazilianIssueDate(text: String): Long? {
        val dateTimeMatch = Regex("""(\d{2}/\d{2}/\d{4})\s+(\d{2}:\d{2}(?::\d{2})?)""").find(text)
        if (dateTimeMatch != null) {
            val dateStr = dateTimeMatch.groupValues[1]
            val timeStr = dateTimeMatch.groupValues[2]
            val pattern = if (timeStr.length == 8) "dd/MM/yyyy HH:mm:ss" else "dd/MM/yyyy HH:mm"
            runCatching {
                val ldt = LocalDateTime.parse("$dateStr $timeStr", DateTimeFormatter.ofPattern(pattern))
                return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        val dateOnlyMatch = Regex("""\b(\d{2}/\d{2}/\d{4})\b""").find(text)
        if (dateOnlyMatch != null) {
            runCatching {
                val ld = LocalDate.parse(dateOnlyMatch.groupValues[1], DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                return ld.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun cleanMerchantName(raw: String): String {
        val trimmed = raw.replace(Regex("""\s{2,}"""), " ").trim()
        val letters = trimmed.count { it.isLetter() }
        val uppers = trimmed.count { it.isUpperCase() }
        return if (letters > 0 && uppers.toFloat() / letters > 0.8f) {
            trimmed.lowercase().replaceFirstChar { it.uppercase() }.take(64)
        } else {
            trimmed.take(64)
        }
    }
}
