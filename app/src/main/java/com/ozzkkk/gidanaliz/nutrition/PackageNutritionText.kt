package com.ozzkkk.gidanaliz.nutrition

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Shows calculated whole-package nutrition totals as text, with the existing overlap and basis caveats. */
@Composable
fun PackageNutritionText(
    analysis: NutritionAnalysis,
    packageQuantity: String?
) {
    val summary = remember(analysis, packageQuantity) {
        PackageNutritionSummary.build(analysis, packageQuantity)
    }
    if (summary.isBlank()) return

    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            "Tam paket besin özeti",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            summary,
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
