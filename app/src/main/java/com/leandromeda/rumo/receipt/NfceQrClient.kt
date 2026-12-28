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
    data class CaptchaRequired(val message: String) : QrReceiptResult
    data class Error(val message: String) : QrReceiptResult
}

/**
 * Fetches and parses Brazilian NFC-e (SEFAZ portal URLs) and offline SAT-CF-e (SP) QR Codes.
 *
 * - For SAT-CF-e pipe-delimited QR codes (`key|YYYYMMDDHHMMSS|total|cpf|sig`), extracts
 *   exact total and purchase timestamp completely offline.
 * - For NFC-e SEFAZ URLs (SVRS / SC / SP / PR / RS / RJ / MG / etc.), fetches the public
 *   fiscal receipt HTML and parses exact merchant name, date, items, per-item/global discounts,
 *   and final payable total.
 * - If a SEFAZ portal presents a CAPTCHA / anti-bot gate, reports [QrReceiptResult.CaptchaRequired]
 *   cleanly without attempting any bypass.
 */
object NfceQrClient {

    private val cookieStore = mutableMapOf<String, MutableList<Cookie>>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .cookieJar(object : CookieJar {
                override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                    cookieStore[url.host] = cookies.toMutableList()
                }

                override fun loadForRequest(url: HttpUrl): List<Cookie> =
                    cookieStore[url.host].orEmpty()
            })
            .build()
    }

    suspend fun resolveQrContent(rawQr: String): QrReceiptResult = withContext(Dispatchers.IO) {
        val trimmed = rawQr.trim()
        if (trimmed.isBlank()) {
            return@withContext QrReceiptResult.Error("QR Code vazio.")
        }

        // 1. Offline SAT-CF-e (SP) pipe-delimited format: 44-digit key | yyyyMMddHHmmss | total | ...
        parseSatPipeQr(trimmed)?.let { satReceipt ->
            return@withContext QrReceiptResult.Success(satReceipt, "Cupom SAT (offline)")
        }

        // 2. Online NFC-e SEFAZ URL
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return@withContext QrReceiptResult.Error("Este QR Code não parece ser de uma nota fiscal (NFC-e ou SAT).")
        }

        val html = try {
            val request = Request.Builder()
                .url(trimmed)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.5")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext QrReceiptResult.Error(
                        "Portal da SEFAZ indisponível no momento (HTTP ${response.code}). Use a foto/OCR."
                    )
                }
                response.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            return@withContext QrReceiptResult.Error(
                "Sem conexão com o portal da SEFAZ. Verifique a internet ou use a câmera/OCR offline."
            )
        }

        parseNfceHtml(html)
    }

    /**
     * Parses Brazilian SAT-CF-e (SP) QR code content offline:
     * `35241212345678000199590001234567890123456789|20261227193000|148.50|12345678901|base64...`
     */
    internal fun parseSatPipeQr(raw: String): ParsedReceipt? {
        val parts = raw.split("|")
        if (parts.size < 3) return null
        val keyDigits = parts[0].filter { it.isDigit() }
        if (keyDigits.length != 44) return null

        val totalCents = ReceiptParser.parseMoneyMatchToCents(parts[2].trim()) ?: return null
        val dateRaw = parts[1].trim()
        val spentAtMillis = runCatching {
            if (dateRaw.length == 14) {
                val ldt = LocalDateTime.parse(dateRaw, DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } else if (dateRaw.length >= 8) {
                val ld = LocalDate.parse(dateRaw.take(8), DateTimeFormatter.ofPattern("yyyyMMdd"))
                ld.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            } else null
        }.getOrNull()

        return ParsedReceipt(
            totalCents = totalCents,
            items = emptyList(),
            rawRows = listOf(raw),
            spentAtMillis = spentAtMillis
        )
    }

    internal fun parseNfceHtml(html: String): QrReceiptResult {
        if (html.isBlank()) {
            return QrReceiptResult.Error("Resposta vazia do portal da SEFAZ.")
        }

        val lower = html.lowercase()
        val hasCaptchaMarker = lower.contains("g-recaptcha") ||
            lower.contains("hcaptcha") ||
            lower.contains("cf-turnstile") ||
            lower.contains("digite os caracteres") ||
            lower.contains("nao sou um robo") ||
            lower.contains("não sou um robô")

        val doc = Jsoup.parse(html)

        // Extract merchant name across common SEFAZ layouts (SVRS, SC, SP, PR, RS, RJ, MG)
        val merchantName = listOf(
            "#u20",
            ".txtTopo",
            "#conteudo .txtTopo",
            ".NFCCabecalho_SubTitulo",
            "div.txtCenter > div.txtTopo"
        ).firstNotNullOfOrNull { sel ->
            doc.selectFirst(sel)?.text()?.trim()?.takeIf { it.length >= 2 }
        }?.let(::cleanMerchantName)

        // Extract items from standard SEFAZ tables (#tabResult / tr[id^=Item])
        val parsedItems = mutableListOf<ReceiptItem>()
        val itemRows = doc.select("table#tabResult tr, tr[id^=Item], tr[id^=item]")
        for (row in itemRows) {
            val titleEl = row.selectFirst(".txtTit, .txtTit2, td.txtTit")
            val rawName = titleEl?.text()?.trim().orEmpty()
            val valueEl = row.select("span.valor, td.valor").lastOrNull()
            val rawValue = valueEl?.text()?.trim().orEmpty()
            val grossCents = ReceiptParser.parseMoneyMatchToCents(rawValue)

            if (rawName.isNotBlank() && grossCents != null && grossCents > 0L) {
                // Check for per-item discount inside the row if the state portal exposes it
                val rowText = row.text()
                val itemDiscMatch = Regex("""(?i)desc(?:onto)?\.?\s*[:=-]?\s*-?\s*(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2})""")
                    .find(rowText)
                val itemDiscCents = itemDiscMatch?.let { ReceiptParser.parseMoneyMatchToCents(it.groupValues[1]) } ?: 0L
                val netCents = if (itemDiscCents in 1L until grossCents) grossCents - itemDiscCents else grossCents

                parsedItems += ReceiptItem(
                    id = UUID.randomUUID().toString(),
                    name = cleanMerchantName(rawName),
                    amountCents = netCents,
                    discountCents = if (itemDiscCents in 1L until grossCents) itemDiscCents else 0L
                )
            }
        }

        // Extract totals & global discounts from #totalNota or summary rows
        var payableCents: Long? = null
        var grossTotalCents: Long? = null
        var globalDiscountCents = 0L

        val totalLines = doc.select("#totalNota #linhaTotal, #totalNota div, .totalNumb, tr")
        for (el in totalLines) {
            val text = el.text().trim()
            if (text.isBlank() || text.length > 140) continue
            val upper = text.uppercase()
            val numEl = el.selectFirst(".totalNumb, .txtMax, span.valor")
            val valueCents = numEl?.text()?.let { ReceiptParser.parseMoneyMatchToCents(it) }
                ?: Regex("""(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2})""")
                    .findAll(text).lastOrNull()?.groupValues?.get(1)
                    ?.let { ReceiptParser.parseMoneyMatchToCents(it) }

            if (valueCents == null) continue
            when {
                upper.contains("VALOR A PAGAR") || upper.contains("TOTAL A PAGAR") -> payableCents = valueCents
                upper.contains("VALOR TOTAL") -> if (grossTotalCents == null) grossTotalCents = valueCents
                upper.contains("DESCONTO") -> globalDiscountCents = valueCents
            }
        }

        // Extract issue date (dd/MM/yyyy HH:mm:ss or dd/MM/yyyy)
        val bodyText = doc.body()?.text().orEmpty()
        val spentAtMillis = extractBrazilianIssueDate(bodyText)

        // If structured selectors missed (some custom state portals), fall back to plain-text ReceiptParser
        val finalReceipt = if (parsedItems.isNotEmpty() || payableCents != null || grossTotalCents != null) {
            val resolvedTotal = payableCents ?: grossTotalCents ?: parsedItems.sumOf { it.amountCents }.takeIf { it > 0L }
            val adjustedItems = if (
                parsedItems.isNotEmpty() &&
                globalDiscountCents > 0L &&
                parsedItems.sumOf { it.discountCents } == 0L &&
                resolvedTotal != null
            ) {
                val sum = parsedItems.sumOf { it.amountCents }
                if (sum > resolvedTotal && abs((sum - globalDiscountCents) - resolvedTotal) <= 5L) {
                    ReceiptParser.distributeGlobalDiscount(parsedItems, globalDiscountCents)
                } else parsedItems
            } else {
                parsedItems
            }

            ParsedReceipt(
                totalCents = resolvedTotal,
                items = adjustedItems,
                rawRows = emptyList(),
                totalDiscountCents = maxOf(adjustedItems.sumOf { it.discountCents }, globalDiscountCents),
                merchantName = merchantName,
                spentAtMillis = spentAtMillis
            )
        } else {
            val textFallback = ReceiptParser.parseFromText(doc.body()?.wholeText().orEmpty())
            textFallback.copy(
                merchantName = merchantName,
                spentAtMillis = spentAtMillis
            )
        }

        if (finalReceipt.totalCents == null && finalReceipt.items.isEmpty()) {
            return if (hasCaptchaMarker) {
                QrReceiptResult.CaptchaRequired(
                    "Este portal da SEFAZ pediu verificação humana (CAPTCHA). Use a opção Câmera ou Galeria para ler pela foto."
                )
            } else {
                QrReceiptResult.Error(
                    "Não foi possível extrair os dados desta nota pelo QR Code. Tente tirar foto pela Câmera."
                )
            }
        }

        return QrReceiptResult.Success(finalReceipt, "QR Code (SEFAZ)")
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
