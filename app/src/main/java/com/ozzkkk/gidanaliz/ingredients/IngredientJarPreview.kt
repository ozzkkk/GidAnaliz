package com.ozzkkk.gidanaliz.ingredients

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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ozzkkk.gidanaliz.R
import java.text.DecimalFormat
import java.text.Normalizer
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.random.Random

private const val JAR_IMAGE_ASPECT_RATIO = 346f / 517f
private val JarCardShape = RoundedCornerShape(16.dp)

/**
 * Real-glass jar with ingredient-specific textures and in-layer labels. Declared percentages are
 * sorted and sized proportionally; unreported amounts remain unspecified and illustrative.
 */
@Composable
fun IngredientJarPreview(
    ingredientsText: String?,
    modifier: Modifier = Modifier,
    isUserEntered: Boolean = false
) {
    val ingredients = remember(ingredientsText) { IngredientTextParser.parse(ingredientsText) }
    if (ingredients.isEmpty()) return

    val layers = remember(ingredients) { IngredientJarLayout.build(ingredients) }
    val heightFractions = remember(layers) { IngredientJarLayout.heightFractions(layers) }
    val jarPainter = painterResource(R.drawable.ingredient_jar_overlay)
    val measuredCount = layers.count { it.hasDeclaredPercent }
    val unmeasuredCount = layers.size - measuredCount

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                JarCardShape
            )
            .padding(14.dp)
    ) {
        Text(
            "İçerik kavanozu",
            color = Color(0xFF237A4B),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "İçerik adları kendi katmanlarında; yüzdeler yalnızca kaynakta yazıldığında gösterilir.",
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
                    .aspectRatio(JAR_IMAGE_ASPECT_RATIO),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawJarContents(layers, heightFractions)
                }

                val layerCenters = remember(heightFractions) {
                    var currentBottom = 0.94
                    heightFractions.map { fraction ->
                        val center = currentBottom - fraction / 2.0
                        currentBottom -= fraction
                        center.toFloat()
                    }
                }
                layers.forEachIndexed { index, layer ->
                    val fraction = heightFractions.getOrElse(index) { 0.0 }
                    val centerY = layerCenters.getOrElse(index) { 0.5f }
                    val layerHeightDp = maxHeight.value * 0.65f * fraction.toFloat()
                    val compact = layerHeightDp < 30f
                    val labelFontSize = if (compact) {
                        (layerHeightDp * 0.34f).coerceIn(6f, 8.5f).sp
                    } else {
                        (layerHeightDp * 0.24f).coerceIn(8.5f, 13f).sp
                    }
                    val label = formatIngredientLabel(layer.ingredient.name)
                    val declaredPercent = layer.ingredient.declaredPercent
                    val inlinePercent = if (compact && declaredPercent != null) {
                        " · %${formatPercent(declaredPercent)}"
                    } else {
                        ""
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = maxHeight * (centerY - 0.5f))
                            .widthIn(max = maxWidth * 0.56f)
                            .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(7.dp))
                            .border(1.dp, Color(0x57234C30), RoundedCornerShape(7.dp))
                            .padding(horizontal = 8.dp, vertical = if (compact) 1.dp else 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = label + inlinePercent,
                            color = Color(0xFF26372C),
                            fontSize = labelFontSize,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = labelFontSize * 1.1f,
                            textAlign = TextAlign.Center,
                            maxLines = if (!compact && layerHeightDp > 50f) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!compact) declaredPercent?.let { percent ->
                            Text(
                                text = "%${formatPercent(percent)}",
                                color = Color(0xFF48674F),
                                fontSize = (labelFontSize.value * 0.78f).coerceAtLeast(7.5f).sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = labelFontSize * 0.84f,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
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
            explanationText(
                isUserEntered = isUserEntered,
                measuredCount = measuredCount,
                unmeasuredCount = unmeasuredCount,
                layers = layers
            ),
            modifier = Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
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

private fun explanationText(
    isUserEntered: Boolean,
    measuredCount: Int,
    unmeasuredCount: Int,
    layers: List<IngredientJarLayer>
): String {
    val origin = if (isUserEntered) "girilen metinde" else "kaynak metinde"
    val missingPercentPrefix = if (isUserEntered) "Girilen metinde" else "Kaynak metinde"
    val declaredPercentTotal = layers.sumOf { it.ingredient.declaredPercent ?: 0.0 }
    return when {
        measuredCount == 0 ->
            "$missingPercentPrefix açık yüzde bilgisi yok. Katmanlar içerik türüne göre resmedilir; yükseklikleri temsili olup miktar tahmini değildir."
        declaredPercentTotal == 0.0 && unmeasuredCount > 0 ->
            "Yüzdesi bilinmeyen içerikler ile kaynakta yüzde değeri sıfır olan içerikler kendi gruplarında eşit, temsili yüksekliktedir; gerçek miktar veya oran tahmini değildir."
        declaredPercentTotal == 0.0 ->
            "Kaynakta verilen yüzdelerin toplamı sıfır. Katmanlar yalnızca ayırt etmek için eşit gösterilir; yükseklikler miktar ölçeği değildir."
        unmeasuredCount > 0 ->
            "Yüzdesi bildirilen içerikler küçükten büyüğe sıralanıp kendi aralarında oranlı çizilir. Yüzdesi belirtilmeyen $unmeasuredCount içerik altta eşit, temsili yüksekliktedir; gerçek miktarları tahmin edilmez."
        else ->
            "Yüzdeler ${origin} açıkça bildirilen değerlere göre küçükten büyüğe sıralanır ve katman yükseklikleri bu oranlarla ölçeklenir. Doku ve renkler miktar ölçüsü değildir."
    }
}

private fun DrawScope.drawJarContents(
    layers: List<IngredientJarLayer>,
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
        val fillBottom = height * 0.94f
        val fillHeight = fillBottom - fillTop
        var currentBottom = fillBottom

        layers.forEachIndexed { index, layer ->
            val layerHeight = fillHeight * heightFractions.getOrElse(index) { 0.0 }.toFloat()
            val layerTop = currentBottom - layerHeight
            if (layerHeight > 0.5f) {
                drawIngredientLayer(layer, layerTop, currentBottom)
                drawLine(
                    color = Color.White.copy(alpha = 0.5f),
                    start = Offset(width * 0.14f, layerTop),
                    end = Offset(width * 0.86f, layerTop),
                    strokeWidth = 1.2f
                )
                drawLine(
                    color = Color(0xFF5C4930).copy(alpha = 0.08f),
                    start = Offset(width * 0.14f, currentBottom),
                    end = Offset(width * 0.86f, currentBottom),
                    strokeWidth = 1f
                )
            }
            currentBottom = layerTop
        }
    }
}

private fun DrawScope.drawIngredientLayer(
    layer: IngredientJarLayer,
    top: Float,
    bottom: Float
) {
    val layerHeight = (bottom - top).coerceAtLeast(1f)
    val width = size.width
    val palette = materialPalette(layer.material, layer.ingredient.name)
    val fillBrush = if (layer.material in LIQUID_MATERIALS) {
        Brush.verticalGradient(palette, startY = top, endY = bottom)
    } else {
        Brush.horizontalGradient(palette, startX = 0f, endX = width)
    }
    drawRect(
        brush = fillBrush,
        topLeft = Offset(0f, top),
        size = Size(width, layerHeight)
    )

    if (layer.material in LIQUID_MATERIALS) {
        val meniscus = Path().apply {
            moveTo(0f, top + layerHeight * 0.05f)
            quadraticTo(width * 0.5f, top + layerHeight * 0.17f, width, top + layerHeight * 0.05f)
            lineTo(width, top + layerHeight * 0.16f)
            quadraticTo(width * 0.5f, top + layerHeight * 0.28f, 0f, top + layerHeight * 0.16f)
            close()
        }
        drawPath(meniscus, Color.White.copy(alpha = 0.25f))
        drawOval(
            color = Color.White.copy(alpha = 0.22f),
            topLeft = Offset(width * 0.24f, top + layerHeight * 0.42f),
            size = Size(width * 0.52f, (layerHeight * 0.12f).coerceAtLeast(1f))
        )
        return
    }

    val random = Random(layer.ingredient.name.hashCode())
    val particleCount = (width * layerHeight / 30f).toInt().coerceIn(8, 300)
    repeat(particleCount) {
        val x = random.nextFloat() * width
        val y = top + random.nextFloat() * layerHeight
        val paletteColor = palette[random.nextInt(palette.size)]
        val particleColor = if (layer.material == IngredientMaterial.SALT) {
            if (random.nextBoolean()) Color.White.copy(alpha = 0.96f)
            else Color(0xFFD9DEDA).copy(alpha = 0.94f)
        } else if (random.nextBoolean()) {
            Color.White.copy(alpha = 0.18f)
        } else {
            paletteColor.copy(alpha = 0.42f)
        }
        val radius = when (layer.material) {
            IngredientMaterial.SALT -> 0.9f + random.nextFloat() * 1.7f
            IngredientMaterial.SUGAR, IngredientMaterial.YEAST -> 1.1f + random.nextFloat() * 2.0f
            IngredientMaterial.GRAIN, IngredientMaterial.HERB -> 1.3f + random.nextFloat() * 2.0f
            else -> 0.7f + random.nextFloat() * 1.7f
        }

        when (layer.material) {
            IngredientMaterial.GRAIN, IngredientMaterial.HERB -> {
                val grainWidth = radius * (2.5f + random.nextFloat() * 2f)
                val grainHeight = radius * 0.9f
                rotate(
                    degrees = random.nextFloat() * 180f,
                    pivot = Offset(x, y)
                ) {
                    drawOval(
                        color = particleColor,
                        topLeft = Offset(x - grainWidth / 2f, y - grainHeight / 2f),
                        size = Size(grainWidth, grainHeight)
                    )
                }
            }
            IngredientMaterial.SALT -> {
                val crystal = Path().apply {
                    moveTo(x, y - radius)
                    lineTo(x + radius * 0.78f, y - radius * 0.12f)
                    lineTo(x + radius * 0.48f, y + radius)
                    lineTo(x - radius * 0.76f, y + radius * 0.18f)
                    close()
                }
                drawPath(crystal, particleColor)
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = Offset(x - radius * 0.24f, y - radius * 0.36f),
                    end = Offset(x + radius * 0.22f, y - radius * 0.06f),
                    strokeWidth = 0.5f
                )
            }
            IngredientMaterial.SUGAR, IngredientMaterial.YEAST -> {
                drawRoundRect(
                    color = particleColor,
                    topLeft = Offset(x - radius, y - radius),
                    size = Size(radius * 2f, radius * 1.6f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius * 0.25f)
                )
            }
            else -> drawCircle(color = particleColor, radius = radius, center = Offset(x, y))
        }
    }
}

private val LIQUID_MATERIALS = setOf(
    IngredientMaterial.OIL,
    IngredientMaterial.DAIRY,
    IngredientMaterial.WATER,
    IngredientMaterial.HONEY
)

private fun materialPalette(material: IngredientMaterial, name: String): List<Color> {
    val normalizedName = Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
    return when (material) {
        IngredientMaterial.SUGAR -> listOf(Color(0xFFF5EBD1), Color(0xFFFFFCF3), Color(0xFFE7D8B8))
        IngredientMaterial.OIL -> listOf(Color(0xFFFFD979), Color(0xFFE0A333), Color(0xFFFFE39A))
        IngredientMaterial.SALT -> listOf(Color(0xFFFEFEFC), Color(0xFFE3E6E2), Color(0xFFFFFFFF))
        IngredientMaterial.YEAST -> listOf(Color(0xFFEAD8B3), Color(0xFFC5A36C), Color(0xFFF7EDD5))
        IngredientMaterial.FLOUR -> if (
            listOf("whole grain", "wholegrain", "wholemeal", "tam tahilli", "tam bugday", "kepekli", "cavdar")
                .any { normalizedName.contains(it) }
        ) {
            listOf(Color(0xFFD8C197), Color(0xFF9C754B), Color(0xFFF0DFBF))
        } else {
            listOf(Color(0xFFF0E5CF), Color(0xFFCFB995), Color(0xFFFFF8EA))
        }
        IngredientMaterial.GRAIN -> listOf(Color(0xFFCCA36A), Color(0xFFE5CA91), Color(0xFFAA7D46))
        IngredientMaterial.COCOA -> listOf(Color(0xFF84563A), Color(0xFF5E3B29), Color(0xFF9A6D4B))
        IngredientMaterial.DAIRY -> listOf(Color(0xFFF8F2E2), Color(0xFFE7DDC6), Color(0xFFFFFCF2))
        IngredientMaterial.WATER -> listOf(Color(0xFFCDE7E8), Color(0xFF9ECBD0), Color(0xFFDDF0EF))
        IngredientMaterial.HONEY -> listOf(Color(0xFFF3C357), Color(0xFFD99225), Color(0xFFFFDD78))
        IngredientMaterial.HERB -> listOf(Color(0xFF829451), Color(0xFF61743E), Color(0xFFA3AD68))
        IngredientMaterial.GENERIC -> {
            val hue = (name.hashCode().ushr(1) % 360).toFloat()
            val base = Color.hsv(hue, saturation = 0.28f, value = 0.76f)
            listOf(base.copy(alpha = 0.9f), base.copy(alpha = 0.72f), base.copy(alpha = 0.98f))
        }
    }
}

private fun formatPercent(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}
