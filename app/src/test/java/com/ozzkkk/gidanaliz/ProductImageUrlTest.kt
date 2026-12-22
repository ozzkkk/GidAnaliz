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

    @Test
    fun candidatesPreferFrontImageQualityAndEnglishThenTurkishVariants() {
        fun image(name: String) = "https://images.openfoodfacts.org/images/products/123/$name.jpg"
        val front = image("front_en.400")
        val displayTr = image("front_tr.400")
        val displayFr = image("front_fr.400")
        val largeEn = image("front_en")
        val largeTr = image("front_tr")
        val size400 = image("front_en.200")
        val frontSmall = image("front_small")
        val selectedSmall = image("front_en.100")
        val thumb = image("front_en.50")
        val fallback = image("front")

        val product = ProductData(
            imageFrontUrl = front,
            imageFrontSmallUrl = frontSmall,
            imageUrl = fallback,
            selectedImages = mapOf(
                "front" to mapOf(
                    "display" to mapOf("fr" to displayFr, "tr" to displayTr, "en" to front),
                    "large" to mapOf("tr" to largeTr, "en" to largeEn),
                    "400" to mapOf("en" to size400),
                    "small" to mapOf("en" to selectedSmall),
                    "thumb" to mapOf("en" to thumb)
                ),
                "ingredients" to mapOf("display" to mapOf("en" to image("ingredients_en.400")))
            )
        )

        assertEquals(
            listOf(front, displayTr, displayFr, largeEn, largeTr, size400, selectedSmall, thumb, frontSmall, fallback),
            ProductImageUrl.candidates(product)
        )
        assertEquals(front, ProductImageUrl.from(product))
    }

    @Test
    fun candidateSelectionDiscardsUnsafeVariantsAndDeduplicatesUrls() {
        val safeImage = "https://images.openfoodfacts.org/images/products/123/front_tr.400.jpg"
        val product = ProductData(
            imageFrontUrl = "https://attacker.test/front.jpg",
            selectedImages = mapOf(
                "front" to mapOf(
                    "display" to mapOf(
                        "en" to "http://images.openfoodfacts.org/front.jpg",
                        "tr" to safeImage,
                        "fr" to safeImage
                    )
                )
            )
        )

        assertEquals(listOf(safeImage), ProductImageUrl.candidates(product))
    }
}
