package com.ozzkkk.gidanaliz.ingredients

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientTextSummaryTest {
    @Test
    fun declaredPercentagesAndOpenFoodFactsEstimatesRemainDistinctInTextRows() {
        val summary = IngredientTextSummary.build(
            entries = listOf(
                IngredientEntry("Hazelnut paste", declaredPercent = 10.0, openFoodFactsPercentEstimate = 8.0),
                IngredientEntry("Sugar", openFoodFactsPercentEstimate = 45.5),
                IngredientEntry("Salt")
            ),
            displayNames = listOf("Fındık ezmesi", "Şeker", "Tuz"),
            isUserEntered = false
        )

        assertEquals(listOf("Fındık ezmesi", "Şeker", "Tuz"), summary.rows.map { it.name })
        assertEquals(listOf(10.0, 45.5, null), summary.rows.map { it.percentage })
        assertEquals(
            listOf(
                IngredientPercentageSource.DECLARED,
                IngredientPercentageSource.OPEN_FOOD_FACTS_ESTIMATE,
                IngredientPercentageSource.NOT_REPORTED
            ),
            summary.rows.map { it.source }
        )
        assertTrue(summary.note.contains("tahmindir"))
        assertTrue(summary.note.contains("üretici tarafından doğrulanmış reçete"))
        assertTrue(summary.note.contains("tekil içerik miktarı çıkarmaz"))
        assertTrue(summary.note.contains("Tuz"))
        assertTrue(summary.note.contains("kalan yaklaşık %44,5"))
    }

    @Test
    fun missingPercentagesAreNotDividedIntoInventedEqualShares() {
        val summary = IngredientTextSummary.build(
            entries = listOf(IngredientEntry("Su"), IngredientEntry("Şeker"), IngredientEntry("Tuz"))
        )

        assertTrue(summary.rows.all { it.percentage == null })
        assertTrue(summary.rows.all { it.source == IngredientPercentageSource.NOT_REPORTED })
        assertTrue(summary.note.contains("oranları belirlenemiyor"))
        assertTrue(summary.note.contains("Yüzdeler eşit dağıtılmadı"))
        assertNull(summary.packageAmountsNote)
    }

    @Test
    fun conflictingSourcePercentagesAreShownAsReportedWithoutNormalization() {
        val summary = IngredientTextSummary.build(
            entries = listOf(
                IngredientEntry("Şeker", declaredPercent = 70.0),
                IngredientEntry("Kakao", declaredPercent = 40.0)
            )
        )

        assertEquals(listOf(70.0, 40.0), summary.rows.map { it.percentage })
        assertTrue(summary.note.contains("toplamı %110 ile tutarlı değil"))
        assertTrue(summary.note.contains("olduğu gibi gösterilir"))
        assertTrue(summary.note.contains("normalize edilmedi"))
        assertFalse(summary.note.contains("%63,64"))
    }

    @Test
    fun explicitPercentagesAreConvertedToDeclaredPackageMassOnly() {
        val summary = IngredientTextSummary.build(
            entries = listOf(
                IngredientEntry("Şeker", declaredPercent = 20.0, openFoodFactsPercentEstimate = 19.0),
                IngredientEntry("Kakao", declaredPercent = 10.0),
                IngredientEntry("Süt", openFoodFactsPercentEstimate = 30.0),
                IngredientEntry("Tuz")
            ),
            packageQuantity = "250 g"
        )

        assertTrue(summary.packageAmountsNote.orEmpty().contains("tam 250 g pakette"))
        assertTrue(summary.packageAmountsNote.orEmpty().contains("Şeker ≈ 50 g"))
        assertTrue(summary.packageAmountsNote.orEmpty().contains("Kakao ≈ 25 g"))
        assertFalse(summary.packageAmountsNote.orEmpty().contains("Süt"))
        assertFalse(summary.packageAmountsNote.orEmpty().contains("Yüzdesi belirtilmeyen"))
        assertTrue(summary.packageAmountsNote.orEmpty().contains("tahminleri bu paket gramı hesabına dahil edilmedi"))
    }

    @Test
    fun declaredPackageMassIsNotConvertedFromVolumeAndUnreportedRemainderIsNotAnIngredient() {
        val volumeSummary = IngredientTextSummary.build(
            entries = listOf(IngredientEntry("Şeker", declaredPercent = 20.0)),
            packageQuantity = "330 ml"
        )
        assertTrue(volumeSummary.packageAmountsNote.orEmpty().contains("yoğunluk bilgisi yok"))

        val massSummary = IngredientTextSummary.build(
            entries = listOf(IngredientEntry("Şeker", declaredPercent = 20.0)),
            packageQuantity = "250 g"
        )
        assertTrue(massSummary.packageAmountsNote.orEmpty().contains("Bildirilmeyen kısım ≈ 200 g"))
        assertTrue(massSummary.packageAmountsNote.orEmpty().contains("katkı maddesi varsayılmaz"))
    }
}
