package com.ozzkkk.gidanaliz.nutrition

import java.util.Locale

/** Parsed net quantity normalized to grams or millilitres. */
data class PackageQuantity(
    val amount: Double,
    val unit: String
) {
    val basis: NutrientBasis
        get() = if (unit == "g") NutrientBasis.PER_100G else NutrientBasis.PER_100ML
}

/**
 * Parses only explicit metric mass/volume quantities. No density conversion is assumed, so a
 * value reported per 100 g is never scaled from a package declared only in millilitres, or vice versa.
 */
object PackageQuantityParser {
    private val multipliedQuantity = Regex(
        """^\s*(\d+(?:[.,]\d+)?)\s*[x×]\s*(\d+(?:[.,]\d+)?)\s*(kg|mg|g|ml|cl|l)\b""",
        RegexOption.IGNORE_CASE
    )
    private val singleQuantity = Regex(
        """(\d+(?:[.,]\d+)?)\s*(kg|mg|g|ml|cl|l)\b""",
        RegexOption.IGNORE_CASE
    )

    private fun parseAmount(raw: String, unit: String): Double? {
        val compact = raw.filterNot { it.isWhitespace() }
        val turkishThousands = Regex("""^(\d{1,3})\.(\d{3})$""").matchEntire(compact)
        if (turkishThousands != null
            && turkishThousands.groupValues[1].any { it != '0' }
            && unit in setOf("g", "mg", "ml", "cl")
        ) {
            return (turkishThousands.groupValues[1] + turkishThousands.groupValues[2]).toDoubleOrNull()
        }
        return compact.replace(',', '.').toDoubleOrNull()
    }

    fun parse(value: String?): PackageQuantity? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val multiplied = multipliedQuantity.find(text)
        val match = multiplied ?: singleQuantity.find(text) ?: return null
        val count = if (multiplied != null) {
            match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        } else {
            1.0
        }
        val unit = match.groupValues[if (multiplied != null) 3 else 2].lowercase(Locale.ROOT)
        val rawAmount = if (multiplied != null) match.groupValues[2] else match.groupValues[1]
        val amount = parseAmount(rawAmount, unit) ?: return null
        val total = when (unit) {
            "kg" -> count * amount * 1_000.0
            "mg" -> count * amount / 1_000.0
            "l" -> count * amount * 1_000.0
            "cl" -> count * amount * 10.0
            else -> count * amount
        }
        val normalizedUnit = if (unit in setOf("kg", "mg", "g")) "g" else "ml"
        return total.takeIf { it.isFinite() && it > 0.0 }?.let { PackageQuantity(it, normalizedUnit) }
    }
}
