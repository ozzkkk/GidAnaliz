package com.ozzkkk.gidanaliz.ingredients

data class IngredientCompositionLayer(
    val label: String,
    val material: IngredientMaterial,
    val shareFraction: Double,
    val declaredPercent: Double? = null,
    val estimatedPercent: Double? = null,
    val remainderPercent: Double? = null,
    val isRemainder: Boolean = false,
    val isIllustrative: Boolean = false,
    val normalizedForDisplay: Boolean = false,
    val groupedIngredientNames: List<String> = emptyList()
) {
    val isEstimatedPercent: Boolean
        get() = declaredPercent == null && estimatedPercent != null
}

data class IngredientCompositionPlan(
    val layers: List<IngredientCompositionLayer>,
    val declaredPercentTotal: Double,
    val quantifiedPercentTotal: Double,
    val hasDeclaredPercentages: Boolean,
    val hasEstimatedPercentages: Boolean,
    val unmeasuredIngredientNames: List<String>,
    val percentagesInconsistent: Boolean
)

/**
 * Uses label-declared percentages first, then Open Food Facts estimates. Unknown ingredients are
 * grouped as a remainder; contradictory totals are normalized only for the illustration and flagged.
 */
object IngredientCompositionLayout {
    fun build(entries: List<IngredientEntry>): IngredientCompositionPlan {
        if (entries.isEmpty()) {
            return IngredientCompositionPlan(
                layers = emptyList(),
                declaredPercentTotal = 0.0,
                quantifiedPercentTotal = 0.0,
                hasDeclaredPercentages = false,
                hasEstimatedPercentages = false,
                unmeasuredIngredientNames = emptyList(),
                percentagesInconsistent = false
            )
        }

        val declared = entries.filter { it.declaredPercent != null }
        val estimated = entries.filter { it.isOpenFoodFactsEstimate }
        val quantified = entries.filter { it.compositionPercent != null }
        val unmeasured = entries.filter { it.compositionPercent == null }
        val declaredTotal = declared.sumOf { it.declaredPercent ?: 0.0 }
        val quantifiedTotal = quantified.sumOf { it.compositionPercent ?: 0.0 }
        val unmeasuredNames = unmeasured.map { it.name }

        if (quantified.isEmpty()) {
            val layers = entries.asReversed().map { ingredient ->
                IngredientCompositionLayer(
                    label = ingredient.name,
                    material = IngredientLayerLayout.classify(ingredient.name),
                    shareFraction = 1.0 / entries.size,
                    isIllustrative = true
                )
            }
            return IngredientCompositionPlan(
                layers = layers,
                declaredPercentTotal = declaredTotal,
                quantifiedPercentTotal = 0.0,
                hasDeclaredPercentages = false,
                hasEstimatedPercentages = false,
                unmeasuredIngredientNames = unmeasuredNames,
                percentagesInconsistent = false
            )
        }

        val inconsistent = quantifiedTotal > 100.0 || (quantifiedTotal >= 100.0 && unmeasured.isNotEmpty())
        if (inconsistent) {
            val fallbackLayers = IngredientLayerLayout.build(entries)
            val fractions = IngredientLayerLayout.heightFractions(fallbackLayers)
            val layers = fallbackLayers.mapIndexed { index, layer ->
                val ingredient = layer.ingredient
                IngredientCompositionLayer(
                    label = ingredient.name,
                    material = layer.material,
                    shareFraction = fractions.getOrElse(index) { 0.0 },
                    declaredPercent = ingredient.declaredPercent,
                    estimatedPercent = ingredient.openFoodFactsPercentEstimate?.takeIf {
                        ingredient.declaredPercent == null
                    },
                    isIllustrative = true,
                    normalizedForDisplay = true
                )
            }
            return IngredientCompositionPlan(
                layers = layers,
                declaredPercentTotal = declaredTotal,
                quantifiedPercentTotal = quantifiedTotal,
                hasDeclaredPercentages = declared.isNotEmpty(),
                hasEstimatedPercentages = estimated.isNotEmpty(),
                unmeasuredIngredientNames = unmeasuredNames,
                percentagesInconsistent = true
            )
        }

        val layers = mutableListOf<IngredientCompositionLayer>()
        val remainderPercent = (100.0 - quantifiedTotal).coerceAtLeast(0.0)
        if (remainderPercent > 1e-8) {
            val remainderLabel = when {
                unmeasured.isNotEmpty() -> "Yüzdesi belirtilmeyen içerikler"
                estimated.isNotEmpty() -> "Tahmin edilmeyen kısım"
                else -> "Bildirilmeyen kısım"
            }
            layers += IngredientCompositionLayer(
                label = remainderLabel,
                material = IngredientMaterial.GENERIC,
                shareFraction = remainderPercent / 100.0,
                remainderPercent = remainderPercent,
                isRemainder = true,
                groupedIngredientNames = unmeasuredNames
            )
        }
        quantified.sortedBy { it.compositionPercent ?: Double.POSITIVE_INFINITY }.forEach { ingredient ->
            val percent = ingredient.compositionPercent ?: 0.0
            layers += IngredientCompositionLayer(
                label = ingredient.name,
                material = IngredientLayerLayout.classify(ingredient.name),
                shareFraction = percent / 100.0,
                declaredPercent = ingredient.declaredPercent,
                estimatedPercent = ingredient.openFoodFactsPercentEstimate?.takeIf {
                    ingredient.declaredPercent == null
                }
            )
        }

        return IngredientCompositionPlan(
            layers = layers,
            declaredPercentTotal = declaredTotal,
            quantifiedPercentTotal = quantifiedTotal,
            hasDeclaredPercentages = declared.isNotEmpty(),
            hasEstimatedPercentages = estimated.isNotEmpty(),
            unmeasuredIngredientNames = unmeasuredNames,
            percentagesInconsistent = false
        )
    }
}
