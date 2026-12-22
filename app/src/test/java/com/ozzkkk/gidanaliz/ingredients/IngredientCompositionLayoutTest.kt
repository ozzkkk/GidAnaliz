package com.ozzkkk.gidanaliz.ingredients

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientCompositionLayoutTest {
    @Test
    fun `declared percentages are exact and remaining share is not labeled as additive`() {
        val entries = listOf(
            IngredientEntry("Water"),
            IngredientEntry("Sugar", 20.0),
            IngredientEntry("Cocoa", 10.0),
            IngredientEntry("Salt")
        )

        val plan = IngredientCompositionLayout.build(entries)

        assertEquals(listOf("Yüzdesi belirtilmeyen içerikler", "Cocoa", "Sugar"), plan.layers.map { it.label })
        assertEquals(listOf(0.7, 0.1, 0.2), plan.layers.map { it.shareFraction })
        assertEquals(70.0, plan.layers.first().remainderPercent!!, 0.0)
        assertEquals(listOf("Water", "Salt"), plan.layers.first().groupedIngredientNames)
        assertFalse(plan.percentagesInconsistent)
    }

    @Test
    fun `ingredients with no declared percentages remain illustrative`() {
        val plan = IngredientCompositionLayout.build(
            listOf(IngredientEntry("Water"), IngredientEntry("Sugar"), IngredientEntry("Salt"))
        )

        assertTrue(plan.layers.all { it.isIllustrative })
        assertEquals(1.0, plan.layers.sumOf { it.shareFraction }, 1e-12)
        assertTrue(plan.layers.all { it.declaredPercent == null })
    }

    @Test
    fun `source percentages above one hundred are normalized and flagged`() {
        val plan = IngredientCompositionLayout.build(
            listOf(IngredientEntry("Sugar", 70.0), IngredientEntry("Cocoa", 40.0))
        )

        assertTrue(plan.percentagesInconsistent)
        assertTrue(plan.layers.all { it.normalizedForDisplay })
        assertEquals(1.0, plan.layers.sumOf { it.shareFraction }, 1e-12)
    }

    @Test
    fun `Open Food Facts estimates size ingredients while label declarations take precedence`() {
        val plan = IngredientCompositionLayout.build(
            listOf(
                IngredientEntry("Sugar", openFoodFactsPercentEstimate = 40.0),
                IngredientEntry("Wheat flour", openFoodFactsPercentEstimate = 30.0),
                IngredientEntry("Hazelnut paste", declaredPercent = 10.0, openFoodFactsPercentEstimate = 8.0),
                IngredientEntry("Milk powder", openFoodFactsPercentEstimate = 20.0)
            )
        )

        assertTrue(plan.hasEstimatedPercentages)
        assertTrue(plan.hasDeclaredPercentages)
        assertEquals(100.0, plan.quantifiedPercentTotal, 0.0)
        assertEquals(10.0, plan.declaredPercentTotal, 0.0)
        assertFalse(plan.percentagesInconsistent)
        assertEquals(1.0, plan.layers.sumOf { it.shareFraction }, 1e-12)
        val hazelnut = plan.layers.single { it.label == "Hazelnut paste" }
        assertEquals(10.0, hazelnut.declaredPercent!!, 0.0)
        assertNull(hazelnut.estimatedPercent)
        assertTrue(plan.layers.single { it.label == "Sugar" }.isEstimatedPercent)
    }

    @Test
    fun `conflicting estimates and declarations are normalized for display without changing source values`() {
        val plan = IngredientCompositionLayout.build(
            listOf(
                IngredientEntry("Hazelnut paste", declaredPercent = 10.0, openFoodFactsPercentEstimate = 7.0),
                IngredientEntry("Sugar", openFoodFactsPercentEstimate = 60.0),
                IngredientEntry("Flour", openFoodFactsPercentEstimate = 40.0)
            )
        )

        assertTrue(plan.percentagesInconsistent)
        assertEquals(110.0, plan.quantifiedPercentTotal, 0.0)
        assertTrue(plan.layers.all { it.normalizedForDisplay })
        assertEquals(1.0, plan.layers.sumOf { it.shareFraction }, 1e-12)
        assertEquals(10.0, plan.layers.single { it.label == "Hazelnut paste" }.declaredPercent!!, 0.0)
        assertEquals(60.0, plan.layers.single { it.label == "Sugar" }.estimatedPercent!!, 0.0)
    }
}
