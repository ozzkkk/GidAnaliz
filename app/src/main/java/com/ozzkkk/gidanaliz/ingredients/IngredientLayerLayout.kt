package com.ozzkkk.gidanaliz.ingredients

import java.text.Normalizer
import java.util.Locale

/** Ingredient-specific material used to texture a layer in the schematic package silhouette. */
enum class IngredientMaterial {
    SUGAR,
    OIL,
    SALT,
    YEAST,
    FLOUR,
    GRAIN,
    COCOA,
    DAIRY,
    WATER,
    HONEY,
    HERB,
    GENERIC
}

data class IngredientLayer(
    val ingredient: IngredientEntry,
    val material: IngredientMaterial
) {
    val hasDeclaredPercent: Boolean get() = ingredient.declaredPercent != null
    val hasEstimatedPercent: Boolean get() = ingredient.isOpenFoodFactsEstimate
    val hasReportedPercent: Boolean get() = ingredient.compositionPercent != null
}

/**
 * Orders declared and Open Food Facts estimated percentages from smallest to largest. Entries with
 * no available percentage remain unmeasured; estimates are never presented as label declarations.
 */
object IngredientLayerLayout {
    fun build(entries: List<IngredientEntry>): List<IngredientLayer> {
        val unmeasured = entries.filter { it.compositionPercent == null }.asReversed()
        val measured = entries
            .filter { it.compositionPercent != null }
            .sortedBy { it.compositionPercent ?: Double.POSITIVE_INFINITY }

        return (unmeasured + measured).map { ingredient ->
            IngredientLayer(
                ingredient = ingredient,
                material = classify(ingredient.name)
            )
        }
    }

    /**
     * Returns visible height fractions for the package layers. Declared and estimated values retain their
     * relative ratios. When values are missing or conflict, unknown layers stay illustrative.
     */
    fun heightFractions(layers: List<IngredientLayer>): List<Double> {
        if (layers.isEmpty()) return emptyList()

        val measuredCount = layers.count { it.hasReportedPercent }
        val unmeasuredCount = layers.size - measuredCount
        val unmeasuredShare = when {
            unmeasuredCount == 0 -> 0.0
            measuredCount == 0 -> 1.0
            else -> (0.06 + 0.06 * unmeasuredCount).coerceAtMost(0.42)
        }
        val measuredShare = 1.0 - unmeasuredShare
        val totalReportedPercent = layers.sumOf { it.ingredient.compositionPercent ?: 0.0 }

        return layers.map { layer ->
            val percent = layer.ingredient.compositionPercent
            if (percent == null) {
                unmeasuredShare / unmeasuredCount
            } else if (totalReportedPercent > 0.0) {
                measuredShare * percent / totalReportedPercent
            } else {
                measuredShare / measuredCount
            }
        }
    }

    internal fun classify(name: String): IngredientMaterial {
        val normalized = Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        val words = normalized.split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() }
            .toSet()

        fun containsAny(vararg tokens: String): Boolean = tokens.any { token ->
            if (' ' in token) normalized.contains(token) else token in words
        }

        return when {
            containsAny("sugar", "seker", "sakkaroz", "sucrose", "glucose", "glikoz", "fructose", "fruktoz", "dextrose", "dekstroz") -> IngredientMaterial.SUGAR
            containsAny("cocoa", "cacao", "kakao", "chocolate", "cikolata") -> IngredientMaterial.COCOA
            containsAny("salt", "tuz", "sodium chloride", "sodyum klorur") -> IngredientMaterial.SALT
            containsAny("milk", "sut", "cream", "krema", "yogurt", "yoghurt", "cheese", "peynir", "butter", "tereyagi") -> IngredientMaterial.DAIRY
            containsAny("oil", "yag", "yagi", "olive", "zeytin", "zeytinyagi", "sunflower", "aycicek", "coconut", "hindistan cevizi", "vegetable oil", "bitkisel yag") -> IngredientMaterial.OIL
            containsAny("honey", "bal", "syrup", "surup", "molasses", "pekmez") -> IngredientMaterial.HONEY
            containsAny("water", "su") -> IngredientMaterial.WATER
            containsAny("yeast", "dry yeast", "active dry yeast", "instant yeast", "baker yeast", "levure", "hefe", "maya") -> IngredientMaterial.YEAST
            containsAny("rye flour", "wholegrain flour", "whole grain flour", "cavdar unu", "bugday unu", "flour", "un", "starch", "nisasta", "tapioca", "manioc") -> IngredientMaterial.FLOUR
            containsAny("rye", "cavdar", "rice", "pirinc", "oat", "yulaf", "corn", "misir", "wheat", "bugday", "barley", "arpa", "grain", "cereal", "semolina", "irmik", "quinoa", "kinoa", "sesame", "susam") -> IngredientMaterial.GRAIN
            containsAny("herb", "spice", "baharat", "parsley", "maydanoz", "basil", "feslegen", "mint", "nane", "thyme", "kekik") -> IngredientMaterial.HERB
            else -> IngredientMaterial.GENERIC
        }
    }
}
