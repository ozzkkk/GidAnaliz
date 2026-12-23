package com.ozzkkk.gidanaliz.ingredients

import com.ozzkkk.gidanaliz.nutrition.PackageQuantityParser
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Percentage provenance shown beside a plain-text ingredient name. */
enum class IngredientPercentageSource {
    DECLARED,
    OPEN_FOOD_FACTS_ESTIMATE,
    NOT_REPORTED
}

data class IngredientTextRow(
    val name: String,
    val percentage: Double?,
    val source: IngredientPercentageSource
)

data class IngredientTextSummaryResult(
    val rows: List<IngredientTextRow>,
    val note: String,
    val packageAmountsNote: String?
)

/** Builds text-only ingredient percentages and explicitly declared package-mass summaries. */
object IngredientTextSummary {
    fun build(
        entries: List<IngredientEntry>,
        displayNames: List<String> = entries.map { it.name },
        packageQuantity: String? = null,
        isUserEntered: Boolean = false
    ): IngredientTextSummaryResult {
        val rows = entries.mapIndexed { index, entry ->
            val name = displayNames.getOrNull(index)?.takeIf { it.isNotBlank() } ?: entry.name
            when {
                entry.declaredPercent != null -> IngredientTextRow(
                    name = formatIngredientLabel(name),
                    percentage = entry.declaredPercent,
                    source = IngredientPercentageSource.DECLARED
                )
                entry.isOpenFoodFactsEstimate -> IngredientTextRow(
                    name = formatIngredientLabel(name),
                    percentage = entry.compositionPercent,
                    source = IngredientPercentageSource.OPEN_FOOD_FACTS_ESTIMATE
                )
                else -> IngredientTextRow(
                    name = formatIngredientLabel(name),
                    percentage = null,
                    source = IngredientPercentageSource.NOT_REPORTED
                )
            }
        }
        val note = buildCompositionNote(entries, rows, isUserEntered)
        val packageAmountsNote = buildPackageAmountsNote(entries, rows, packageQuantity, isUserEntered)
        return IngredientTextSummaryResult(rows, note, packageAmountsNote)
    }

    private fun buildCompositionNote(
        entries: List<IngredientEntry>,
        rows: List<IngredientTextRow>,
        isUserEntered: Boolean
    ): String {
        val declared = entries.filter { it.declaredPercent != null }
        val estimated = entries.filter { it.isOpenFoodFactsEstimate }
        val unmeasured = entries.filter { it.compositionPercent == null }
        val quantifiedTotal = entries.sumOf { it.compositionPercent ?: 0.0 }
        val declaredTotal = declared.sumOf { it.declaredPercent ?: 0.0 }
        val inconsistent = quantifiedTotal > 100.0 || (quantifiedTotal >= 100.0 && unmeasured.isNotEmpty())
        val source = if (isUserEntered) "Kullanıcı girişinde" else "Kaynak metinde"

        if (declared.isEmpty() && estimated.isEmpty()) {
            return "$source açıkça beyan edilmiş yüzde veya eşleşen Open Food Facts tahmini bulunmuyor; içerik oranları belirlenemiyor. Yüzdeler eşit dağıtılmadı."
        }

        if (inconsistent) {
            val sources = if (estimated.isNotEmpty()) {
                "$source beyanları ve Open Food Facts tahminleri"
            } else {
                "$source beyan edilen yüzdeler"
            }
            val estimateCaveat = if (estimated.isNotEmpty()) {
                " Open Food Facts tahminleri üretici tarafından doğrulanmış reçete değildir; besin tablosundan tekil içerik miktarı çıkarılmaz."
            } else {
                ""
            }
            return "$sources toplamı %${formatNumber(quantifiedTotal)} ile tutarlı değil. Her içerik için verilen değer olduğu gibi gösterilir; yüzdeler %100'e normalize edilmedi.$estimateCaveat"
        }

        if (estimated.isNotEmpty()) {
            val note = StringBuilder(
                "Open Food Facts yüzdeleri tahmindir; üretici tarafından doğrulanmış reçete miktarı değildir. $source açıkça beyan edilen yüzdeler önceliklidir; GıdAnaliz besin tablosundan tekil içerik miktarı çıkarmaz."
            )
            when {
                unmeasured.isNotEmpty() -> {
                    val names = rows.filter { it.source == IngredientPercentageSource.NOT_REPORTED }
                        .joinToString(", ") { it.name }
                    val remainder = (100.0 - quantifiedTotal).coerceAtLeast(0.0)
                    note.append(" Yüzdesi bulunmayan içerikler ($names) için tekil oran atanmadı; aritmetik kalan yaklaşık %${formatNumber(remainder)}'dir ve katkı maddesi olduğu varsayılmaz.")
                }
                quantifiedTotal < 100.0 -> note.append(
                    " Açıkça beyan edilen ve tahmin edilen yüzdeler toplamı yaklaşık %${formatNumber(quantifiedTotal)}; kalan pay kaynak verisinde tahmin edilmemiştir."
                )
                else -> note.append(" Mevcut yüzdeler reçete miktarını kanıtlamaz.")
            }
            return note.toString()
        }

        if (unmeasured.isNotEmpty()) {
            val names = rows.filter { it.source == IngredientPercentageSource.NOT_REPORTED }
                .joinToString(", ") { it.name }
            val remainder = (100.0 - declaredTotal).coerceAtLeast(0.0)
            return "$source açıkça beyan edilen yüzdeler korunur. Yüzdesi belirtilmeyen içerikler ($names) için tekil oran atanmadı; aritmetik kalan yaklaşık %${formatNumber(remainder)}'dir. Kalan pay belirli bir içeriğe veya katkı maddesine bağlanmaz."
        }

        return if (declaredTotal < 100.0) {
            "$source açıkça beyan edilen yüzdeler toplamı %${formatNumber(declaredTotal)}. Kalan yaklaşık %${formatNumber(100.0 - declaredTotal)} “bildirilmeyen kısım”dır; belirli bir içeriğe veya katkı maddesine bağlanmaz."
        } else {
            "$source açıkça beyan edilen içerik yüzdeleri olduğu gibi gösterilir; belirtilmeyen miktarlar uydurulmaz."
        }
    }

    private fun buildPackageAmountsNote(
        entries: List<IngredientEntry>,
        rows: List<IngredientTextRow>,
        rawPackageQuantity: String?,
        isUserEntered: Boolean
    ): String? {
        val declaredIndices = entries.indices.filter { entries[it].declaredPercent != null }
        if (declaredIndices.isEmpty()) return null

        val declaredTotal = declaredIndices.sumOf { entries[it].declaredPercent ?: 0.0 }
        val quantity = PackageQuantityParser.parse(rawPackageQuantity)
            ?: return "İçerik yüzdeleri tam paket miktarına çevrilmedi; net gramaj açık biçimde okunamadı."
        if (quantity.unit != "g") {
            return "İçerik yüzdeleri paketteki kütleye çevrilmedi; net miktar hacim olarak verilmiş ve yoğunluk bilgisi yok."
        }
        if (declaredTotal > 100.0) {
            return "Beyan edilen içerik yüzdeleri toplamı %100'ü aşıyor; tam paket gramajları hesaplanmadı."
        }

        val amounts = declaredIndices.map { index ->
            val amount = quantity.amount * (entries[index].declaredPercent ?: 0.0) / 100.0
            "${rows[index].name} ≈ ${formatNumber(amount)} g"
        }.toMutableList()
        val hasEstimates = entries.any { it.isOpenFoodFactsEstimate }
        if (!hasEstimates && declaredTotal < 100.0) {
            val unmeasuredNames = rows.indices
                .filter { entries[it].compositionPercent == null }
                .map { rows[it].name }
            val remainderLabel = if (unmeasuredNames.isNotEmpty()) {
                "Yüzdesi belirtilmeyen içerikler (${unmeasuredNames.joinToString(", ")})"
            } else {
                "Bildirilmeyen kısım"
            }
            val remainderAmount = quantity.amount * (100.0 - declaredTotal) / 100.0
            amounts += "$remainderLabel ≈ ${formatNumber(remainderAmount)} g"
        }

        val caveat = if (hasEstimates) {
            " Open Food Facts tahminleri bu paket gramı hesabına dahil edilmedi."
        } else {
            " Kalan miktar katkı maddesi varsayılmaz."
        }
        val origin = if (isUserEntered) "Kullanıcı girişinde" else "Kaynak metinde"
        return "$origin açıkça beyan edilen yüzdelere göre tam ${formatNumber(quantity.amount)} g pakette: ${amounts.joinToString("; ")}.$caveat"
    }

    private fun formatIngredientLabel(value: String): String {
        val cleaned = value
            .replace(Regex("[_`]+"), " ")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s+([,;.:)])")) { match -> match.groupValues[1] }
            .trim()
            .trim(',', ';', '.', ':')
            .trim()
        if (cleaned.isEmpty()) return "İçerik"
        return cleaned.replaceFirstChar { character ->
            if (character.isLowerCase()) character.titlecase(Locale("tr", "TR")) else character.toString()
        }
    }

    private fun formatNumber(value: Double): String {
        val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
        return DecimalFormat("0.##", symbols).format(value)
    }
}
