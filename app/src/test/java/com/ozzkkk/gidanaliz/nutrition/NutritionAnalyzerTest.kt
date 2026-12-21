package com.ozzkkk.gidanaliz.nutrition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionAnalyzerTest {
    @Test
    fun missingNutrientsStayUnknownAndDoNotGetPercentages() {
        val result = NutritionAnalyzer.analyze(mapOf("fat_100g" to 5.0))

        val missingSugar = result.nutrients.single { it.id == NutrientId.SUGARS }
        assertNull(missingSugar.amountPer100)
        assertNull(missingSugar.basis)
        assertNull(missingSugar.referenceIntakePercent)
        assertEquals(1, result.reportedNutrientCount)
    }

    @Test
    fun aReportedZeroIsDifferentFromMissingData() {
        val result = NutritionAnalyzer.analyze(mapOf("salt_100g" to 0.0))
        val salt = result.nutrients.single { it.id == NutrientId.SALT }

        assertEquals(0.0, salt.amountPer100!!, 0.0)
        assertEquals(NutrientBasis.PER_100G, salt.basis)
        assertEquals(0, salt.referenceIntakePercent!!.toInt())
        assertEquals(1, result.reportedNutrientCount)
    }

    @Test
    fun percentagesUseAdultReferenceIntakesAndRoundToNearestInteger() {
        val result = NutritionAnalyzer.analyze(
            mapOf(
                "energy-kcal_100g" to 1_000,
                "fat_100g" to 35,
                "saturated-fat_100g" to 10,
                "carbohydrates_100g" to 130,
                "sugars_100g" to "45,0",
                "proteins_100g" to 25,
                "salt_100g" to 3
            )
        )

        assertEquals(50, result.nutrients.single { it.id == NutrientId.ENERGY }.referenceIntakePercent!!.toInt())
        assertEquals(50, result.nutrients.single { it.id == NutrientId.FAT }.referenceIntakePercent!!.toInt())
        assertEquals(50, result.nutrients.single { it.id == NutrientId.SATURATED_FAT }.referenceIntakePercent!!.toInt())
        assertEquals(50, result.nutrients.single { it.id == NutrientId.CARBOHYDRATES }.referenceIntakePercent!!.toInt())
        assertEquals(50, result.nutrients.single { it.id == NutrientId.SUGARS }.referenceIntakePercent!!.toInt())
        assertEquals(50, result.nutrients.single { it.id == NutrientId.PROTEIN }.referenceIntakePercent!!.toInt())
        assertEquals(50, result.nutrients.single { it.id == NutrientId.SALT }.referenceIntakePercent!!.toInt())
        assertEquals(7, result.reportedNutrientCount)
        assertTrue(result.referenceNote.contains("kişiye özel"))
    }

    @Test
    fun energyInKilojoulesCanBeConvertedToKilocalories() {
        val result = NutritionAnalyzer.analyze(mapOf("energy-kj_100g" to 418.4))
        val energy = result.nutrients.single { it.id == NutrientId.ENERGY }

        assertEquals(100.0, energy.amountPer100!!, 0.01)
        assertEquals(NutrientBasis.PER_100G, energy.basis)
        assertEquals(5, energy.referenceIntakePercent!!.toInt())
    }

    @Test
    fun energyValueWithoutAnExplicitUnitUsesTheOpenFoodFactsKilojouleField() {
        val result = NutritionAnalyzer.analyze(mapOf("energy_100g" to 836.8))
        val energy = result.nutrients.single { it.id == NutrientId.ENERGY }

        assertEquals(200.0, energy.amountPer100!!, 0.01)
        assertEquals(10, energy.referenceIntakePercent!!.toInt())
    }

    @Test
    fun per100MilliliterValuesAreKeptDistinctFromPer100GramValues() {
        val result = NutritionAnalyzer.analyze(
            mapOf(
                "fat_100g" to 7.0,
                "fat_100ml" to 3.0,
                "salt_100ml" to 0.3
            )
        )
        val fat = result.nutrients.single { it.id == NutrientId.FAT }
        val salt = result.nutrients.single { it.id == NutrientId.SALT }

        assertEquals(7.0, fat.amountPer100!!, 0.0)
        assertEquals(NutrientBasis.PER_100G, fat.basis)
        assertEquals(10, fat.referenceIntakePercent!!.toInt())
        assertEquals(0.3, salt.amountPer100!!, 0.0)
        assertEquals(NutrientBasis.PER_100ML, salt.basis)
        assertEquals(5, salt.referenceIntakePercent!!.toInt())
    }

    @Test
    fun invalidPer100GramValueCanFallBackToValidPer100MilliliterValue() {
        val fat = NutritionAnalyzer.analyze(
            mapOf("fat_100g" to 101, "fat_100ml" to 3.0)
        ).nutrients.single { it.id == NutrientId.FAT }

        assertEquals(3.0, fat.amountPer100!!, 0.0)
        assertEquals(NutrientBasis.PER_100ML, fat.basis)
    }

    @Test
    fun invalidNegativeAndImpossibleValuesRemainUnknown() {
        val result = NutritionAnalyzer.analyze(
            mapOf(
                "energy-kcal_100g" to "Infinity",
                "fat_100g" to -1,
                "sugars_100g" to 101,
                "proteins_100g" to "NaN"
            )
        )

        assertNull(result.nutrients.single { it.id == NutrientId.ENERGY }.amountPer100)
        assertNull(result.nutrients.single { it.id == NutrientId.FAT }.amountPer100)
        assertNull(result.nutrients.single { it.id == NutrientId.SUGARS }.amountPer100)
        assertNull(result.nutrients.single { it.id == NutrientId.PROTEIN }.amountPer100)
        assertEquals(0, result.reportedNutrientCount)
        assertFalse(result.nutrients.any { it.amountPer100 == 0.0 })
    }

    @Test
    fun nullInputKeepsAllNutrientsUnknown() {
        val result = NutritionAnalyzer.analyze(null)

        assertEquals(NutrientId.values().size, result.nutrients.size)
        assertEquals(0, result.reportedNutrientCount)
        assertTrue(result.nutrients.all { it.amountPer100 == null && it.referenceIntakePercent == null })
    }
}
