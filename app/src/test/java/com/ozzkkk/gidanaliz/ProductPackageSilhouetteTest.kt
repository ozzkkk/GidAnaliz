package com.ozzkkk.gidanaliz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductPackageSilhouetteTest {
    @Test
    fun packageViewUsesLandscapePillowWrapperProportions() {
        assertTrue(PRODUCT_PACKAGE_ASPECT_RATIO > 1.5f)
        assertEquals(520f / 320f, PRODUCT_PACKAGE_ASPECT_RATIO, 0.000001f)
    }

    @Test
    fun ingredientAndNutritionLayerCentersStayInsideTheSameContentArea() {
        val fractions = listOf(0.25, 0.75)
        val ingredientCenters = productPackageLayerCenterFractions(fractions, startAtBottom = true)
        val nutritionCenters = productPackageLayerCenterFractions(fractions, startAtBottom = false)
        val top = PRODUCT_PACKAGE_CONTENT_TOP_FRACTION
        val bottom = PRODUCT_PACKAGE_CONTENT_BOTTOM_FRACTION

        assertEquals(2, ingredientCenters.size)
        assertEquals(2, nutritionCenters.size)
        assertTrue(ingredientCenters.all { it in top..bottom })
        assertTrue(nutritionCenters.all { it in top..bottom })
        assertTrue(ingredientCenters.first() > ingredientCenters.last())
        assertTrue(nutritionCenters.first() < nutritionCenters.last())
        assertEquals(
            bottom - PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION * 0.25f / 2f,
            ingredientCenters[0],
            0.000001f
        )
        assertEquals(
            bottom - PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION * (0.25f + 0.75f / 2f),
            ingredientCenters[1],
            0.000001f
        )
        assertEquals(
            top + PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION * 0.25f / 2f,
            nutritionCenters[0],
            0.000001f
        )
        assertEquals(
            top + PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION * (0.25f + 0.75f / 2f),
            nutritionCenters[1],
            0.000001f
        )
    }

    @Test
    fun ingredientAndNutritionLayersShareTheWrapperInteriorBounds() {
        assertEquals(
            PRODUCT_PACKAGE_CONTENT_RIGHT_FRACTION - PRODUCT_PACKAGE_CONTENT_LEFT_FRACTION,
            PRODUCT_PACKAGE_CONTENT_WIDTH_FRACTION,
            0.000001f
        )
        assertEquals(
            PRODUCT_PACKAGE_CONTENT_BOTTOM_FRACTION - PRODUCT_PACKAGE_CONTENT_TOP_FRACTION,
            PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION,
            0.000001f
        )
        assertTrue(PRODUCT_PACKAGE_CONTENT_LEFT_FRACTION > 0f)
        assertTrue(PRODUCT_PACKAGE_CONTENT_RIGHT_FRACTION < 1f)
        assertTrue(PRODUCT_PACKAGE_CONTENT_TOP_FRACTION > 0f)
        assertTrue(PRODUCT_PACKAGE_CONTENT_BOTTOM_FRACTION < 1f)
    }
}
