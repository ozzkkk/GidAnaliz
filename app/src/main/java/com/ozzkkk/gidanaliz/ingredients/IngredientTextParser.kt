package com.ozzkkk.gidanaliz.ingredients

import java.util.Locale

/** A top-level ingredient with any label-declared percentage and optional OFF estimate. */
data class IngredientEntry(
    val name: String,
    val declaredPercent: Double? = null,
    val openFoodFactsPercentEstimate: Double? = null
) {
    val compositionPercent: Double?
        get() = declaredPercent ?: openFoodFactsPercentEstimate?.takeIf { it.isFinite() && it in 0.0..100.0 }

    val isOpenFoodFactsEstimate: Boolean
        get() = declaredPercent == null && compositionPercent != null
}

/**
 * Turns a plain ingredient label into top-level entries for text-based percentage summaries.
 * Commas and semicolons inside parentheses/brackets are kept as part of that ingredient.
 */
object IngredientTextParser {
    private val knownPrefixes = setOf(
        "içindekiler",
        "ingredients",
        "ingredient",
        "zutaten",
        "ingrédients",
        "ingredientes"
    )

    private val parenthesizedPercent = Regex(
        """\s*\(\s*(?:%\s*(\d{1,3}(?:[.,]\d+)?)|(\d{1,3}(?:[.,]\d+)?)\s*%)\s*\)\s*$"""
    )
    private val trailingPercent = Regex(
        """\s+(?:%\s*(\d{1,3}(?:[.,]\d+)?)|(\d{1,3}(?:[.,]\d+)?)\s*%)\s*$"""
    )
    private val repeatedWhitespace = Regex("\\s+")
    private val emptyParentheses = Regex("\\(\\s*\\)")

    fun parse(text: String?): List<IngredientEntry> {
        val source = text?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val withoutPrefix = stripKnownPrefix(source)
        return splitTopLevel(withoutPrefix).mapNotNull(::parseEntry)
    }

    private fun stripKnownPrefix(text: String): String {
        val colonIndex = text.indexOf(':')
        if (colonIndex !in 1..40) return text
        val prefix = text.substring(0, colonIndex)
            .trim()
            .lowercase(Locale.ROOT)
            .replace("\u0307", "")
        return if (prefix in knownPrefixes) text.substring(colonIndex + 1) else text
    }

    private fun splitTopLevel(text: String): List<String> {
        val parts = mutableListOf<String>()
        var start = 0
        var parenthesesDepth = 0
        var bracketsDepth = 0

        text.forEachIndexed { index, character ->
            when (character) {
                '(' -> parenthesesDepth += 1
                ')' -> parenthesesDepth = (parenthesesDepth - 1).coerceAtLeast(0)
                '[' -> bracketsDepth += 1
                ']' -> bracketsDepth = (bracketsDepth - 1).coerceAtLeast(0)
                ',', ';' -> if (parenthesesDepth == 0 && bracketsDepth == 0) {
                    parts += text.substring(start, index)
                    start = index + 1
                }
            }
        }
        parts += text.substring(start)
        return parts
    }

    private fun parseEntry(rawEntry: String): IngredientEntry? {
        var candidate = rawEntry.trim()
        var declaredPercent: Double? = null

        val parenthesizedMatch = parenthesizedPercent.find(candidate)
        if (parenthesizedMatch != null) {
            val percent = parsePercent(parenthesizedMatch.groupValues[1], parenthesizedMatch.groupValues[2])
            if (percent != null) {
                declaredPercent = percent
                candidate = candidate.removeRange(parenthesizedMatch.range)
            }
        }

        if (declaredPercent == null) {
            val trailingMatch = trailingPercent.find(candidate)
            if (trailingMatch != null && isOutsideBrackets(candidate, trailingMatch.range.first)) {
                val percent = parsePercent(trailingMatch.groupValues[1], trailingMatch.groupValues[2])
                if (percent != null) {
                    declaredPercent = percent
                    candidate = candidate.removeRange(trailingMatch.range)
                }
            }
        }

        val name = candidate
            .replace(emptyParentheses, " ")
            .replace(repeatedWhitespace, " ")
            .trim()
            .trim(',', ';', '.', '•', '*')
            .trim()
            .takeIf { it.isNotEmpty() }
            ?: return null

        return IngredientEntry(name = name, declaredPercent = declaredPercent)
    }

    private fun parsePercent(first: String, second: String): Double? {
        val numericText = first.ifEmpty { second }
        val value = numericText.replace(',', '.').toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() && it in 0.0..100.0 }
    }

    private fun isOutsideBrackets(text: String, endExclusive: Int): Boolean {
        var parenthesesDepth = 0
        var bracketsDepth = 0
        for (index in 0 until endExclusive.coerceAtMost(text.length)) {
            when (text[index]) {
                '(' -> parenthesesDepth += 1
                ')' -> parenthesesDepth = (parenthesesDepth - 1).coerceAtLeast(0)
                '[' -> bracketsDepth += 1
                ']' -> bracketsDepth = (bracketsDepth - 1).coerceAtLeast(0)
            }
        }
        return parenthesesDepth == 0 && bracketsDepth == 0
    }
}
