package com.leandromeda.rumo.receipt

import com.leandromeda.rumo.domain.model.ReceiptItem
import java.text.Normalizer
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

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
    val rawRows: List<String>,
    val totalDiscountCents: Long = 0L,
    val merchantName: String? = null,
    val spentAtMillis: Long? = null
)

/**
 * Pure-Kotlin parser tailored for Brazilian receipts (NFC-e, SAT, cupom fiscal, restaurante,
 * supermercado, posto de combustível, farmácia).
 *
 * Features:
 * - Spatial bounding-box row reconstruction aligning left-column descriptions with right-column prices.
 * - Single-line and 2-line NFC-e item extraction.
 * - Automatic per-item discount recognition (dedicated discount lines below an item, negative
 *   club/promo lines, and inline item discounts) adjusting each item's net price.
 * - Automatic proportional global discount distribution when a footer discount reduces the
 *   invoice total below the gross sum of extracted items.
 */
object ReceiptParser {

    // Matches money amounts with optional leading/trailing minus or parentheses
    private val SIGNED_MONEY_REGEX = Regex(
        """(?:\(\s*)?(?<neg1>-)?\s*(?:R\$\s*)?(?<val>\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2}|\d+\.\d{2})(?!\d)\s*(?<neg2>-)?(?:\s*\))?"""
    )
    private val MONEY_REGEX = Regex("""(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2}|\d+\.\d{2})(?!\d)""")
    private val LEADING_SEQ_AND_BARCODE = Regex("""^\s*(?:\d{1,4}\s+)?(?:\d{8,14}\s+)?""")
    private val LEADING_ITEM_SEQ = Regex("""^\s*\d{2,4}\s+\S""")
    private val QTY_CALC_LINE = Regex("""(?i)^\s*\d+(?:[.,]\d+)?\s*(?:un|und|kg|g|l|ml|cx|pc|pct|lt|m)?\s*[x×*]\s*(?:R\$\s*)?\d+[.,]\d{2}""")
    private val INLINE_QTY_UNIT = Regex("""(?i)\b\d+(?:[.,]\d+)?\s*(?:un|und|kg|g|l|ml|cx|pc|pct|lt)?\s*[x×*]\s*(?:R\$\s*)?\d+[.,]\d{2}.*$""")
    private val INLINE_DESC_TOKEN = Regex("""(?i)\b(?:desc(?:onto)?\.?|vlr\.?\s*desc\.?)\s*[:=-]?\s*-?\s*(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2}|\d+\.\d{2})""")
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

    private val ITEM_DISCOUNT_KEYWORDS = listOf(
        "DESCONTO",
        "DESC.",
        "DESC ",
        "VLR DESC",
        "VL DESC",
        "ECONOMIA",
        "CLUBE",
        "FIDELIDADE",
        "PROMO",
        "OFERTA",
        "ABATIMENTO"
    )

    private val GLOBAL_DISCOUNT_KEYS = listOf(
        "DESCONTO TOTAL",
        "TOTAL DESCONTO",
        "TOTAL DE DESCONTO",
        "DESCONTOS R$",
        "DESCONTO R$",
        "DESCONTOS:",
        "DESCONTO:",
        "VALOR DESCONTO",
        "VLR DESCONTO"
    )

    private val NON_ITEM_KEYWORDS = listOf(
        "CNPJ", "CPF", "IE:", "IM:", "CHAVE DE ACESSO", "PROTOCOLO",
        "TRIBUTO", "TRIB.", "IMPOSTO", "ICMS", "PIS", "COFINS",
        "TROCO", "CARTAO", "CREDITO", "DEBITO", "PIX", "DINHEIRO",
        "FORMA PAGAMENTO", "FORMA DE PAGAMENTO", "VALOR PAGO", "RECEBIDO",
        "ACRESCIMO", "SUBTOTAL", "SUB-TOTAL", "TOTAL",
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
        val extraction = extractItemsAndFooterDiscount(rows)
        val explicitTotal = extractTotalCents(rows)
        var items = extraction.items
        val itemLevelDiscounts = items.sumOf { it.discountCents }
        val footerDiscount = extraction.footerDiscountCents

        // If a global footer discount exists and wasn't already reflected per item,
        // distribute it proportionally across items when items sum to the gross total.
        if (
            items.isNotEmpty() &&
            footerDiscount > 0L &&
            itemLevelDiscounts == 0L &&
            explicitTotal != null
        ) {
            val itemsSum = items.sumOf { it.amountCents }
            if (itemsSum > explicitTotal && abs((itemsSum - footerDiscount) - explicitTotal) <= 5L) {
                items = distributeGlobalDiscount(items, footerDiscount)
            }
        }

        val sumItems = items.sumOf { it.amountCents }.takeIf { it > 0L }
        val resolvedTotal = explicitTotal ?: sumItems ?: extractFallbackMaxCents(rows)
        val totalDiscounts = maxOf(items.sumOf { it.discountCents }, footerDiscount)

        return ParsedReceipt(
            totalCents = resolvedTotal,
            items = items,
            rawRows = rows,
            totalDiscountCents = totalDiscounts
        )
    }

    /**
     * Proportionally distributes [globalDiscountCents] across [items] using largest-remainder
     * rounding so integer cent sums remain exact.
     */
    internal fun distributeGlobalDiscount(
        items: List<ReceiptItem>,
        globalDiscountCents: Long
    ): List<ReceiptItem> {
        val grossSum = items.sumOf { it.amountCents }
        if (grossSum <= 0L || globalDiscountCents <= 0L) return items
        val cappedDiscount = min(globalDiscountCents, grossSum)

        data class Share(val index: Int, val base: Long, val remainder: Double)

        val shares = items.mapIndexed { idx, item ->
            val exact = cappedDiscount.toDouble() * item.amountCents.toDouble() / grossSum.toDouble()
            val base = exact.toLong()
            Share(idx, base, exact - base)
        }

        var remaining = (cappedDiscount - shares.sumOf { it.base }).toInt()
        val extraByIdx = mutableMapOf<Int, Long>()
        shares.sortedByDescending { it.remainder }.forEach { s ->
            if (remaining > 0) {
                extraByIdx[s.index] = 1L
                remaining--
            }
        }

        return items.mapIndexed { idx, item ->
            val disc = min(item.amountCents, shares[idx].base + (extraByIdx[idx] ?: 0L))
            item.copy(
                amountCents = (item.amountCents - disc).coerceAtLeast(0L),
                discountCents = item.discountCents + disc
            )
        }
    }

    private data class ItemExtraction(
        val items: List<ReceiptItem>,
        val footerDiscountCents: Long
    )

    private fun extractTotalCents(rows: List<String>): Long? {
        var bestPriority = Int.MAX_VALUE
        var bestAmount: Long? = null

        for (i in rows.indices) {
            val norm = normalizeForMatch(rows[i])
            if (norm.contains("QTD") || norm.contains("QUANT") || norm.contains("TRIBUT") || norm.contains("IMPOST") || norm.contains("DESCONTO")) {
                continue
            }

            val priority = when {
                HIGH_PRIORITY_TOTAL_KEYS.any { norm.contains(it) } -> 1
                norm == "TOTAL" || norm.startsWith("TOTAL ") || GENERAL_TOTAL_KEYS.any { norm.contains(it) } -> 2
                norm.contains("SUBTOTAL") || norm.contains("SUB-TOTAL") -> 3
                else -> continue
            }

            val amountOnLine = extractLastMoneyCents(rows[i])
            val amount = amountOnLine ?: rows.getOrNull(i + 1)?.let { next ->
                val nextNorm = normalizeForMatch(next)
                if (!nextNorm.contains("TROCO") && !nextNorm.contains("TRIBUT") && !nextNorm.contains("DESCONTO")) {
                    extractLastMoneyCents(next)
                } else null
            }

            if (amount != null && amount > 0L) {
                if (priority <= bestPriority) {
                    bestPriority = priority
                    bestAmount = amount
                }
            }
        }
        return bestAmount
    }

    private fun extractItemsAndFooterDiscount(rows: List<String>): ItemExtraction {
        val result = mutableListOf<ReceiptItem>()
        var pendingDescription: String? = null
        var inFooter = false
        var footerDiscountCents = 0L

        for (i in rows.indices) {
            val row = rows[i].trim()
            if (row.isEmpty()) continue
            val norm = normalizeForMatch(row)

            // Detect entry into the receipt footer section
            if (
                HIGH_PRIORITY_TOTAL_KEYS.any { norm.contains(it) } ||
                norm == "TOTAL" ||
                norm.startsWith("TOTAL ") ||
                norm.startsWith("TOTAL:") ||
                norm.contains("SUBTOTAL") ||
                norm.contains("SUB-TOTAL") ||
                norm.contains("QTD. TOTAL") ||
                norm.contains("QTD TOTAL") ||
                norm.contains("QTDE TOTAL") ||
                norm.contains("FORMA PAGAMENTO") ||
                norm.contains("FORMA DE PAGAMENTO")
            ) {
                if (result.isNotEmpty() || extractLastMoneyCents(row) != null) {
                    inFooter = true
                    pendingDescription = null
                    continue
                }
            }

            // Inside footer: capture global discount line if present
            if (inFooter) {
                if (norm.contains("DESCONTO") || norm.startsWith("DESC.") || norm.startsWith("DESC ")) {
                    val disc = extractSignedMoney(row).lastOrNull()?.first
                    if (disc != null && disc > 0L) {
                        footerDiscountCents = disc
                    }
                }
                continue
            }

            // Check explicit global discount line even before TOTAL
            if (GLOBAL_DISCOUNT_KEYS.any { norm.startsWith(it) || norm.contains(it) } && result.isNotEmpty()) {
                val disc = extractSignedMoney(row).lastOrNull()?.first
                if (disc != null && disc > 0L) {
                    footerDiscountCents = disc
                    pendingDescription = null
                    continue
                }
            }

            // Per-item discount line immediately following a parsed item
            val signedAmounts = extractSignedMoney(row)
            val isQtyLine = QTY_CALC_LINE.containsMatchIn(row)
            val startsWithItemSeq = LEADING_ITEM_SEQ.containsMatchIn(row)
            val isExplicitItemDiscount = ITEM_DISCOUNT_KEYWORDS.any { norm.contains(it) }
            val startsWithDiscountKeyword = ITEM_DISCOUNT_KEYWORDS.any { norm.startsWith(it.trim()) }
            val isStandaloneNegativeLine = signedAmounts.size == 1 && signedAmounts.first().second
            val isDedicatedDiscountLine = !isQtyLine && !startsWithItemSeq && pendingDescription == null && (
                isStandaloneNegativeLine ||
                (isExplicitItemDiscount && (signedAmounts.size == 1 || startsWithDiscountKeyword))
            )
            if (isDedicatedDiscountLine && result.isNotEmpty() && signedAmounts.isNotEmpty()) {
                val discCents = signedAmounts.last().first
                val lastIdx = result.lastIndex
                val lastItem = result[lastIdx]
                if (discCents in 1L..lastItem.amountCents) {
                    result[lastIdx] = lastItem.copy(
                        amountCents = (lastItem.amountCents - discCents).coerceAtLeast(0L),
                        discountCents = lastItem.discountCents + discCents
                    )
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
                val desc = pendingDescription
                if (desc != null) {
                    val parsedLine = resolveAmountAndInlineDiscount(row, moneyMatches)
                    if (parsedLine != null) {
                        result += ReceiptItem(
                            id = UUID.randomUUID().toString(),
                            name = desc,
                            amountCents = parsedLine.first,
                            discountCents = parsedLine.second
                        )
                    }
                }
                pendingDescription = null
                continue
            }

            // Case 2: Single-line item containing description AND price (plus optional inline discount)
            if (moneyMatches.isNotEmpty()) {
                val inlineDescMatch = INLINE_DESC_TOKEN.find(row)
                val firstPriceIndex = moneyMatches.first().range.first
                val nameCutIndex = minOf(
                    inlineDescMatch?.range?.first ?: Int.MAX_VALUE,
                    if (moneyMatches.size >= 2 && inlineDescMatch != null) firstPriceIndex else moneyMatches.last().range.first
                )
                val prefix = row.substring(0, nameCutIndex).trim()
                val cleanedName = cleanItemName(prefix)
                val parsedLine = resolveAmountAndInlineDiscount(row, moneyMatches)

                if (parsedLine != null && cleanedName != null) {
                    result += ReceiptItem(
                        id = UUID.randomUUID().toString(),
                        name = cleanedName,
                        amountCents = parsedLine.first,
                        discountCents = parsedLine.second
                    )
                    pendingDescription = null
                } else if (pendingDescription != null && parsedLine != null && prefix.isBlank()) {
                    result += ReceiptItem(
                        id = UUID.randomUUID().toString(),
                        name = pendingDescription,
                        amountCents = parsedLine.first,
                        discountCents = parsedLine.second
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

        return ItemExtraction(items = result, footerDiscountCents = footerDiscountCents)
    }

    /**
     * Resolves (netAmountCents, inlineDiscountCents) for an item line.
     * - Handles `SHAMPOO 25,00 DESC 5,00` -> (2000, 500)
     * - Handles `2 UN X 15,00 DESC 3,00 27,00` -> (2700, 300) without double-subtracting
     * - Handles `SHAMPOO 25,00 -5,00` -> (2000, 500)
     */
    private fun resolveAmountAndInlineDiscount(
        row: String,
        moneyMatches: List<MatchResult>
    ): Pair<Long, Long>? {
        if (moneyMatches.isEmpty()) return null
        val inlineDesc = INLINE_DESC_TOKEN.find(row)
        if (inlineDesc != null) {
            val discCents = parseMoneyMatchToCents(inlineDesc.groupValues[1]) ?: 0L
            val lastMatch = moneyMatches.last()
            val lastVal = parseMoneyMatchToCents(lastMatch.groupValues[1]) ?: return null

            // Check if the rightmost number IS the discount itself (e.g. "ITEM 25,00 DESC 5,00")
            val discountIsAtEnd = inlineDesc.range.last >= lastMatch.range.last - 1
            return if (discountIsAtEnd && moneyMatches.size >= 2) {
                val gross = parseMoneyMatchToCents(moneyMatches[moneyMatches.size - 2].groupValues[1]) ?: return null
                val net = (gross - discCents).coerceAtLeast(0L)
                net to min(discCents, gross)
            } else {
                // Rightmost number is already the net total after discount (e.g. "2 X 15,00 DESC 3,00 27,00")
                lastVal to discCents
            }
        }

        // Check for trailing negative discount on same line: "ITEM 25,00 -5,00"
        val signed = extractSignedMoney(row)
        if (signed.size == 2 && !signed[0].second && signed[1].second) {
            val gross = signed[0].first
            val disc = signed[1].first
            if (disc in 1L..gross) {
                return (gross - disc) to disc
            }
        }

        val amount = parseMoneyMatchToCents(moneyMatches.last().groupValues[1]) ?: return null
        if (amount !in 1L..99_999_900L) return null
        return amount to 0L
    }

    /**
     * Returns list of (positiveAmountCents, isNegative) pairs found on [line].
     */
    private fun extractSignedMoney(line: String): List<Pair<Long, Boolean>> {
        return SIGNED_MONEY_REGEX.findAll(line).mapNotNull { m ->
            val rawVal = m.groups["val"]?.value ?: return@mapNotNull null
            val cents = parseMoneyMatchToCents(rawVal) ?: return@mapNotNull null
            val isNeg = m.groups["neg1"] != null ||
                m.groups["neg2"] != null ||
                (m.value.startsWith("(") && m.value.endsWith(")"))
            cents to isNeg
        }.toList()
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
