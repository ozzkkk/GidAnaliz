package com.ozzkkk.gidanaliz

import com.google.gson.Gson
import com.ozzkkk.gidanaliz.data.local.RoomTypeConverters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProductIngredientDataTest {
    @Test
    fun `Open Food Facts product JSON parses ingredient estimates`() {
        val json = """
            {
              "ingredients": [
                {"text": "Sugar", "percent_estimate": 38.0},
                {"text": "Hazelnut paste", "percent_estimate": 7.0}
              ]
            }
        """.trimIndent()

        val product = Gson().fromJson(json, ProductData::class.java)

        assertEquals(listOf("Sugar", "Hazelnut paste"), product.ingredients?.map { it.text })
        assertEquals(38.0, product.ingredients?.get(0)?.percentEstimate!!, 0.0)
        assertEquals(7.0, product.ingredients?.get(1)?.percentEstimate!!, 0.0)
    }

    @Test
    fun `product ingredient estimates survive local database serialization`() {
        val converters = RoomTypeConverters()
        val original = listOf(
            ProductIngredientData(text = "Sugar", percentEstimate = 38.0),
            ProductIngredientData(text = "Hazelnut paste", percentEstimate = 7.0)
        )

        val restored = converters.decodeProductIngredients(converters.encodeProductIngredients(original))

        assertEquals(original, restored)
        assertNull(converters.decodeProductIngredients(null))
    }
}
