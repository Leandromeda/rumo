package com.leandromeda.rumo.domain.logic

/**
 * Pure helper for classifying and formatting Brazilian PIX keys (CPF, CNPJ, E-mail, Celular, Chave aleatória).
 */
enum class PixKeyType(
    val labelPt: String,
    val placeholderPt: String
) {
    PHONE("Celular", "(11) 99999-9999"),
    EMAIL("E-mail", "seu@email.com"),
    CPF_CNPJ("CPF/CNPJ", "000.000.000-00"),
    RANDOM("Aleatória", "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx")
}

object PixKeyHelper {

    private val uuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    private val emailRegex = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun normalize(raw: String): String = raw.trim()

    fun detectType(raw: String): PixKeyType {
        val key = raw.trim()
        if (key.isBlank()) return PixKeyType.PHONE
        if (emailRegex.matches(key) || key.contains("@")) return PixKeyType.EMAIL
        if (uuidRegex.matches(key)) return PixKeyType.RANDOM

        val digits = key.filter { it.isDigit() }
        val looksLikeFormattedPhone = key.startsWith("+") || key.contains("(") || key.contains(")")
        val looksLikeFormattedCpfCnpj = key.contains(".") || key.contains("/")

        return when {
            looksLikeFormattedPhone -> PixKeyType.PHONE
            looksLikeFormattedCpfCnpj -> PixKeyType.CPF_CNPJ
            digits.length == 14 && digits.length == key.length -> PixKeyType.CPF_CNPJ
            digits.length in 12..13 && digits.startsWith("55") -> PixKeyType.PHONE
            digits.length == 11 && digits.length == key.length -> {
                // Brazilian mobile numbers have DDD (2 digits, 11-99) + 9 as 3rd digit
                val thirdDigit = digits[2]
                if (thirdDigit == '9' && !isValidCpf(digits)) PixKeyType.PHONE else PixKeyType.CPF_CNPJ
            }
            digits.length == 10 && digits.length == key.length -> PixKeyType.PHONE
            else -> PixKeyType.RANDOM
        }
    }

    fun typeLabelPt(raw: String): String {
        val key = raw.trim()
        if (key.isBlank()) return "Chave PIX"
        return when (detectType(key)) {
            PixKeyType.EMAIL -> "E-mail"
            PixKeyType.PHONE -> "Celular"
            PixKeyType.RANDOM -> "Aleatória"
            PixKeyType.CPF_CNPJ -> {
                val digits = key.filter { it.isDigit() }
                if (digits.length == 14) "CNPJ" else "CPF"
            }
        }
    }

    /**
     * Validates the Brazilian CPF check digits so 11-digit CPFs are distinguished accurately from mobile numbers.
     */
    fun isValidCpf(digits: String): Boolean {
        if (digits.length != 11 || digits.all { it == digits[0] }) return false
        val nums = digits.map { it - '0' }
        val firstSum = (0..8).sumOf { idx -> nums[idx] * (10 - idx) }
        val firstCheck = ((firstSum * 10) % 11).let { if (it == 10) 0 else it }
        if (nums[9] != firstCheck) return false

        val secondSum = (0..9).sumOf { idx -> nums[idx] * (11 - idx) }
        val secondCheck = ((secondSum * 10) % 11).let { if (it == 10) 0 else it }
        return nums[10] == secondCheck
    }
}
