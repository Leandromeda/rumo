package com.leandromeda.rumo.ui.components

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val ptBrLocale = Locale("pt", "BR")
    private val brThousandsDotRegex = Regex("^\\d{1,3}(\\.\\d{3})+$")
    private val usThousandsCommaRegex = Regex("^\\d{1,3}(,\\d{3})+$")
    private val maxAmountUnits = BigDecimal("99999999")

    fun currency(amountCents: Long, currencyCode: String = "BRL", showPlusSign: Boolean = false): String {
        val nf = NumberFormat.getCurrencyInstance(ptBrLocale)
        runCatching { nf.currency = Currency.getInstance(currencyCode) }
        val formatted = nf.format(abs(amountCents) / 100.0)
        return when {
            amountCents < 0L -> "-$formatted"
            amountCents > 0L && showPlusSign -> "+$formatted"
            else -> formatted
        }
    }

    fun shortDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM", ptBrLocale)
        return sdf.format(Date(epochMillis))
    }

    fun dateTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd/MM · HH:mm", ptBrLocale)
        return sdf.format(Date(epochMillis))
    }

    /**
     * Parses user-typed currency text (accepting BR "1.250,50", US "1,250.50",
     * BR dot-thousands "1.200", or plain decimals "12,50" / "12.50")
     * into exact integer cents using BigDecimal without floating-point drift.
     */
    fun parseAmountToCents(raw: String): Long? {
        val cleaned = raw.trim()
            .replace("R$", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace(" ", "")
        if (cleaned.isBlank()) return null

        val hasComma = cleaned.contains(',')
        val hasDot = cleaned.contains('.')
        val normalized = when {
            hasComma && hasDot -> {
                if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                    // BR format e.g. 1.250,50 -> 1250.50
                    cleaned.replace(".", "").replace(",", ".")
                } else {
                    // US format e.g. 1,250.50 -> 1250.50
                    cleaned.replace(",", "")
                }
            }
            hasComma -> {
                if (usThousandsCommaRegex.matches(cleaned) && cleaned.count { it == ',' } > 1) {
                    cleaned.replace(",", "")
                } else if (cleaned.count { it == ',' } > 1) {
                    return null
                } else {
                    cleaned.replace(",", ".")
                }
            }
            hasDot -> {
                if (brThousandsDotRegex.matches(cleaned)) {
                    // BR thousands e.g. 1.200 or 1.250.000 -> 1200 / 1250000
                    cleaned.replace(".", "")
                } else if (cleaned.count { it == '.' } > 1) {
                    return null
                } else {
                    cleaned
                }
            }
            else -> cleaned
        }

        val decimal = normalized.toBigDecimalOrNull() ?: return null
        if (decimal <= BigDecimal.ZERO || decimal > maxAmountUnits) return null
        val cents = decimal.setScale(2, RoundingMode.HALF_UP)
            .movePointRight(2)
            .longValueExact()
        return cents.takeIf { it > 0L }
    }

    fun centsToEditableString(amountCents: Long): String {
        val reais = amountCents / 100
        val centavos = abs(amountCents % 100)
        return "$reais,${centavos.toString().padStart(2, '0')}"
    }
}
