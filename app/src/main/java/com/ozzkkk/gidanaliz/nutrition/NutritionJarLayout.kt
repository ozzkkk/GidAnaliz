package com.ozzkkk.gidanaliz.nutrition

/** A reported nutrient prepared for the nutrition-value jar. */
data class NutritionJarLayer(
    val assessment: NutrientAssessment,
    val referenceIntakePercent: Double
)

/**
 * Builds top-to-bottom layers in ascending adult-reference-intake order. Reference intake share
 * is used because the displayed nutrient amounts use different units (kcal and grams).
 */
object NutritionJarLayout {
    private const val MINIMUM_VISIBLE_FRACTION = 0.115

    fun build(nutrients: List<NutrientAssessment>): List<NutritionJarLayer> = nutrients
        .mapNotNull { assessment ->
            val amount = assessment.amountPer100 ?: return@mapNotNull null
            val referencePercent = assessment.referenceIntakePercentExact
                ?: assessment.referenceIntakePercent?.toDouble()
                ?: return@mapNotNull null
            if (!amount.isFinite() || amount < 0.0
                || !referencePercent.isFinite() || referencePercent < 0.0
            ) return@mapNotNull null
            NutritionJarLayer(assessment, referencePercent)
        }
        .sortedWith(
            compareBy<NutritionJarLayer> { it.referenceIntakePercent }
                .thenBy { it.assessment.id.ordinal }
        )

    /**
     * Keeps every reported value readable while retaining a visual comparison of reference shares.
     * The minimum segment height is illustrative; labels remain the source of the actual values.
     */
    fun heightFractions(layers: List<NutritionJarLayer>): List<Double> {
        if (layers.isEmpty()) return emptyList()
        val count = layers.size
        val minimumFraction = minOf(MINIMUM_VISIBLE_FRACTION, 0.8 / count)
        val remainingFraction = 1.0 - minimumFraction * count
        val totalReferencePercent = layers.sumOf { it.referenceIntakePercent }

        return layers.map { layer ->
            minimumFraction + if (totalReferencePercent > 0.0) {
                remainingFraction * layer.referenceIntakePercent / totalReferencePercent
            } else {
                remainingFraction / count
            }
        }
    }
}
