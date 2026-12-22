package com.ozzkkk.gidanaliz.nutrition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionLayerLayoutTest {
    @Test
    fun reportedNutrientsAreSortedFromSmallestReferenceShareAtTheTop() {
        val analysis = NutritionAnalyzer.analyze(
            mapOf(
                "energy-kcal_100g" to 334.0,
                "fat_100g" to 1.5,
                "saturated-fat_100g" to 0.4,
                "carbohydrates_100g" to 62.0,
                "sugars_100g" to 1.0,
                "proteins_100g" to 9.0,
                "salt_100g" to 1.0
            )
        )

        val layers = NutritionLayerLayout.build(analysis.nutrients)

        assertEquals(
            listOf(
                NutrientId.SUGARS,
                NutrientId.SATURATED_FAT,
                NutrientId.FAT,
                NutrientId.SALT,
                NutrientId.ENERGY,
                NutrientId.PROTEIN,
                NutrientId.CARBOHYDRATES
            ),
            layers.map { it.assessment.id }
        )
    }

    @Test
    fun missingNutrientsAreExcludedAndVisibleLayerHeightsSumToOne() {
        val analysis = NutritionAnalyzer.analyze(
            mapOf(
                "fat_100g" to 0.0,
                "salt_100g" to 0.0,
                "sugars_100g" to "NaN"
            )
        )
        val layers = NutritionLayerLayout.build(analysis.nutrients)
        val fractions = NutritionLayerLayout.heightFractions(layers)

        assertEquals(listOf(NutrientId.FAT, NutrientId.SALT), layers.map { it.assessment.id })
        assertEquals(1.0, fractions.sum(), 0.000001)
        assertEquals(0.5, fractions[0], 0.000001)
        assertEquals(0.5, fractions[1], 0.000001)
        assertTrue(fractions.all { it > 0.0 })
    }
}
