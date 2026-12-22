package com.ozzkkk.gidanaliz.ingredients

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

        assertEquals(listOf("Miktarı belirtilmeyen içerikler", "Cocoa", "Sugar"), plan.layers.map { it.label })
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
}
