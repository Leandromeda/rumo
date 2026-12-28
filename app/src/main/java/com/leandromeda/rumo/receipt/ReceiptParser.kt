package com.leandromeda.rumo.receipt

import com.leandromeda.rumo.domain.model.ReceiptItem
import java.text.Normalizer
import java.util.UUID
import kotlin.math.abs

data class OcrLineBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(1).toFloat()
}

data class ParsedReceipt(
    val totalCents: Long?,
    val items: List<ReceiptItem>,
    val rawRows: List<String>
)

/**
 * Pure-Kotlin parser tailored for Brazilian receipts (NFC-e, SAT, cupom fiscal, restaurante,
 * supermercado, posto de combustível).
 *
 * Groups OCR bounding boxes into true horizontal rows so left-column product names align
 * accurately with right-column prices, supports both single-line and 2-line NFC-e item layouts,
 * and filters fiscal/payment noise cleanly.
 */
object ReceiptParser {

    // Matches Brazilian money formats like 12,50 | 1.250,90 | R$ 45,00 | 12.50
    private val MONEY_REGEX = Regex("""(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2}|\d+\.\d{2})(?!\d)""")
    private val LEADING_SEQ_AND_BARCODE = Regex("""^\s*(?:\d{1,4}\s+)?(?:\d{8,14}\s+)?""")
    private val QTY_CALC_LINE = Regex("""(?i)^\s*\d+(?:[.,]\d+)?\s*(?:un|und|kg|g|l|ml|cx|pc|pct|lt|m)?\s*[x×*]\s*(?:R\$\s*)?\d+[.,]\d{2}""")
    private val INLINE_QTY_UNIT = Regex("""(?i)\b\d+(?:[.,]\d+)?\s*(?:un|und|kg|g|l|ml|cx|pc|pct|lt)?\s*[x×*]\s*(?:R\$\s*)?\d+[.,]\d{2}.*$""")
    private val ONLY_DIGITS_OR_SYMBOLS = Regex("""^[\d\s.,:/\-*#()]+$""")

    private val HIGH_PRIORITY_TOTAL_KEYS = listOf(
        "VALOR A PAGAR",
        "TOTAL A PAGAR",
        "VALOR TOTAL",
        "TOTAL GERAL",
        "TOTAL LIQUIDO",
        "VLR TOTAL",
        "VLR A PAGAR"
    )

    private val GENERAL_TOTAL_KEYS = listOf(
        "TOTAL R$",
        "TOTAL:",
        "TOTAL "
    )

    private val NON_ITEM_KEYWORDS = listOf(
        "CNPJ", "CPF", "IE:", "IM:", "CHAVE DE ACESSO", "PROTOCOLO",
        "TRIBUTO", "TRIB.", "IMPOSTO", "ICMS", "PIS", "COFINS",
        "TROCO", "CARTAO", "CREDITO", "DEBITO", "PIX", "DINHEIRO",
        "FORMA PAGAMENTO", "FORMA DE PAGAMENTO", "VALOR PAGO", "RECEBIDO",
        "DESCONTO", "ACRESCIMO", "SUBTOTAL", "SUB-TOTAL", "TOTAL",
        "QTD. TOTAL", "QTDE TOTAL", "QTD TOTAL", "ITENS",
        "NFC-E", "NFCE", "DANFE", "SAT", "EXTRATO", "CUPOM FISCAL",
        "CONSUMIDOR", "CONSULTE PELA CHAVE", "WWW.", "HTTP",
        "OBRIGADO", "VOLTE SEMPRE", "DOCUMENTO AUXILIAR", "EMISSAO",
        "AUTORIZACAO", "SERIE", "NUMERO", "CAIXA", "OPERADOR", "VENDEDOR",
        "AV.", "RUA ", "ROD.", "CEP", "TEL:", "FONE", "MESA "
    )

    fun parseFromBoxes(boxes: List<OcrLineBox>): ParsedReceipt {
        val rows = reconstructVisualRows(boxes)
        return parseFromRows(rows)
    }

    fun parseFromText(rawText: String): ParsedReceipt {
        val rows = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return parseFromRows(rows)
    }

    internal fun reconstructVisualRows(boxes: List<OcrLineBox>): List<String> {
        val clean = boxes.filter { it.text.isNotBlank() }
        if (clean.isEmpty()) return emptyList()

        val sorted = clean.sortedBy { it.centerY }
        val grouped = mutableListOf<MutableList<OcrLineBox>>()

        for (box in sorted) {
            val match = grouped.lastOrNull { row ->
                val avgY = row.map { it.centerY }.average().toFloat()
                val avgH = row.map { it.height }.average().toFloat()
                abs(box.centerY - avgY) <= avgH * 0.62f
            }
            if (match != null) {
                match.add(box)
            } else {
                grouped.add(mutableListOf(box))
            }
        }

        return grouped.map { row ->
            row.sortedBy { it.left }
                .joinToString("  ") { it.text.trim() }
                .trim()
        }.filter { it.isNotBlank() }
    }

    internal fun parseFromRows(rows: List<String>): ParsedReceipt {
        val items = extractItems(rows)
        val explicitTotal = extractTotalCents(rows)
        val sumItems = items.sumOf { it.amountCents }.takeIf { it > 0L }

        val resolvedTotal = explicitTotal ?: sumItems ?: extractFallbackMaxCents(rows)
        return ParsedReceipt(
            totalCents = resolvedTotal,
            items = items,
            rawRows = rows
        )
    }

    private fun extractTotalCents(rows: List<String>): Long? {
        var bestPriority = Int.MAX_VALUE
        var bestAmount: Long? = null

        for (i in rows.indices) {
            val norm = normalizeForMatch(rows[i])
            if (norm.contains("QTD") || norm.contains("QUANT") || norm.contains("TRIBUT") || norm.contains("IMPOST")) {
                continue
            }

            val priority = when {
                HIGH_PRIORITY_TOTAL_KEYS.any { norm.contains(it) } -> 1
                norm == "TOTAL" || norm.startsWith("TOTAL ") || GENERAL_TOTAL_KEYS.any { norm.contains(it) } -> 2
                norm.contains("SUBTOTAL") || norm.contains("SUB-TOTAL") -> 3
                else -> continue
            }

            // Look for price on the same line first, then immediately next line
            val amountOnLine = extractLastMoneyCents(rows[i])
            val amount = amountOnLine ?: rows.getOrNull(i + 1)?.let { next ->
                val nextNorm = normalizeForMatch(next)
                if (!nextNorm.contains("TROCO") && !nextNorm.contains("TRIBUT")) {
                    extractLastMoneyCents(next)
                } else null
            }

            if (amount != null && amount > 0L) {
                // Prefer higher priority (smaller number), and for same priority prefer later line (final total)
                if (priority <= bestPriority) {
                    bestPriority = priority
                    bestAmount = amount
                }
            }
        }
        return bestAmount
    }

    private fun extractItems(rows: List<String>): List<ReceiptItem> {
        val result = mutableListOf<ReceiptItem>()
        var pendingDescription: String? = null

        for (i in rows.indices) {
            val row = rows[i].trim()
            if (row.isEmpty()) continue
            val norm = normalizeForMatch(row)

            // Stop item scanning once we hit the payment/total footer
            if (HIGH_PRIORITY_TOTAL_KEYS.any { norm.contains(it) } ||
                norm == "TOTAL" ||
                norm.startsWith("TOTAL ") ||
                norm.startsWith("TOTAL:") ||
                norm.contains("SUBTOTAL") ||
                norm.contains("FORMA PAGAMENTO") ||
                norm.contains("FORMA DE PAGAMENTO")
            ) {
                // Only stop if we already found items OR this is clearly a footer total
                if (result.isNotEmpty() || extractLastMoneyCents(row) != null) {
                    pendingDescription = null
                    continue
                }
            }

            if (isNoiseLine(norm)) {
                pendingDescription = null
                continue
            }

            val moneyMatches = MONEY_REGEX.findAll(row).toList()

            // Case 1: Quantity x Unit Price + Line Total line (paired with previous description line)
            if (QTY_CALC_LINE.containsMatchIn(row) && moneyMatches.isNotEmpty()) {
                val lineTotal = parseMoneyMatchToCents(moneyMatches.last().groupValues[1])
                val desc = pendingDescription
                if (desc != null && lineTotal != null && lineTotal in 1L..99_999_900L) {
                    result += ReceiptItem(
                        id = UUID.randomUUID().toString(),
                        name = desc,
                        amountCents = lineTotal
                    )
                }
                pendingDescription = null
                continue
            }

            // Case 2: Single-line item containing description AND price at the end
            if (moneyMatches.isNotEmpty()) {
                val lastMatch = moneyMatches.last()
                val amount = parseMoneyMatchToCents(lastMatch.groupValues[1])
                val prefix = row.substring(0, lastMatch.range.first).trim()
                val cleanedName = cleanItemName(prefix)

                if (amount != null && amount in 1L..99_999_900L && cleanedName != null) {
                    result += ReceiptItem(
                        id = UUID.randomUUID().toString(),
                        name = cleanedName,
                        amountCents = amount
                    )
                    pendingDescription = null
                } else if (pendingDescription != null && amount != null && amount in 1L..99_999_900L && prefix.isBlank()) {
                    // Price-only line right below an item description
                    result += ReceiptItem(
                        id = UUID.randomUUID().toString(),
                        name = pendingDescription,
                        amountCents = amount
                    )
                    pendingDescription = null
                } else {
                    pendingDescription = null
                }
                continue
            }

            // Case 3: No money on this line — could be Line 1 of a 2-line NFC-e item description
            val candidate = cleanItemName(row)
            pendingDescription = if (candidate != null && !isLikelyHeader(norm, i)) {
                candidate
            } else {
                null
            }
        }

        return result
    }

    private fun extractFallbackMaxCents(rows: List<String>): Long? {
        return rows.flatMap { row ->
            val norm = normalizeForMatch(row)
            if (norm.contains("CNPJ") || norm.contains("CPF") || norm.contains("CHAVE")) {
                emptyList()
            } else {
                MONEY_REGEX.findAll(row).mapNotNull { parseMoneyMatchToCents(it.groupValues[1]) }.toList()
            }
        }.maxOrNull()
    }

    private fun isNoiseLine(norm: String): Boolean {
        if (norm.length < 2) return true
        return NON_ITEM_KEYWORDS.any { key -> norm.contains(key) }
    }

    private fun isLikelyHeader(norm: String, lineIndex: Int): Boolean {
        if (lineIndex == 0 && (norm.contains("LTDA") || norm.contains("S/A") || norm.contains("ME") || norm.contains("EIRELI"))) {
            return true
        }
        return norm.contains("LTDA") || norm.contains("EIRELI") || norm.contains("SUPERMERCADO") ||
            norm.contains("RESTAURANTE") || norm.contains("POSTO ") || norm.contains("FARMACIA")
    }

    private fun cleanItemName(raw: String): String? {
        var text = raw
            .replace(LEADING_SEQ_AND_BARCODE, "")
            .replace(INLINE_QTY_UNIT, "")
            .replace(Regex("""(?i)\b(?:R\$|UN|UND|KG|LT|PC)\s*$"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim(' ', '-', ':', '.', '*', '|')

        // Remove trailing standalone quantity numbers e.g. "AGUA MINERAL 2"
        text = text.replace(Regex("""\s+\d{1,3}(?:[.,]\d{1,3})?$"""), "").trim()

        if (text.length < 2) return null
        if (ONLY_DIGITS_OR_SYMBOLS.matches(text)) return null
        if (!text.any { it.isLetter() }) return null

        // Convert ALL-CAPS thermal receipt text into clean sentence/title case
        val letterCount = text.count { it.isLetter() }
        val upperCount = text.count { it.isUpperCase() }
        if (letterCount > 0 && upperCount.toFloat() / letterCount > 0.8f) {
            text = text.lowercase().replaceFirstChar { it.uppercase() }
        }
        return text.take(64)
    }

    private fun extractLastMoneyCents(line: String): Long? {
        val last = MONEY_REGEX.findAll(line).lastOrNull() ?: return null
        return parseMoneyMatchToCents(last.groupValues[1])
    }

    internal fun parseMoneyMatchToCents(raw: String): Long? {
        val normalized = when {
            raw.contains(",") && raw.contains(".") -> raw.replace(".", "").replace(",", ".")
            raw.contains(",") -> raw.replace(",", ".")
            else -> raw
        }
        val value = normalized.toDoubleOrNull() ?: return null
        if (value <= 0.0 || value > 999_999.99) return null
        return Math.round(value * 100.0)
    }

    private fun normalizeForMatch(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .uppercase()
            .trim()
    }
}
