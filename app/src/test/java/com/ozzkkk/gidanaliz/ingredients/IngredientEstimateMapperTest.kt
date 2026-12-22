package com.ozzkkk.gidanaliz.ingredients

import com.ozzkkk.gidanaliz.ProductIngredientData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientEstimateMapperTest {
    @Test
    fun `maps only matching Open Food Facts top-level entries and keeps label percentages`() {
        val entries = IngredientTextParser.parse(
            "Sugar, Vegetable oils (palm, palm kernel), Hazelnut paste (10%), Milk powder"
        )
        val mapped = IngredientEstimateMapper.attachOpenFoodFactsEstimates(
            entries,
            listOf(
                ProductIngredientData(text = "Sugar", percentEstimate = 40.0),
                ProductIngredientData(text = "Vegetable oils", percentEstimate = 12.0),
                ProductIngredientData(text = "palm", percentEstimate = 7.0),
                ProductIngredientData(text = "Hazelnut paste", percentEstimate = 8.0),
                ProductIngredientData(text = "Milk powder", percentEstimate = 40.0)
            )
        )

        assertEquals(listOf(40.0, 12.0, 8.0, 40.0), mapped.map { it.openFoodFactsPercentEstimate })
        assertEquals(10.0, mapped[2].declaredPercent!!, 0.0)
        assertEquals(10.0, mapped[2].compositionPercent!!, 0.0)
        assertFalse(mapped[2].isOpenFoodFactsEstimate)
        assertTrue(mapped[0].isOpenFoodFactsEstimate)

        val localized = IngredientEstimateMapper.attachOpenFoodFactsEstimates(
            IngredientTextParser.parse("Sugar, Salt"),
            listOf(
                ProductIngredientData(text = "Zucker", percentEstimate = 70.0),
                ProductIngredientData(text = "Salz", percentEstimate = 30.0)
            )
        )
        assertEquals(listOf(70.0, 30.0), localized.map { it.openFoodFactsPercentEstimate })
    }

    @Test
    fun `does not attach unrelated or invalid estimates`() {
        val entries = IngredientTextParser.parse("Sugar, Salt")
        val mapped = IngredientEstimateMapper.attachOpenFoodFactsEstimates(
            entries,
            listOf(
                ProductIngredientData(text = "Glucose syrup", percentEstimate = 25.0),
                ProductIngredientData(text = "Salt", percentEstimate = 101.0)
            )
        )

        assertNull(mapped[0].openFoodFactsPercentEstimate)
        assertNull(mapped[1].openFoodFactsPercentEstimate)
        assertNull(mapped[0].compositionPercent)
        assertNull(mapped[1].compositionPercent)
    }
}
