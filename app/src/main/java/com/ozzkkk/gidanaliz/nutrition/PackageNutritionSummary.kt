package com.ozzkkk.gidanaliz.nutrition

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Calculates total-package nutrient values only when the explicit net quantity and per-100 basis
 * use the same dimension. The result is a nutrient label summary, not an ingredient breakdown.
 */
object PackageNutritionSummary {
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
            if (hasOtherBasis) add("farklı 100 g/100 ml tabanındaki değerler ölçeklenmedi")
        }.joinToString("; ")
        return "Besin tablosuna göre tam ${formatAmount(quantity.amount)} ${quantity.unit} pakette: ${totals.joinToString("; ")}. $caveats."
    }

    private fun formatAmount(value: Double): String {
        val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
        return DecimalFormat("0.##", symbols).format(value)
    }
}
