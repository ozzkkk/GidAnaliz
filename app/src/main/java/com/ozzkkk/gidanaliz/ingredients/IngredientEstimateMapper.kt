package com.ozzkkk.gidanaliz.ingredients

import com.ozzkkk.gidanaliz.ProductIngredientData
import java.text.Normalizer
import java.util.Locale

/** Attaches Open Food Facts' top-level estimates without replacing label-declared percentages. */
object IngredientEstimateMapper {
    fun attachOpenFoodFactsEstimates(
        entries: List<IngredientEntry>,
        sourceIngredients: List<ProductIngredientData>?
    ): List<IngredientEntry> {
        if (entries.isEmpty() || sourceIngredients.isNullOrEmpty()) return entries

        val candidates = sourceIngredients.mapIndexed { index, ingredient ->
            Candidate(
                index = index,
                key = normalizeIngredientName(ingredient.text.orEmpty()),
                percent = ingredient.percentEstimate?.takeIf { it.isFinite() && it in 0.0..100.0 }
            )
        }
        val usedCandidates = mutableSetOf<Int>()
        val directMatches = entries.mapIndexedNotNull { entryIndex, entry ->
            val key = normalizeIngredientName(entry.name)
            val candidate = candidates.firstOrNull {
                it.index !in usedCandidates && key.isNotBlank() && it.key == key && it.percent != null
            } ?: return@mapIndexedNotNull null
            usedCandidates += candidate.index
            entryIndex to candidate
        }.toMap()
        val orderMatches = entries.size == candidates.size
            && candidates.all { it.key.isNotBlank() && it.percent != null }
            && directMatches.all { (entryIndex, candidate) -> entryIndex == candidate.index }

        return entries.mapIndexed { index, entry ->
            val candidate = directMatches[index]
                ?: candidates.getOrNull(index)?.takeIf { orderMatches && it.index !in usedCandidates }
            if (candidate != null) usedCandidates += candidate.index
            entry.copy(openFoodFactsPercentEstimate = candidate?.percent)
        }
    }

    private fun normalizeIngredientName(value: String): String {
        val withoutGroups = value
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^\\]]*\\]"), " ")
        val withoutPercent = withoutGroups.replace(
            Regex("(?:%\\s*\\d{1,3}(?:[.,]\\d+)?|\\d{1,3}(?:[.,]\\d+)?\\s*%)"),
            " "
        )
        return Normalizer.normalize(withoutPercent.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    private data class Candidate(
        val index: Int,
        val key: String,
        val percent: Double?
    )
}
