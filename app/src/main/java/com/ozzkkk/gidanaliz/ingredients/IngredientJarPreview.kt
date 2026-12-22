package com.ozzkkk.gidanaliz.ingredients

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val LayerColors = listOf(
    Color(0xFFF2E5C9),
    Color(0xFFE5D1AE),
    Color(0xFFD7C5A5),
    Color(0xFFF1DFAF),
    Color(0xFFE5CFC0),
    Color(0xFFDDE4D2),
    Color(0xFFECE2CF),
    Color(0xFFDCC8AA),
    Color(0xFFF3E9D6),
    Color(0xFFE0D4C4)
)

private const val MAX_VISIBLE_INGREDIENTS = 12
private val JarShape = RoundedCornerShape(
    topStart = 18.dp,
    topEnd = 18.dp,
    bottomStart = 28.dp,
    bottomEnd = 28.dp
)

/** Schematic jar view of the provided ingredient order; it does not invent ingredient quantities. */
@Composable
fun IngredientJarPreview(
    ingredientsText: String?,
    modifier: Modifier = Modifier,
    isUserEntered: Boolean = false
) {
    val ingredients = remember(ingredientsText) { IngredientTextParser.parse(ingredientsText) }
    if (ingredients.isEmpty()) return

    val visibleIngredients = ingredients.take(MAX_VISIBLE_INGREDIENTS)
    val remainingCount = ingredients.size - visibleIngredients.size

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        Text(
            "İçerik kavanozu",
            color = Color(0xFF237A4B),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            if (isUserEntered) {
                "Kullanıcı tarafından girilen içeriklerin şematik görünümü"
            } else {
                "Kaynakta listelenen içeriklerin şematik görünümü"
            },
            modifier = Modifier.padding(top = 3.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(20.dp)
                    .background(Color(0xFF5C725F), RoundedCornerShape(6.dp))
            )
            Spacer(modifier = Modifier.height(4.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .clip(JarShape)
                    .background(Color(0xFFFFFDF8))
                    .border(2.dp, Color(0xFF8FA59B), JarShape)
            ) {
                visibleIngredients.forEachIndexed { index, ingredient ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .background(LayerColors[index % LayerColors.size])
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${index + 1}.",
                            modifier = Modifier.width(24.dp),
                            color = Color(0xFF52655A),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = ingredient.name,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color(0xFF332F28),
                            style = MaterialTheme.typography.bodySmall
                        )
                        ingredient.declaredPercent?.let { percent ->
                            Text(
                                text = "%${formatPercent(percent)}",
                                modifier = Modifier.padding(start = 5.dp),
                                color = Color(0xFF52655A),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                if (remainingCount > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .background(Color(0xFFE7ECE5))
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            "+$remainingCount içerik daha",
                            color = Color(0xFF52655A),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        Text(
            if (isUserEntered) {
                "Katman sırası, kullanıcı girişindeki sıradır; katman yükseklikleri ve renkler miktar oranı değildir. Yüzdeler yalnızca girilen metinde açıkça yazıyorsa gösterilir."
            } else {
                "Katman sırası, kaynak listesinin sırasıdır; katman yükseklikleri ve renkler miktar oranı değildir. Yüzdeler yalnızca kaynak metinde açıkça yazıyorsa gösterilir."
            },
            modifier = Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun formatPercent(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}
