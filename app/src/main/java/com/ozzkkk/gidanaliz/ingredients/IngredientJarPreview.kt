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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ozzkkk.gidanaliz.ProductIngredientData
import com.ozzkkk.gidanaliz.R
import com.ozzkkk.gidanaliz.nutrition.JarMaterialTextures
import com.ozzkkk.gidanaliz.nutrition.NutritionAnalysis
import com.ozzkkk.gidanaliz.nutrition.PackageNutritionSummary
import com.ozzkkk.gidanaliz.nutrition.PackageQuantityParser
import com.ozzkkk.gidanaliz.nutrition.drawJarMaterialTexture
import com.ozzkkk.gidanaliz.nutrition.rememberJarMaterialTextures
import java.text.DecimalFormat
import java.text.Normalizer
import java.text.DecimalFormatSymbols
import java.util.Locale

private const val JAR_IMAGE_ASPECT_RATIO = 346f / 517f
private val JarCardShape = RoundedCornerShape(16.dp)

/**
 * Real-glass jar with ingredient-specific textures and in-layer labels. Label-declared percentages
 * take priority; Open Food Facts estimates are marked approximate, while missing amounts stay unassigned.
 */
@Composable
fun IngredientJarPreview(
    ingredientsText: String?,
    modifier: Modifier = Modifier,
    isUserEntered: Boolean = false,
    packageQuantity: String? = null,
    nutritionAnalysis: NutritionAnalysis? = null,
    ingredientEstimates: List<ProductIngredientData>? = null
) {
    val ingredients = remember(ingredientsText, ingredientEstimates) {
        IngredientEstimateMapper.attachOpenFoodFactsEstimates(
            IngredientTextParser.parse(ingredientsText),
            ingredientEstimates
        )
    }
    if (ingredients.isEmpty()) return

    val compositionPlan = remember(ingredients) { IngredientCompositionLayout.build(ingredients) }
    val layers = compositionPlan.layers
    val heightFractions = remember(compositionPlan) { layers.map { it.shareFraction } }
    val textures = rememberJarMaterialTextures()
    val jarPainter = painterResource(R.drawable.ingredient_jar_overlay)
    val ingredientPackageSummary = remember(ingredients, packageQuantity, compositionPlan) {
        ingredientPackageSummary(ingredients, packageQuantity, compositionPlan)
    }
    val nutrientPackageSummary = remember(nutritionAnalysis, packageQuantity) {
        nutritionAnalysis?.let { PackageNutritionSummary.buildIngredientRelated(it, packageQuantity) }.orEmpty()
    }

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
            if (compositionPlan.hasEstimatedPercentages) {
                "Ambalaj beyanları ve Open Food Facts tahminleri."
            } else {
                "Ambalajda yüzdesi bildirilen içerikler ve belirtilmeyen kalan pay."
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
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .aspectRatio(JAR_IMAGE_ASPECT_RATIO),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawJarContents(layers, heightFractions, textures)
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
                    val rawLabel = if (layer.isRemainder && layer.groupedIngredientNames.isNotEmpty()) {
                        "${layer.label}: ${layer.groupedIngredientNames.joinToString(", ")}"
                    } else {
                        layer.label
                    }
                    val label = formatIngredientLabel(rawLabel)
                    val percentText = when {
                        layer.isRemainder -> "Kalan ≈ %${formatPercent(layer.remainderPercent ?: fraction * 100.0)}"
                        layer.declaredPercent != null -> "%${formatPercent(layer.declaredPercent)}"
                        layer.estimatedPercent != null -> "≈ %${formatPercent(layer.estimatedPercent)}"
                        else -> null
                    }
                    val inlinePercent = if (compact && percentText != null) " · $percentText" else ""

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
                        if (!compact) percentText?.let { percent ->
                            Text(
                                text = percent,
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
                plan = compositionPlan
            ),
            modifier = Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        ingredientPackageSummary?.let { summary ->
            Text(
                summary,
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (nutrientPackageSummary.isNotBlank()) {
            Text(
                nutrientPackageSummary,
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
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
    plan: IngredientCompositionPlan
): String {
    val origin = if (isUserEntered) "Girilen" else "Kaynakta"
    if (!plan.hasDeclaredPercentages && !plan.hasEstimatedPercentages) {
        return "$origin içindekiler bilgisinde açık etiket yüzdesi veya Open Food Facts tahmini yok. Katmanlar eşit ve temsili gösterilir; gerçek oranı göstermez."
    }

    if (plan.percentagesInconsistent) {
        val sources = if (plan.hasEstimatedPercentages) {
            "Ambalaj beyanları ve Open Food Facts tahminleri"
        } else {
            "Ambalajda beyan edilen yüzdeler"
        }
        val estimateCaveat = if (plan.hasEstimatedPercentages) {
            " Tahminler üretici reçetesi değildir; GıdAnaliz besin tablosundan tekil içerik miktarı çıkarmaz. Kavanoz şematiktir ve malzemelerin gerçek yoğunluğunu göstermez."
        } else {
            ""
        }
        return "$sources toplamı %${formatPercent(plan.quantifiedPercentTotal)} ile tutarlı değil. Katman yükseklikleri yalnızca görsel karşılaştırma için normalize edildi.$estimateCaveat"
    }

    if (plan.hasEstimatedPercentages) {
        val disclaimer = "Open Food Facts yüzdeleri tahmindir; üretici tarafından doğrulanmış reçete miktarı değildir. Ambalajda açıkça belirtilen yüzdeler önceliklidir; GıdAnaliz besin tablosundan tekil içerik miktarı çıkarmaz. Kavanoz şematiktir ve malzemelerin gerçek yoğunluğunu göstermez."
        return when {
            plan.unmeasuredIngredientNames.isNotEmpty() -> {
                val names = plan.unmeasuredIngredientNames.joinToString(", ")
                "$disclaimer Yüzdesi belirtilmeyen içerikler ($names), kalan yaklaşık %${formatPercent((100.0 - plan.quantifiedPercentTotal).coerceAtLeast(0.0))} payda birlikte gösterilir; bu pay katkı maddesi anlamına gelmez."
            }
            plan.quantifiedPercentTotal < 100.0 ->
                "$disclaimer Tahmin edilen ve beyan edilen yüzdeler toplamı yaklaşık %${formatPercent(plan.quantifiedPercentTotal)}; kalan pay Open Food Facts verisinde tahmin edilmemiştir."
            else ->
                "$disclaimer Kavanoz katmanları mevcut yüzdeleri görselleştirir; yoğunluk veya üretim reçetesini göstermez."
        }
    }

    return when {
        plan.unmeasuredIngredientNames.isNotEmpty() -> {
            val names = plan.unmeasuredIngredientNames.joinToString(", ")
            "Ambalajda açıkça belirtilen yüzdeler korunur. Yüzdesi belirtilmeyen içerikler ($names), kalan payda birlikte gösterilir; bu pay katkı maddesi anlamına gelmez."
        }
        plan.declaredPercentTotal < 100.0 ->
            "Ambalajda açıkça verilen yüzdeler toplamı %${formatPercent(plan.declaredPercentTotal)}. Kalan yaklaşık %${formatPercent(100.0 - plan.declaredPercentTotal)} “bildirilmeyen kısım”dır; ana içerik veya katkı maddesi olduğu varsayılmaz."
        else ->
            "Ambalajda açıkça beyan edilen içerik yüzdeleri gösterilir; yüzdesi olmayan miktarlar uydurulmaz."
    }
}

private fun ingredientPackageSummary(
    ingredients: List<IngredientEntry>,
    packageQuantity: String?,
    plan: IngredientCompositionPlan
): String? {
    val declared = ingredients.filter { it.declaredPercent != null }
    if (declared.isEmpty()) return null
    val quantity = PackageQuantityParser.parse(packageQuantity)
        ?: return "İçerik yüzdeleri tam paket miktarına çevrilmedi; net gramaj açık biçimde okunamadı."
    if (quantity.unit != "g") {
        return "İçerik yüzdeleri paketteki kütleye çevrilmedi; net miktar hacim olarak verilmiş ve yoğunluk bilgisi yok."
    }
    if (plan.declaredPercentTotal > 100.0) {
        return "Ambalajda beyan edilen yüzdeler toplamı %100’ü aşıyor; tam paket gramajları hesaplanmadı."
    }
    val amounts = buildList {
        declared.forEach { ingredient ->
            val amount = quantity.amount * (ingredient.declaredPercent ?: 0.0) / 100.0
            add("${formatIngredientLabel(ingredient.name)} ≈ ${formatAmount(amount)} g")
        }
        if (!plan.hasEstimatedPercentages) {
            plan.layers.firstOrNull { it.isRemainder }?.let { remainder ->
                val remainderLabel = if (remainder.groupedIngredientNames.isNotEmpty()) {
                    "Yüzdesi belirtilmeyen içerikler (${remainder.groupedIngredientNames.joinToString(", ")})"
                } else {
                    "Bildirilmeyen kısım"
                }
                val amount = quantity.amount * remainder.shareFraction
                add("$remainderLabel ≈ ${formatAmount(amount)} g")
            }
        }
    }
    val caveat = if (plan.hasEstimatedPercentages) {
        " Open Food Facts tahminleri bu paket gramı hesabına dahil edilmedi."
    } else {
        " Kalan miktar katkı maddesi varsayılmaz."
    }
    return "Ambalajda açıkça beyan edilen yüzdelere göre tam ${formatAmount(quantity.amount)} g pakette: ${amounts.joinToString("; ")}.$caveat"
}

private fun DrawScope.drawJarContents(
    layers: List<IngredientCompositionLayer>,
    heightFractions: List<Double>,
    textures: JarMaterialTextures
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
                drawIngredientLayer(layer, layerTop, currentBottom, textures)
                if (layer.material !in LIQUID_MATERIALS && layer.material != IngredientMaterial.COCOA) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.5f),
                        start = Offset(width * 0.14f, layerTop),
                        end = Offset(width * 0.86f, layerTop),
                        strokeWidth = 1.2f
                    )
                }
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
    layer: IngredientCompositionLayer,
    top: Float,
    bottom: Float,
    textures: JarMaterialTextures
) {
    val layerHeight = (bottom - top).coerceAtLeast(1f)
    val width = size.width
    val palette = materialPalette(layer.material, layer.label)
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

    val isLiquid = layer.material in LIQUID_MATERIALS
    val texture = when {
        layer.material == IngredientMaterial.WATER -> textures.sparkling
        layer.material == IngredientMaterial.COCOA -> textures.cola
        isLiquid -> textures.liquid
        layer.material == IngredientMaterial.SALT || layer.material == IngredientMaterial.SUGAR -> textures.crystals
        else -> textures.grain
    }
    drawJarMaterialTexture(
        texture = texture,
        top = top,
        bottom = bottom,
        tint = palette[1],
        isLiquid = isLiquid || layer.material == IngredientMaterial.COCOA
    )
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
        IngredientMaterial.WATER -> listOf(Color(0xFFE1F1F4), Color(0xFFC6E0E8), Color(0xFFF4FBFC))
        IngredientMaterial.HONEY -> listOf(Color(0xFFF3C357), Color(0xFFD99225), Color(0xFFFFDD78))
        IngredientMaterial.HERB -> listOf(Color(0xFF829451), Color(0xFF61743E), Color(0xFFA3AD68))
        IngredientMaterial.GENERIC -> {
            val hue = (name.hashCode().ushr(1) % 360).toFloat()
            val base = Color.hsv(hue, saturation = 0.28f, value = 0.76f)
            listOf(base.copy(alpha = 0.9f), base.copy(alpha = 0.72f), base.copy(alpha = 0.98f))
        }
    }
}

private fun formatAmount(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}

private fun formatPercent(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}
