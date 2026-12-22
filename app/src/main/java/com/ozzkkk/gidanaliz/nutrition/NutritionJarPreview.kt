package com.ozzkkk.gidanaliz.nutrition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ozzkkk.gidanaliz.R
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

private const val NUTRITION_JAR_ASPECT_RATIO = 346f / 517f
private val NutritionJarCardShape = RoundedCornerShape(16.dp)

/** Shows reported nutrition values as top-to-bottom layers, from the smallest reference share. */
@Composable
fun NutritionJarPreview(
    analysis: NutritionAnalysis,
    isUserEntered: Boolean,
    modifier: Modifier = Modifier
) {
    val layers = remember(analysis.nutrients) { NutritionJarLayout.build(analysis.nutrients) }
    if (layers.isEmpty()) return

    val heightFractions = remember(layers) { NutritionJarLayout.heightFractions(layers) }
    val jarPainter = painterResource(R.drawable.ingredient_jar_overlay)
    val sourceDescription = if (isUserEntered) "girilen" else "kaynakta bildirilen"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                NutritionJarCardShape
            )
            .padding(14.dp)
    ) {
        Text(
            "Besin değerleri kavanozu",
            color = Color(0xFF237A4B),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "Yetişkin referans payı en düşük olan besin üstte",
            modifier = Modifier.padding(top = 3.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .background(Color.White, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .aspectRatio(NUTRITION_JAR_ASPECT_RATIO),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawNutritionJarContents(layers, heightFractions)
                }

                val layerCenters = remember(heightFractions) {
                    var currentTop = 0.29
                    heightFractions.map { fraction ->
                        val center = currentTop + fraction / 2.0
                        currentTop += fraction
                        center.toFloat()
                    }
                }
                layers.forEachIndexed { index, layer ->
                    val fraction = heightFractions.getOrElse(index) { 0.0 }
                    val centerY = layerCenters.getOrElse(index) { 0.5f }
                    val layerHeightDp = maxHeight.value * 0.655f * fraction.toFloat()
                    val compact = layerHeightDp < 38f
                    val labelFontSize = if (compact) {
                        (layerHeightDp * 0.24f).coerceIn(7f, 9f).sp
                    } else {
                        (layerHeightDp * 0.22f).coerceIn(9f, 12f).sp
                    }
                    val assessment = layer.assessment
                    val amount = assessment.amountPer100 ?: 0.0
                    val basis = assessment.basis?.label.orEmpty()
                    val referencePercent = assessment.referenceIntakePercent
                        ?: layer.referenceIntakePercent.roundToInt()
                    val detail = "${formatAmount(amount)} ${assessment.id.unit} / $basis · %$referencePercent RI"

                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = maxHeight * (centerY - 0.5f))
                            .widthIn(max = maxWidth * 0.66f)
                            .background(Color.White.copy(alpha = 0.91f), RoundedCornerShape(7.dp))
                            .border(1.dp, Color(0x57234C30), RoundedCornerShape(7.dp))
                            .padding(horizontal = 7.dp, vertical = if (compact) 1.dp else 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = assessment.id.label,
                            color = Color(0xFF26372C),
                            fontSize = labelFontSize,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = labelFontSize * 1.05f,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = detail,
                            color = Color(0xFF48674F),
                            fontSize = (labelFontSize.value * 0.76f).coerceAtLeast(6.5f).sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = labelFontSize * 0.82f,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Image(
                    painter = jarPainter,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
            }
        }

        Text(
            "$sourceDescription besin değerleri gösterilir. Farklı birimler yetişkin referans alım yüzdesine göre karşılaştırılır; yükseklikler etiketlerin okunması için temsili ve alt sınırlandırılmıştır, gerçek ürün bileşimi değildir. Bildirilmeyen değerler kavanoza eklenmez.",
            modifier = Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun DrawScope.drawNutritionJarContents(
    layers: List<NutritionJarLayer>,
    heightFractions: List<Double>
) {
    val width = size.width
    val height = size.height
    val interior = Path().apply {
        moveTo(width * 0.29f, height * 0.275f)
        cubicTo(width * 0.29f, height * 0.305f, width * 0.225f, height * 0.305f, width * 0.185f, height * 0.33f)
        cubicTo(width * 0.15f, height * 0.35f, width * 0.135f, height * 0.39f, width * 0.135f, height * 0.435f)
        lineTo(width * 0.125f, height * 0.89f)
        cubicTo(width * 0.125f, height * 0.93f, width * 0.17f, height * 0.945f, width * 0.27f, height * 0.945f)
        lineTo(width * 0.73f, height * 0.945f)
        cubicTo(width * 0.83f, height * 0.945f, width * 0.875f, height * 0.93f, width * 0.875f, height * 0.89f)
        lineTo(width * 0.865f, height * 0.435f)
        cubicTo(width * 0.865f, height * 0.39f, width * 0.85f, height * 0.35f, width * 0.815f, height * 0.33f)
        cubicTo(width * 0.775f, height * 0.305f, width * 0.71f, height * 0.305f, width * 0.71f, height * 0.275f)
        close()
    }

    clipPath(interior) {
        drawRect(
            color = Color(0xFFF7F5EF).copy(alpha = 0.38f),
            topLeft = Offset(0f, height * 0.27f),
            size = Size(width, height * 0.68f)
        )

        val fillTop = height * 0.29f
        val fillBottom = height * 0.945f
        val fillHeight = fillBottom - fillTop
        var currentTop = fillTop

        layers.forEachIndexed { index, layer ->
            val layerHeight = fillHeight * heightFractions.getOrElse(index) { 0.0 }.toFloat()
            val layerBottom = currentTop + layerHeight
            val palette = nutritionPalette(layer.assessment.id)
            drawRect(
                brush = Brush.horizontalGradient(palette, startX = 0f, endX = width),
                topLeft = Offset(0f, currentTop),
                size = Size(width, layerHeight.coerceAtLeast(1f))
            )

            val random = Random(layer.assessment.id.ordinal * 997 + index)
            val particleCount = (width * layerHeight / 180f).toInt().coerceIn(8, 140)
            repeat(particleCount) {
                val x = random.nextFloat() * width
                val y = currentTop + random.nextFloat() * layerHeight
                drawCircle(
                    color = palette.last().copy(alpha = 0.42f),
                    radius = 0.7f + random.nextFloat() * 1.4f,
                    center = Offset(x, y)
                )
            }
            drawLine(
                color = Color.White.copy(alpha = 0.62f),
                start = Offset(width * 0.14f, currentTop),
                end = Offset(width * 0.86f, currentTop),
                strokeWidth = 1.2f
            )
            currentTop = layerBottom
        }
    }
}

private fun nutritionPalette(id: NutrientId): List<Color> = when (id) {
    NutrientId.ENERGY -> listOf(Color(0xFFF4D69A), Color(0xFFE8B35B), Color(0xFFFFE7B1))
    NutrientId.FAT -> listOf(Color(0xFFF2D77B), Color(0xFFD8A637), Color(0xFFFFEB9C))
    NutrientId.SATURATED_FAT -> listOf(Color(0xFFE6A9A4), Color(0xFFBF7775), Color(0xFFF4C9BF))
    NutrientId.CARBOHYDRATES -> listOf(Color(0xFFC4D9A5), Color(0xFF8CA36E), Color(0xFFE1EDC6))
    NutrientId.SUGARS -> listOf(Color(0xFFF0D199), Color(0xFFCE9F52), Color(0xFFFFE6B5))
    NutrientId.PROTEIN -> listOf(Color(0xFFB7D2E3), Color(0xFF82A9C0), Color(0xFFDCECF4))
    NutrientId.SALT -> listOf(Color(0xFFE3E6E0), Color(0xFFBDC5BD), Color(0xFFF8FAF5))
}

private fun formatAmount(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}
