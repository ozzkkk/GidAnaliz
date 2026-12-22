package com.ozzkkk.gidanaliz.ingredients

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientJarLayoutTest {
    @Test
    fun declaredIngredientsAreOrderedFromSmallestToLargestAndKeepProportionalHeights() {
        val layers = IngredientJarLayout.build(
            listOf(
                IngredientEntry("Sugar", 20.0),
                IngredientEntry("Olive oil", 5.0),
                IngredientEntry("Salt", 10.0)
            )
        )

        assertEquals(listOf("Olive oil", "Salt", "Sugar"), layers.map { it.ingredient.name })
        val heights = IngredientJarLayout.heightFractions(layers)
        assertEquals(2.0, heights[1] / heights[0], 0.000001)
        assertEquals(2.0, heights[2] / heights[1], 0.000001)
        assertTrue(layers.all { it.hasDeclaredPercent })
    }

    @Test
    fun missingPercentagesStayUnmeasuredAndAreNotAssignedInventedValues() {
        val layers = IngredientJarLayout.build(
            listOf(
                IngredientEntry("Wheat flour"),
                IngredientEntry("Sugar", 12.0),
                IngredientEntry("Cocoa")
            )
        )

        assertEquals(listOf("Cocoa", "Wheat flour", "Sugar"), layers.map { it.ingredient.name })
        assertFalse(layers[0].hasDeclaredPercent)
        assertFalse(layers[1].hasDeclaredPercent)
        assertEquals(12.0, layers[2].ingredient.declaredPercent!!, 0.0)
        assertEquals(1.0, IngredientJarLayout.heightFractions(layers).sum(), 0.000001)
    }

    @Test
    fun allUnknownIngredientsFillTheJarWithoutInventingPercentages() {
        val layers = IngredientJarLayout.build(
            listOf(
                IngredientEntry("Wheat flour"),
                IngredientEntry("Cocoa"),
                IngredientEntry("Salt")
            )
        )

        val heights = IngredientJarLayout.heightFractions(layers)
        assertEquals(1.0, heights.sum(), 0.000001)
        assertEquals(listOf(1.0 / 3, 1.0 / 3, 1.0 / 3), heights)
        assertTrue(layers.all { it.ingredient.declaredPercent == null })
    }

    @Test
    fun ingredientNamesSelectRecognizableMaterialTextures() {
        assertEquals(IngredientMaterial.SUGAR, IngredientJarLayout.build(listOf(IngredientEntry("Şeker"))).single().material)
        assertEquals(IngredientMaterial.OIL, IngredientJarLayout.build(listOf(IngredientEntry("Ayçiçek yağı"))).single().material)
        assertEquals(IngredientMaterial.GRAIN, IngredientJarLayout.build(listOf(IngredientEntry("Pirinç"))).single().material)
        assertEquals(IngredientMaterial.SALT, IngredientJarLayout.build(listOf(IngredientEntry("Tuz"))).single().material)
        assertEquals(IngredientMaterial.YEAST, IngredientJarLayout.build(listOf(IngredientEntry("instant yeast"))).single().material)
        assertEquals(IngredientMaterial.FLOUR, IngredientJarLayout.build(listOf(IngredientEntry("çavdar unu"))).single().material)
    }
}
