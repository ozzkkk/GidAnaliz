package com.ozzkkk.gidanaliz.nutrition

import kotlin.math.roundToInt

/** Nutrients with an EU adult reference intake in Regulation (EU) No 1169/2011, Annex XIII, Part B. */
enum class NutrientId(val label: String, val unit: String) {
    ENERGY("Enerji", "kcal"),
    FAT("Yağ", "g"),
    SATURATED_FAT("Doymuş yağ", "g"),
    CARBOHYDRATES("Karbonhidrat", "g"),
    SUGARS("Şekerler", "g"),
    PROTEIN("Protein", "g"),
    SALT("Tuz", "g")
}

enum class NutrientBasis(val label: String, val keySuffix: String) {
    PER_100G("100 g", "100g"),
    PER_100ML("100 ml", "100ml")
}

data class NutrientAssessment(
    val id: NutrientId,
    /** Amount per 100 g/ml, or null when the source did not provide a usable value. */
    val amountPer100: Double?,
    /** The basis reported by the source; null when amountPer100 is unknown. */
    val basis: NutrientBasis?,
    /** Approximate percentage of the adult reference intake for the same 100 g/ml. */
    val referenceIntakePercent: Int?,
    /** Unrounded reference-intake share, used only to order visual comparisons consistently. */
    val referenceIntakePercentExact: Double? = null
)

data class NutritionAnalysis(
    val nutrients: List<NutrientAssessment>,
    val reportedNutrientCount: Int,
    val referenceNote: String
)

/**
 * Transparent display-only nutrition calculations. This does not produce a health score,
 * personalized target, diagnosis, or recommendation. Missing and invalid inputs remain null.
 *
 * Reference values: Regulation (EU) No 1169/2011, Annex XIII, Part B (adult reference intakes):
 * https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=CELEX:32011R1169
 */
object NutritionAnalyzer {
    private const val KJ_PER_KCAL = 4.184
    private const val MAX_GRAMS_PER_100 = 100.0
    private const val MAX_KILOCALORIES_PER_100 = 1_000.0

    private val definitions = listOf(
        Definition(
            id = NutrientId.ENERGY,
            referenceIntake = 2_000.0,
            maxPer100 = MAX_KILOCALORIES_PER_100,
            candidates = listOf(
                MeasurementKey("energy-kcal_100g", NutrientBasis.PER_100G, 1.0),
                MeasurementKey("energy-kj_100g", NutrientBasis.PER_100G, 1.0 / KJ_PER_KCAL),
                MeasurementKey("energy_100g", NutrientBasis.PER_100G, 1.0 / KJ_PER_KCAL),
                MeasurementKey("energy-kcal_100ml", NutrientBasis.PER_100ML, 1.0),
                MeasurementKey("energy-kj_100ml", NutrientBasis.PER_100ML, 1.0 / KJ_PER_KCAL),
                MeasurementKey("energy_100ml", NutrientBasis.PER_100ML, 1.0 / KJ_PER_KCAL)
            )
        ),
        Definition(
            NutrientId.FAT,
            70.0,
            candidates = per100Candidates("fat")
        ),
        Definition(
            NutrientId.SATURATED_FAT,
            20.0,
            candidates = per100Candidates("saturated-fat")
        ),
        Definition(
            NutrientId.CARBOHYDRATES,
            260.0,
            candidates = per100Candidates("carbohydrates")
        ),
        Definition(
            NutrientId.SUGARS,
            90.0,
            candidates = per100Candidates("sugars")
        ),
        Definition(
            NutrientId.PROTEIN,
            50.0,
            candidates = per100Candidates("proteins")
        ),
        Definition(
            NutrientId.SALT,
            6.0,
            candidates = per100Candidates("salt")
        )
    )

    private const val REFERENCE_NOTE =
        "Yüzdeler, AB 1169/2011 Ek XIII Bölüm B'deki yetişkin referans alımlarına göre 100 g veya 100 ml için yaklaşık karşılaştırmadır. " +
            "Kişiye özel hedef, üst sınır veya sağlık önerisi değildir."

    fun analyze(nutriments: Map<String, Any?>?): NutritionAnalysis {
        val values = nutriments.orEmpty()
        val assessments = definitions.map { definition ->
            val measurement = readMeasurement(values, definition)
            val exactPercent = measurement?.amount?.let {
                it / definition.referenceIntake * 100.0
            }
            val percent = exactPercent?.roundToInt()
            NutrientAssessment(
                id = definition.id,
                amountPer100 = measurement?.amount,
                basis = measurement?.basis,
                referenceIntakePercent = percent,
                referenceIntakePercentExact = exactPercent
            )
        }
        return NutritionAnalysis(
            nutrients = assessments,
            reportedNutrientCount = assessments.count { it.amountPer100 != null },
            referenceNote = REFERENCE_NOTE
        )
    }

    private fun readMeasurement(
        nutriments: Map<String, Any?>,
        definition: Definition
    ): Measurement? = definition.candidates.firstNotNullOfOrNull { candidate ->
        val parsed = parseNumber(nutriments[candidate.key]) ?: return@firstNotNullOfOrNull null
        val normalized = parsed * candidate.multiplier
        if (!normalized.isFinite() || normalized < 0.0 || normalized > definition.maxPer100) {
            return@firstNotNullOfOrNull null
        }
        Measurement(normalized, candidate.basis)
    }

    private fun parseNumber(value: Any?): Double? {
        val parsed = when (value) {
            is Number -> value.toDouble()
            is String -> value.trim().replace(',', '.').toDoubleOrNull()
            else -> null
        }
        return parsed?.takeIf { it.isFinite() && it >= 0.0 }
    }

    private fun per100Candidates(nutrientKey: String): List<MeasurementKey> = listOf(
        MeasurementKey("${nutrientKey}_100g", NutrientBasis.PER_100G),
        MeasurementKey("${nutrientKey}_100ml", NutrientBasis.PER_100ML)
    )

    private data class Definition(
        val id: NutrientId,
        val referenceIntake: Double,
        val candidates: List<MeasurementKey>,
        val maxPer100: Double = MAX_GRAMS_PER_100
    )

    private data class MeasurementKey(
        val key: String,
        val basis: NutrientBasis,
        val multiplier: Double = 1.0
    )

    private data class Measurement(
        val amount: Double,
        val basis: NutrientBasis
    )
}
