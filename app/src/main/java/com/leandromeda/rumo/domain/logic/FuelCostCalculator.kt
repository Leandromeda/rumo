package com.leandromeda.rumo.domain.logic

import com.leandromeda.rumo.domain.model.FuelExpenseLog
import com.leandromeda.rumo.domain.model.FuelType
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

data class FuelCalculationResult(
    val distanceKm: BigDecimal,
    val autonomyKmPerUnit: BigDecimal,
    val fuelPricePerUnit: BigDecimal,
    val unitsNeeded: BigDecimal,
    val totalCostCents: Long,
    val costPerKmCents: Long
)

/**
 * Pure exact BigDecimal fuel cost calculator for road-trip mileage logging.
 */
object FuelCostCalculator {

    private val ptBr = Locale("pt", "BR")
    private val brThousandsDotRegex = Regex("^\\d{1,3}(\\.\\d{3})+$")

    fun parsePositiveDecimal(raw: String): BigDecimal? {
        val cleaned = raw.trim()
            .replace("R$", "")
            .replace("km/L", "", ignoreCase = true)
            .replace("km/m³", "", ignoreCase = true)
            .replace("km", "", ignoreCase = true)
            .replace(" ", "")
        if (cleaned.isBlank()) return null

        val hasComma = cleaned.contains(',')
        val hasDot = cleaned.contains('.')
        val normalized = when {
            hasComma && hasDot -> {
                if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                    cleaned.replace(".", "").replace(",", ".")
                } else {
                    cleaned.replace(",", "")
                }
            }
            hasComma -> {
                if (cleaned.count { it == ',' } > 1) return null
                cleaned.replace(",", ".")
            }
            hasDot -> {
                if (brThousandsDotRegex.matches(cleaned)) {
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
        return decimal.takeIf { it > BigDecimal.ZERO && it <= BigDecimal("9999999") }
    }

    fun calculate(
        distanceKm: BigDecimal,
        autonomyKmPerUnit: BigDecimal,
        fuelPricePerUnit: BigDecimal
    ): FuelCalculationResult? {
        if (distanceKm <= BigDecimal.ZERO ||
            autonomyKmPerUnit <= BigDecimal.ZERO ||
            fuelPricePerUnit <= BigDecimal.ZERO
        ) {
            return null
        }

        val rawUnits = distanceKm.divide(autonomyKmPerUnit, 8, RoundingMode.HALF_UP)
        val totalCost = rawUnits.multiply(fuelPricePerUnit)
            .setScale(2, RoundingMode.HALF_UP)
        val totalCostCents = totalCost.movePointRight(2).longValueExact()
        if (totalCostCents <= 0L) return null

        val costPerKmCents = fuelPricePerUnit
            .divide(autonomyKmPerUnit, 4, RoundingMode.HALF_UP)
            .setScale(2, RoundingMode.HALF_UP)
            .movePointRight(2)
            .longValueExact()

        return FuelCalculationResult(
            distanceKm = distanceKm,
            autonomyKmPerUnit = autonomyKmPerUnit,
            fuelPricePerUnit = fuelPricePerUnit,
            unitsNeeded = rawUnits.setScale(2, RoundingMode.HALF_UP),
            totalCostCents = totalCostCents,
            costPerKmCents = costPerKmCents
        )
    }

    fun calculateFromInputs(
        distanceRaw: String,
        autonomyRaw: String,
        priceRaw: String
    ): FuelCalculationResult? {
        val distance = parsePositiveDecimal(distanceRaw) ?: return null
        val autonomy = parsePositiveDecimal(autonomyRaw) ?: return null
        val price = parsePositiveDecimal(priceRaw) ?: return null
        return calculate(distance, autonomy, price)
    }

    fun formatDecimalPt(value: Double, maxDecimals: Int = 1): String {
        val rounded = BigDecimal.valueOf(value).setScale(maxDecimals, RoundingMode.HALF_UP)
        val stripped = rounded.stripTrailingZeros()
        val scale = stripped.scale().coerceAtLeast(0)
        return String.format(ptBr, "%.${scale}f", stripped.toDouble())
    }

    fun formatUnitsPt(units: BigDecimal, fuelType: FuelType): String {
        val formatted = String.format(ptBr, "%.1f", units.toDouble())
        return "$formatted ${fuelType.unitLabel}"
    }

    fun formatCompactBadge(log: FuelExpenseLog): String {
        val km = formatDecimalPt(log.distanceKm, 1)
        val auto = formatDecimalPt(log.autonomyKmPerUnit, 1)
        val parts = buildList {
            add("$km km")
            add(log.fuelType.labelPt)
            add("$auto km/${log.fuelType.unitLabel}")
            log.vehicleName.trim().takeIf { it.isNotBlank() }?.let { add(it) }
        }
        return parts.joinToString(" · ")
    }
}
