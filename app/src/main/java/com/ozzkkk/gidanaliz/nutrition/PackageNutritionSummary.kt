package com.ozzkkk.gidanaliz.nutrition

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Calculates total-package nutrient values only when the explicit net quantity and per-100 basis
 * use the same dimension. The result is a nutrient label summary, not an ingredient breakdown.
 */
object PackageNutritionSummary {
    private val ingredientRelatedNutrients = setOf(
        NutrientId.SALT,
        NutrientId.SUGARS,
        NutrientId.FAT,
        NutrientId.SATURATED_FAT
    )

    fun buildIngredientRelated(analysis: NutritionAnalysis, rawQuantity: String?): String {
        val reported = analysis.nutrients.filter {
            it.id in ingredientRelatedNutrients && it.amountPer100 != null
        }
        if (reported.isEmpty()) return ""
        val quantity = PackageQuantityParser.parse(rawQuantity)
            ?: return "Besin tablosundaki tuz, şeker ve yağ değerleri tam paket miktarına çevrilemedi; net miktar okunamadı."
        val compatible = reported.filter { it.basis == quantity.basis }
        if (compatible.isEmpty()) {
            return "Besin tablosundaki tuz, şeker ve yağ değerleri paket toplamına çevrilemedi; 100 g/100 ml tabanı ile ürün miktarı uyuşmuyor."
        }

        val amounts = compatible.map { nutrient ->
            val amount = nutrient.amountPer100!! * quantity.amount / 100.0
            "${nutrient.id.label} ${formatAmount(amount)} ${nutrient.id.unit}"
        }
        val ids = compatible.map { it.id }.toSet()
        val hasCarbohydratesOnSameBasis = analysis.nutrients.any {
            it.id == NutrientId.CARBOHYDRATES && it.amountPer100 != null && it.basis == quantity.basis
        }
        val caveats = buildList {
            add("besin tablosu toplamlarıdır, içerik gramajı değildir ve kalan paya ayrıca eklenmez")
            if (NutrientId.SUGARS in ids && hasCarbohydratesOnSameBasis) {
                add("şekerler toplam karbonhidratın içindedir")
            }
            if (NutrientId.SATURATED_FAT in ids && NutrientId.FAT in ids) {
                add("doymuş yağ toplam yağın içindedir")
            }
            if (NutrientId.SALT in ids) {
                add("tuz değeri, eklenmiş tuzun gramajını tek başına kanıtlamaz")
            }
            if (reported.any { it.basis != quantity.basis }) {
                add("tabanı farklı değerler ölçeklenmedi")
            }
        }
        return "Besin tablosundan, ayrı bilgi · tam ${formatAmount(quantity.amount)} ${quantity.unit} pakette: ${amounts.joinToString("; ")}. ${caveats.joinToString("; ")}."
    }

    fun build(analysis: NutritionAnalysis, rawQuantity: String?): String {
        if (analysis.reportedNutrientCount == 0) return ""
        val quantity = PackageQuantityParser.parse(rawQuantity)
            ?: return "Tam paket besin miktarları hesaplanamadı; net gramaj/hacim açık biçimde okunamadı."
        val compatible = analysis.nutrients.filter { nutrient ->
            nutrient.amountPer100 != null && nutrient.basis == quantity.basis
        }
        if (compatible.isEmpty()) {
            return "Tam paket besin miktarları hesaplanamadı; ürün miktarı ile bildirilen 100 g/100 ml tabanı uyuşmuyor."
        }

        val totals = compatible.map { nutrient ->
            val amount = nutrient.amountPer100!! * quantity.amount / 100.0
            "${nutrient.id.label} ${formatAmount(amount)} ${nutrient.id.unit}"
        }
        val hasOtherBasis = analysis.nutrients.any { nutrient ->
            nutrient.amountPer100 != null && nutrient.basis != null && nutrient.basis != quantity.basis
        }
        val containsSugarsAndCarbohydrates = compatible.any { it.id == NutrientId.SUGARS }
            && compatible.any { it.id == NutrientId.CARBOHYDRATES }
        val containsFatAndSaturated = compatible.any { it.id == NutrientId.FAT }
            && compatible.any { it.id == NutrientId.SATURATED_FAT }
        val overlapNote = buildList {
            if (containsSugarsAndCarbohydrates) add("şekerler toplam karbonhidratın içindedir")
            if (containsFatAndSaturated) add("doymuş yağ toplam yağın içindedir")
        }.joinToString("; ")
        val caveats = buildList {
            add("bunlar besin tablosu miktarlarıdır, doğrudan içerik gramajı değildir")
            if (overlapNote.isNotEmpty()) add(overlapNote)
            if (compatible.any { it.id == NutrientId.SALT }) {
                add("tuz değeri, eklenmiş tuzun gramajını tek başına kanıtlamaz")
            }
            if (hasOtherBasis) add("farklı 100 g/100 ml tabanındaki değerler ölçeklenmedi")
        }.joinToString("; ")
        return "Besin tablosuna göre tam ${formatAmount(quantity.amount)} ${quantity.unit} pakette: ${totals.joinToString("; ")}. $caveats."
    }

    private fun formatAmount(value: Double): String {
        val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
        return DecimalFormat("0.##", symbols).format(value)
    }
}
