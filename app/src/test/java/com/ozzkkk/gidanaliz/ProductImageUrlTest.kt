package com.ozzkkk.gidanaliz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProductImageUrlTest {
    @Test
    fun onlyHttpsOpenFoodFactsImageHostsAreAllowed() {
        val imageUrl = "https://images.openfoodfacts.org/images/products/123/front_en.400.jpg"
        assertEquals(imageUrl, ProductImageUrl.safe(imageUrl))
        assertEquals(
            "https://static.openfoodfacts.org/images/products/123/front.jpg",
            ProductImageUrl.safe("https://static.openfoodfacts.org/images/products/123/front.jpg")
        )
        assertNull(ProductImageUrl.safe("http://images.openfoodfacts.org/images/products/123/front.jpg"))
        assertNull(ProductImageUrl.safe("https://images.openfoodfacts.org.attacker.test/front.jpg"))
        assertNull(ProductImageUrl.safe("https://user@images.openfoodfacts.org/front.jpg"))
        assertNull(ProductImageUrl.safe("not a URL"))
    }

    @Test
    fun imageSelectionFallsBackToTheNextSafeOpenFoodFactsImage() {
        val product = ProductData(
            imageFrontUrl = "https://example.test/front.jpg",
            imageFrontSmallUrl = "https://images.openfoodfacts.org/images/products/123/front_small.jpg",
            imageUrl = "https://images.openfoodfacts.org/images/products/123/front.jpg"
        )

        assertEquals(
            "https://images.openfoodfacts.org/images/products/123/front_small.jpg",
            ProductImageUrl.from(product)
        )
    }
}
