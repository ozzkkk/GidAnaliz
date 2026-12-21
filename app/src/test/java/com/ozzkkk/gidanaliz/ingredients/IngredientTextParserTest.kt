package com.ozzkkk.gidanaliz.ingredients

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IngredientTextParserTest {
    @Test
    fun splitsTopLevelIngredientsAndKeepsNestedIngredientListsTogether() {
        val entries = IngredientTextParser.parse(
            "İçindekiler: Şeker, Buğday unu, Fındık püresi (%10), kakao (şeker, kakao kitlesi)"
        )

        assertEquals(
            listOf("Şeker", "Buğday unu", "Fındık püresi", "kakao (şeker, kakao kitlesi)"),
            entries.map { it.name }
        )
        assertEquals(10.0, entries[2].declaredPercent!!, 0.0)
        assertNull(entries[0].declaredPercent)
        assertNull(entries[3].declaredPercent)
    }

    @Test
    fun readsOnlyExplicitPercentagesThatReferToTheWholeTopLevelIngredient() {
        val entries = IngredientTextParser.parse(
            "Ingredients: hazelnut paste 10%, cocoa (sugar, cocoa mass 30%), salt (%0,5)"
        )

        assertEquals(3, entries.size)
        assertEquals(10.0, entries[0].declaredPercent!!, 0.0)
        assertNull(entries[1].declaredPercent)
        assertEquals(0.5, entries[2].declaredPercent!!, 0.0)
        assertEquals("cocoa (sugar, cocoa mass 30%)", entries[1].name)
    }

    @Test
    fun semicolonSeparatorsWorkAndOutOfRangePercentagesAreNotInterpreted() {
        val entries = IngredientTextParser.parse("Şeker; un %101; su")

        assertEquals(3, entries.size)
        assertEquals("un %101", entries[1].name)
        assertNull(entries[1].declaredPercent)
    }

    @Test
    fun nullOrBlankTextProducesNoEntries() {
        assertEquals(emptyList<IngredientEntry>(), IngredientTextParser.parse(null))
        assertEquals(emptyList<IngredientEntry>(), IngredientTextParser.parse("  "))
    }
}
