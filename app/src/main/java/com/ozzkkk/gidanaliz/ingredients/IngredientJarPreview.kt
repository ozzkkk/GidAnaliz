package com.ozzkkk.gidanaliz.ingredients

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ozzkkk.gidanaliz.R
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.random.Random

private const val JAR_IMAGE_ASPECT_RATIO = 346f / 517f
private val JarCardShape = RoundedCornerShape(16.dp)

/**
 * Real-glass jar with ingredient-specific textures. Declared percentages are sorted and sized
 * proportionally; ingredients without a declared percentage are visibly marked as illustrative.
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
            if (isUserEntered) {
                "Kullanıcı girişine göre görsel içerik katmanları"
            } else {
                "Ürün içeriğinin görsel katmanları"
            },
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
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .aspectRatio(JAR_IMAGE_ASPECT_RATIO)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawJarContents(layers, heightFractions)
                }
                Image(
                    painter = jarPainter,
                    contentDescription = "İçindekileri gösteren şeffaf cam kavanoz",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
            }
        }

        Text(
            "Yüzdesi bilinen katmanlar tabandan yukarı düşükten yükseğe sıralanır; sıra numarası kullanılmaz.",
            modifier = Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )

        Column(modifier = Modifier.padding(top = 8.dp)) {
            layers.forEach { layer ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Canvas(modifier = Modifier.size(width = 24.dp, height = 14.dp)) {
                        drawMaterialSwatch(layer.material, layer.ingredient.name)
                    }
                    Text(
                        text = layer.ingredient.name,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp, end = 8.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        layer.ingredient.declaredPercent?.let { "%${formatPercent(it)}" }
                            ?: "Oran belirtilmedi",
                        color = if (layer.hasDeclaredPercent) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            explanationText(
                isUserEntered = isUserEntered,
                measuredCount = measuredCount,
                unmeasuredCount = unmeasuredCount,
                layers = layers
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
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
    val particleCount = (width * layerHeight / 34f).toInt().coerceIn(8, 260)
    repeat(particleCount) {
        val x = random.nextFloat() * width
        val y = top + random.nextFloat() * layerHeight
        val paletteColor = palette[random.nextInt(palette.size)]
        val lightOrDark = if (random.nextBoolean()) 0.18f else 0.1f
        val particleColor = if (random.nextBoolean()) {
            Color.White.copy(alpha = lightOrDark)
        } else {
            paletteColor.copy(alpha = 0.42f)
        }
        val radius = when (layer.material) {
            IngredientMaterial.SUGAR, IngredientMaterial.SALT -> 1.1f + random.nextFloat() * 2.4f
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
            IngredientMaterial.SUGAR, IngredientMaterial.SALT -> {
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

private fun DrawScope.drawMaterialSwatch(material: IngredientMaterial, name: String) {
    val colors = materialPalette(material, name)
    drawRoundRect(
        brush = Brush.horizontalGradient(colors),
        size = size,
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.35f)
    )
    if (material in LIQUID_MATERIALS) {
        drawLine(
            color = Color.White.copy(alpha = 0.75f),
            start = Offset(size.width * 0.18f, size.height * 0.38f),
            end = Offset(size.width * 0.82f, size.height * 0.38f),
            strokeWidth = 1.2f
        )
    } else {
        drawCircle(
            color = Color.White.copy(alpha = 0.62f),
            radius = size.height * 0.13f,
            center = Offset(size.width * 0.28f, size.height * 0.35f)
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.16f),
            radius = size.height * 0.1f,
            center = Offset(size.width * 0.68f, size.height * 0.68f)
        )
    }
}

private val LIQUID_MATERIALS = setOf(
    IngredientMaterial.OIL,
    IngredientMaterial.DAIRY,
    IngredientMaterial.WATER,
    IngredientMaterial.HONEY
)

private fun materialPalette(material: IngredientMaterial, name: String): List<Color> = when (material) {
    IngredientMaterial.SUGAR -> listOf(Color(0xFFF5EBD1), Color(0xFFFFFCF3), Color(0xFFE7D8B8))
    IngredientMaterial.OIL -> listOf(Color(0xFFFFD979), Color(0xFFE0A333), Color(0xFFFFE39A))
    IngredientMaterial.SALT -> listOf(Color(0xFFFAFBF8), Color(0xFFE4E8E2), Color(0xFFFFFFFF))
    IngredientMaterial.FLOUR -> listOf(Color(0xFFE8D9B9), Color(0xFFF5EAD2), Color(0xFFD7C4A2))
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

private fun formatPercent(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}
