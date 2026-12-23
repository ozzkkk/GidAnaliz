package com.ozzkkk.gidanaliz.ingredients

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ozzkkk.gidanaliz.ProductIngredientData

/** Shows ingredient percentages as source-labelled text, without a package or composition illustration. */
@Composable
fun IngredientCompositionText(
    ingredientsText: String?,
    isUserEntered: Boolean,
    packageQuantity: String?,
    ingredientEstimates: List<ProductIngredientData>?
) {
    val entries = remember(ingredientsText, ingredientEstimates) {
        IngredientEstimateMapper.attachOpenFoodFactsEstimates(
            IngredientTextParser.parse(ingredientsText),
            ingredientEstimates
        )
    }
    if (entries.isEmpty()) return

    val summary = remember(entries, packageQuantity, isUserEntered) {
        IngredientTextSummary.build(
            entries = entries,
            packageQuantity = packageQuantity,
            isUserEntered = isUserEntered
        )
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            "İçerik yüzdeleri",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall
        )
        Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            summary.rows.forEach { row ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(row.name, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        when (row.source) {
                            IngredientPercentageSource.DECLARED -> {
                                val origin = if (isUserEntered) "Kullanıcı girişi" else "Kaynak metin"
                                "$origin: %${formatTextNumber(row.percentage ?: 0.0)}"
                            }
                            IngredientPercentageSource.OPEN_FOOD_FACTS_ESTIMATE -> {
                                "Open Food Facts tahmini: ≈ %${formatTextNumber(row.percentage ?: 0.0)}"
                            }
                            IngredientPercentageSource.NOT_REPORTED -> "Yüzde belirtilmemiş"
                        },
                        modifier = Modifier.padding(top = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        Text(
            summary.note,
            modifier = Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        summary.packageAmountsNote?.let { note ->
            Text(
                note,
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private fun formatTextNumber(value: Double): String {
    val symbols = java.text.DecimalFormatSymbols.getInstance(java.util.Locale("tr", "TR"))
    return java.text.DecimalFormat("0.##", symbols).format(value)
}
