package com.leandromeda.rumo.ui.components

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val ptBrLocale = Locale("pt", "BR")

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
     * Parses user-typed currency text (accepting either comma or dot decimal separator)
     * into exact integer cents.
     */
    fun parseAmountToCents(raw: String): Long? {
        val cleaned = raw.trim()
            .replace("R$", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace(" ", "")
        if (cleaned.isBlank()) return null

        val normalized = when {
            cleaned.contains(",") && cleaned.contains(".") -> {
                // Brazilian format e.g. 1.250,50 -> 1250.50
                cleaned.replace(".", "").replace(",", ".")
            }
            cleaned.contains(",") -> cleaned.replace(",", ".")
            else -> cleaned
        }

        val value = normalized.toDoubleOrNull() ?: return null
        if (value <= 0.0 || value > 99_999_999.0) return null
        return Math.round(value * 100.0)
    }

    fun centsToEditableString(amountCents: Long): String {
        val reais = amountCents / 100
        val centavos = abs(amountCents % 100)
        return "$reais,${centavos.toString().padStart(2, '0')}"
    }
}
