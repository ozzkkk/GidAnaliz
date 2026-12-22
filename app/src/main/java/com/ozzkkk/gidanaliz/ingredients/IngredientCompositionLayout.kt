package com.ozzkkk.gidanaliz.ingredients

data class IngredientCompositionLayer(
    val label: String,
    val material: IngredientMaterial,
    val shareFraction: Double,
    val declaredPercent: Double? = null,
    val remainderPercent: Double? = null,
    val isRemainder: Boolean = false,
    val isIllustrative: Boolean = false,
    val normalizedForDisplay: Boolean = false,
    val groupedIngredientNames: List<String> = emptyList()
)

data class IngredientCompositionPlan(
    val layers: List<IngredientCompositionLayer>,
    val declaredPercentTotal: Double,
    val hasDeclaredPercentages: Boolean,
    val unmeasuredIngredientNames: List<String>,
    val percentagesInconsistent: Boolean
)

/**
 * Keeps source-declared ingredient percentages literal when they fit within 100%. The difference
 * is a separate unreported group, never identified as an additive. If the source is incomplete or
 * contradictory, the visual proportions are marked illustrative instead of inventing quantities.
 */
object IngredientCompositionLayout {
    fun build(entries: List<IngredientEntry>): IngredientCompositionPlan {
        if (entries.isEmpty()) return IngredientCompositionPlan(emptyList(), 0.0, false, emptyList(), false)

        val measured = entries.filter { it.declaredPercent != null }
        val unmeasured = entries.filter { it.declaredPercent == null }
        val declaredTotal = measured.sumOf { it.declaredPercent ?: 0.0 }
        val unmeasuredNames = unmeasured.map { it.name }

        if (measured.isEmpty()) {
            val layers = entries.asReversed().map { ingredient ->
                IngredientCompositionLayer(
                    label = ingredient.name,
                    material = IngredientJarLayout.classify(ingredient.name),
                    shareFraction = 1.0 / entries.size,
                    isIllustrative = true
                )
            }
            return IngredientCompositionPlan(layers, 0.0, false, unmeasuredNames, false)
        }

        val inconsistent = declaredTotal > 100.0 || (declaredTotal >= 100.0 && unmeasured.isNotEmpty())
        if (inconsistent) {
            val fallbackLayers = IngredientJarLayout.build(entries)
            val fractions = IngredientJarLayout.heightFractions(fallbackLayers)
            val layers = fallbackLayers.mapIndexed { index, layer ->
                IngredientCompositionLayer(
                    label = layer.ingredient.name,
                    material = layer.material,
                    shareFraction = fractions.getOrElse(index) { 0.0 },
                    declaredPercent = layer.ingredient.declaredPercent,
                    isIllustrative = true,
                    normalizedForDisplay = true
                )
            }
            return IngredientCompositionPlan(layers, declaredTotal, true, unmeasuredNames, true)
        }

        val layers = mutableListOf<IngredientCompositionLayer>()
        val remainderPercent = (100.0 - declaredTotal).coerceAtLeast(0.0)
        if (remainderPercent > 1e-8) {
            val remainderLabel = if (unmeasured.isNotEmpty()) {
                "Yüzdesi belirtilmeyen içerikler"
            } else {
                "Bildirilmeyen kısım"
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
        measured.sortedBy { it.declaredPercent ?: Double.POSITIVE_INFINITY }.forEach { ingredient ->
            val percent = ingredient.declaredPercent ?: 0.0
            layers += IngredientCompositionLayer(
                label = ingredient.name,
                material = IngredientJarLayout.classify(ingredient.name),
                shareFraction = percent / 100.0,
                declaredPercent = percent
            )
        }

        return IngredientCompositionPlan(layers, declaredTotal, true, unmeasuredNames, false)
    }
}
