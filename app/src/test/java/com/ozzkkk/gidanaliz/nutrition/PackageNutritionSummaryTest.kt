package com.ozzkkk.gidanaliz.nutrition

import org.junit.Assert.assertTrue
import org.junit.Test

class PackageNutritionSummaryTest {
    @Test
    fun `scales compatible nutrients while identifying overlap with ingredient quantities`() {
        val analysis = NutritionAnalysis(
            nutrients = listOf(
                NutrientAssessment(NutrientId.ENERGY, 180.0, NutrientBasis.PER_100G, 9),
                NutrientAssessment(NutrientId.FAT, 10.0, NutrientBasis.PER_100G, 14),
                NutrientAssessment(NutrientId.SATURATED_FAT, 4.0, NutrientBasis.PER_100G, 20),
                NutrientAssessment(NutrientId.CARBOHYDRATES, 20.0, NutrientBasis.PER_100G, 8),
                NutrientAssessment(NutrientId.SUGARS, 12.0, NutrientBasis.PER_100G, 13),
                NutrientAssessment(NutrientId.SALT, 0.6, NutrientBasis.PER_100G, 10)
            ),
            reportedNutrientCount = 6,
            referenceNote = ""
        )

        val summary = PackageNutritionSummary.build(analysis, "250 g")

        assertTrue(summary.contains("tam 250 g pakette"))
        assertTrue(summary.contains("Enerji 450 kcal"))
        assertTrue(summary.contains("Yağ 25 g"))
        assertTrue(summary.contains("Şekerler 30 g"))
        assertTrue(summary.contains("doğrudan içerik gramajı değildir"))
        assertTrue(summary.contains("şekerler toplam karbonhidratın içindedir"))
        assertTrue(summary.contains("doymuş yağ toplam yağın içindedir"))
        assertTrue(summary.contains("tuz değeri, eklenmiş tuzun gramajını tek başına kanıtlamaz"))
    }

    @Test
    fun `shows package salt nutrient total separately from unquantified ingredient mass`() {
        val analysis = NutritionAnalysis(
            nutrients = listOf(
                NutrientAssessment(NutrientId.SALT, 0.3, NutrientBasis.PER_100G, 5),
                NutrientAssessment(NutrientId.SUGARS, 8.0, NutrientBasis.PER_100G, 9)
            ),
            reportedNutrientCount = 2,
            referenceNote = ""
        )

        val summary = PackageNutritionSummary.buildIngredientRelated(analysis, "400 g")

        assertTrue(summary.contains("tam 400 g pakette"))
        assertTrue(summary.contains("Tuz 1,2 g"))
        assertTrue(summary.contains("Şekerler 32 g"))
        assertTrue(summary.contains("besin tablosu toplamlarıdır, içerik gramajı değildir ve kalan paya ayrıca eklenmez"))
        assertTrue(summary.contains("tuz değeri, eklenmiş tuzun gramajını tek başına kanıtlamaz"))
    }

    @Test
    fun `does not convert between package mass and per volume nutrition basis`() {
        val analysis = NutritionAnalysis(
            nutrients = listOf(
                NutrientAssessment(NutrientId.SUGARS, 10.0, NutrientBasis.PER_100ML, 11)
            ),
            reportedNutrientCount = 1,
            referenceNote = ""
        )

        val summary = PackageNutritionSummary.build(analysis, "200 g")

        assertTrue(summary.contains("tabanı uyuşmuyor"))
    }
}
