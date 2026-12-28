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
 * Discount rule (OCR):
 * - ONLY numbers explicitly preceded by a minus sign (`-`, `−`, `–`, `—`, optionally around `R$`)
 *   are treated as discounts. Positive numbers (such as already-discounted item totals) are NEVER
 *   treated as discounts.
 * - Handles:
 *   1. Dedicated discount lines right below an item (`DESCONTO -4,90`, `-4,90`, or
 *      `DESCONTO -4,90  20,00` where `20,00` is the already-discounted net value).
 *   2. Inline minus-preceded discounts on the item line (`ITEM 80,00 -10,00`,
 *      `ITEM 80,00 -10,00 70,00`, `2 UN X 15,00 -3,00 27,00`, `2 UN X 15,00 30,00 -3,00`).
 *   3. Footer global discounts preceded by minus (`DESCONTOS -10,00`) proportionally distributed
 *      across items when items sum to the gross total and no per-item discounts were applied.
 */
object ReceiptParser {

    internal data class SignedMoney(
        val cents: Long,
        val isNegative: Boolean,
        val startIndex: Int,
        val endIndex: Int
    )

    // Matches monetary amounts with optional PRECEDING minus sign (-, −, –, —) before or after R$
    private val SIGNED_MONEY_REGEX = Regex(
        """(?<!\d)(?:(?<negBefore>[-−–—])\s*(?:R\$\s*)?|(?:R\$\s*)(?<negAfter>[-−–—])\s*|(?:R\$\s*))?(?<val>\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2}|\d+\.\d{2})(?!\d)"""
    )
    private val MONEY_REGEX = Regex("""(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*,\d{2}|\d+,\d{2}|\d+\.\d{2})(?!\d)""")
    private val LEADING_SEQ_AND_BARCODE = Regex("""^\s*(?:\d{1,4}\s+)?(?:\d{8,14}\s+)?""")
    private val LEADING_ITEM_SEQ = Regex("""^\s*\d{2,4}\s+\S""")
    private val QTY_CALC_LINE = Regex("""(?i)^\s*\d+(?:[.,]\d+)?\s*(?:un|und|kg|g|l|ml|cx|pc|pct|lt|m)?\s*[x×*]\s*(?:R\$\s*)?\d+[.,]\d{2}""")
    private val INLINE_QTY_UNIT = Regex("""(?i)\b\d+(?:[.,]\d+)?\s*(?:un|und|kg|g|l|ml|cx|pc|pct|lt)?\s*[x×*]\s*(?:R\$\s*)?\d+[.,]\d{2}.*$""")
    private val TRAILING_DESC_LABEL = Regex("""(?i)\b(?:desc(?:onto)?\.?|vlr\.?\s*desc\.?|vl\.?\s*desc\.?)\s*[:=-]?\s*$""")
    private val ONLY_DIGITS_OR_SYMBOLS = Regex("""^[\d\s.,:/\-−–—*#()]+$""")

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
        "DESC:",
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
        return parseFromRows(rows, allowFallbackMaxTotal = true)
    }

    fun parseFromText(rawText: String, allowFallbackMaxTotal: Boolean = true): ParsedReceipt {
        val rows = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return parseFromRows(rows, allowFallbackMaxTotal = allowFallbackMaxTotal)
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

    internal fun parseFromRows(
        rows: List<String>,
        allowFallbackMaxTotal: Boolean = true
    ): ParsedReceipt {
        val extraction = extractItemsAndFooterDiscount(rows)
        val explicitTotal = extractTotalCents(rows)
        var items = extraction.items
        val itemLevelDiscounts = items.sumOf { it.discountCents }
        val footerDiscount = extraction.footerDiscountCents

        // Self-check against explicit total: if per-item discounts were subtracted from lines
        // that ALREADY showed net prices, gross sum (amount + discount) will equal explicitTotal
        // while net sum equals explicitTotal - itemLevelDiscounts. Restore net amounts without losing discount info.
        if (items.isNotEmpty() && itemLevelDiscounts > 0L && explicitTotal != null) {
            val netSum = items.sumOf { it.amountCents }
            val grossSum = items.sumOf { it.amountCents + it.discountCents }
            if (abs(grossSum - explicitTotal) <= 5L && abs(netSum - explicitTotal) > 5L) {
                items = items.map { item ->
                    if (item.discountCents > 0L) {
                        item.copy(amountCents = item.amountCents + item.discountCents)
                    } else item
                }
            }
        }

        // If a global minus-preceded footer discount exists and wasn't already reflected per item,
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
        val resolvedTotal = explicitTotal
            ?: sumItems
            ?: if (allowFallbackMaxTotal) extractFallbackMaxCents(rows) else null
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
            if (norm.contains("QTD") || norm.contains("QUANT") || norm.contains("TRIBUT") || norm.contains("IMPOST")) {
                continue
            }
            val isHighPriority = HIGH_PRIORITY_TOTAL_KEYS.any { norm.contains(it) }
            if (norm.contains("DESCONTO") && !isHighPriority) {
                continue
            }

            val priority = when {
                isHighPriority -> 1
                norm == "TOTAL" || norm.startsWith("TOTAL ") || GENERAL_TOTAL_KEYS.any { norm.contains(it) } -> 2
                norm.contains("SUBTOTAL") || norm.contains("SUB-TOTAL") -> 3
                else -> continue
            }

            // Always pick the last POSITIVE (non-negative) monetary amount for the receipt total
            val amountOnLine = extractLastPositiveMoneyCents(rows[i])
            val amount = amountOnLine ?: rows.getOrNull(i + 1)?.let { next ->
                val nextNorm = normalizeForMatch(next)
                if (!nextNorm.contains("TROCO") && !nextNorm.contains("TRIBUT") && !nextNorm.contains("DESCONTO")) {
                    extractLastPositiveMoneyCents(next)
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
                if (result.isNotEmpty() || extractLastPositiveMoneyCents(row) != null) {
                    inFooter = true
                    pendingDescription = null
                    // Also check if a minus-preceded discount appears on this same footer row
                    if (norm.contains("DESCONTO") || norm.contains("DESC.") || norm.contains("DESC ")) {
                        val negDisc = extractSignedMoney(row).firstOrNull { it.isNegative }?.cents
                        if (negDisc != null && negDisc > 0L) {
                            footerDiscountCents = negDisc
                        }
                    }
                    continue
                }
            }

            // Inside footer: ONLY capture minus-preceded discount values
            if (inFooter) {
                if (norm.contains("DESCONTO") || norm.startsWith("DESC.") || norm.startsWith("DESC ")) {
                    val negDisc = extractSignedMoney(row).firstOrNull { it.isNegative }?.cents
                    if (negDisc != null && negDisc > 0L) {
                        footerDiscountCents = negDisc
                    }
                }
                continue
            }

            val signedAmounts = extractSignedMoney(row)

            // Explicit global discount line before TOTAL — ONLY if value is preceded by minus sign
            if (GLOBAL_DISCOUNT_KEYS.any { norm.startsWith(it) || norm.contains(it) } && result.isNotEmpty()) {
                val negDisc = signedAmounts.firstOrNull { it.isNegative }?.cents
                if (negDisc != null && negDisc > 0L) {
                    footerDiscountCents = negDisc
                }
                pendingDescription = null
                continue
            }

            // Dedicated per-item discount line immediately following a parsed item.
            // STRICT RULE: Must contain a number explicitly preceded by `-`.
            // Positive numbers (like the net total printed beside `-4,90`) are NEVER used as the discount!
            val isQtyLine = QTY_CALC_LINE.containsMatchIn(row)
            val startsWithItemSeq = LEADING_ITEM_SEQ.containsMatchIn(row)
            val firstNeg = signedAmounts.firstOrNull { it.isNegative }

            if (firstNeg != null && !isQtyLine && !startsWithItemSeq && pendingDescription == null && result.isNotEmpty()) {
                val hasPositiveBeforeNeg = signedAmounts.any { !it.isNegative && it.startIndex < firstNeg.startIndex }
                if (!hasPositiveBeforeNeg) {
                    val prefixBeforeNeg = row.substring(0, firstNeg.startIndex).trim()
                    val prefixNorm = normalizeForMatch(prefixBeforeNeg)
                    val prefixHasNoLetters = !prefixBeforeNeg.any { it.isLetter() }
                    val prefixHasDiscountKeyword = ITEM_DISCOUNT_KEYWORDS.any { prefixNorm.contains(it) }

                    if (prefixHasNoLetters || prefixHasDiscountKeyword) {
                        val discCents = firstNeg.cents
                        val netAfter = signedAmounts
                            .lastOrNull { !it.isNegative && it.startIndex > firstNeg.endIndex }
                            ?.cents
                        val lastIdx = result.lastIndex
                        val lastItem = result[lastIdx]

                        if (netAfter != null) {
                            // Line shows BOTH `-discount` AND the net total (e.g. "DESC -4,90  20,00")
                            when {
                                abs((lastItem.amountCents - discCents) - netAfter) <= 2L -> {
                                    result[lastIdx] = lastItem.copy(
                                        amountCents = netAfter,
                                        discountCents = lastItem.discountCents + discCents
                                    )
                                }
                                abs(lastItem.amountCents - netAfter) <= 2L -> {
                                    // Item line already had net price; record discount without double-subtracting
                                    result[lastIdx] = lastItem.copy(
                                        discountCents = lastItem.discountCents + discCents
                                    )
                                }
                                discCents in 1L..lastItem.amountCents -> {
                                    result[lastIdx] = lastItem.copy(
                                        amountCents = (lastItem.amountCents - discCents).coerceAtLeast(0L),
                                        discountCents = lastItem.discountCents + discCents
                                    )
                                }
                            }
                            pendingDescription = null
                            continue
                        } else if (discCents in 1L..lastItem.amountCents) {
                            // Line shows ONLY `-discount` (e.g. "DESCONTO -4,90" or "-4,90")
                            result[lastIdx] = lastItem.copy(
                                amountCents = (lastItem.amountCents - discCents).coerceAtLeast(0L),
                                discountCents = lastItem.discountCents + discCents
                            )
                            pendingDescription = null
                            continue
                        }
                    }
                }
            }

            // Skip positive-only discount summary lines (e.g., "DESCONTO 0,00" or "DESC. 10,00")
            // so they don't get mistakenly added as purchased items
            val startsWithExplicitDiscountLabel = norm.startsWith("DESCONTO") ||
                norm.startsWith("DESC.") ||
                norm.startsWith("DESC ") ||
                norm.startsWith("DESC:") ||
                norm.startsWith("VLR DESC") ||
                norm.startsWith("VL DESC") ||
                norm.startsWith("ABATIMENTO") ||
                norm.startsWith("ECONOMIA")
            if (startsWithExplicitDiscountLabel && !startsWithItemSeq && !isQtyLine) {
                pendingDescription = null
                continue
            }

            if (isNoiseLine(norm)) {
                pendingDescription = null
                continue
            }

            // Case 1: Quantity x Unit Price + Line Total line (paired with previous description line)
            if (isQtyLine && signedAmounts.isNotEmpty()) {
                val desc = pendingDescription
                if (desc != null) {
                    val parsedLine = resolveAmountAndInlineDiscount(signedAmounts)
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

            // Case 2: Single-line item containing description AND price (plus optional minus-preceded inline discount)
            if (signedAmounts.isNotEmpty()) {
                val inlineQtyMatch = INLINE_QTY_UNIT.find(row)
                val hasInlineNegative = signedAmounts.any { it.isNegative } && signedAmounts.size >= 2
                val nameCutIndex = when {
                    inlineQtyMatch != null -> inlineQtyMatch.range.first
                    hasInlineNegative -> signedAmounts.first().startIndex
                    else -> signedAmounts.last().startIndex
                }
                val prefix = row.substring(0, nameCutIndex).trim()
                val cleanedName = cleanItemName(prefix)
                val parsedLine = resolveAmountAndInlineDiscount(signedAmounts)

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
     * Resolves `(netAmountCents, inlineDiscountCents)` for an item line using ONLY minus-preceded numbers
     * as discounts:
     * - `ITEM 80,00 -10,00` -> `(7000, 1000)`
     * - `ITEM 80,00 -10,00 70,00` -> `(7000, 1000)` (does not double-subtract, never takes 70,00 as discount)
     * - `2 UN X 15,00 -3,00 27,00` -> `(2700, 300)`
     * - `2 UN X 15,00 30,00 -3,00` -> `(2700, 300)`
     * - `ITEM 25,00` (no minus sign) -> `(2500, 0)`
     */
    private fun resolveAmountAndInlineDiscount(
        signed: List<SignedMoney>
    ): Pair<Long, Long>? {
        if (signed.isEmpty()) return null

        val negIdx = signed.indexOfLast { it.isNegative }
        if (negIdx >= 0) {
            val discCents = signed[negIdx].cents
            val posAfter = signed.drop(negIdx + 1).lastOrNull { !it.isNegative }
            if (posAfter != null) {
                // Positive value AFTER the negative discount is the net item total
                if (posAfter.cents !in 1L..99_999_900L) return null
                return posAfter.cents to discCents
            }

            // Negative discount is at the end of the line: subtract from the preceding positive gross value
            val posBefore = signed.take(negIdx).lastOrNull { !it.isNegative }
            if (posBefore != null) {
                return if (discCents in 1L..posBefore.cents) {
                    (posBefore.cents - discCents) to discCents
                } else {
                    posBefore.cents to 0L
                }
            }

            // Single amount preceded by a dash used as a punctuation separator (e.g. "ITEM - 25,00")
            val amount = signed.last().cents
            if (amount !in 1L..99_999_900L) return null
            return amount to 0L
        }

        // No minus-preceded value on this line -> zero discount, take rightmost positive amount
        val amount = signed.last().cents
        if (amount !in 1L..99_999_900L) return null
        return amount to 0L
    }

    /**
     * Returns all monetary values on [line] with whether each was explicitly preceded by a minus sign.
     */
    internal fun extractSignedMoney(line: String): List<SignedMoney> {
        return SIGNED_MONEY_REGEX.findAll(line).mapNotNull { m ->
            val rawVal = m.groups["val"]?.value ?: return@mapNotNull null
            val cents = parseMoneyMatchToCents(rawVal) ?: return@mapNotNull null
            val isNeg = m.groups["negBefore"] != null || m.groups["negAfter"] != null
            SignedMoney(
                cents = cents,
                isNegative = isNeg,
                startIndex = m.range.first,
                endIndex = m.range.last
            )
        }.toList()
    }

    private fun extractFallbackMaxCents(rows: List<String>): Long? {
        return rows.flatMap { row ->
            val norm = normalizeForMatch(row)
            if (norm.contains("CNPJ") || norm.contains("CPF") || norm.contains("CHAVE")) {
                emptyList()
            } else {
                extractSignedMoney(row).filter { !it.isNegative }.map { it.cents }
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
            .replace(TRAILING_DESC_LABEL, "")
            .replace(Regex("""(?i)\b(?:R\$|UN|UND|KG|LT|PC)\s*$"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim(' ', '-', '−', '–', '—', ':', '.', '*', '|')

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

    private fun extractLastPositiveMoneyCents(line: String): Long? {
        return extractSignedMoney(line).lastOrNull { !it.isNegative }?.cents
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
        val nfd = Normalizer.normalize(input, Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").uppercase()
    }
}
