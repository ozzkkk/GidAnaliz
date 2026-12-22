package com.ozzkkk.gidanaliz.nutrition

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ozzkkk.gidanaliz.PRODUCT_GLASS_VESSEL_ASPECT_RATIO
import com.ozzkkk.gidanaliz.PRODUCT_GLASS_VESSEL_CONTENT_BOTTOM_FRACTION
import com.ozzkkk.gidanaliz.PRODUCT_GLASS_VESSEL_CONTENT_HEIGHT_FRACTION
import com.ozzkkk.gidanaliz.PRODUCT_GLASS_VESSEL_CONTENT_TOP_FRACTION
import com.ozzkkk.gidanaliz.drawProductGlassVesselBase
import com.ozzkkk.gidanaliz.productGlassVesselLayerCenterFractions
import com.ozzkkk.gidanaliz.drawProductGlassVesselFinish
import com.ozzkkk.gidanaliz.productGlassVesselInteriorPath
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt

private val NutritionPackageCardShape = RoundedCornerShape(16.dp)

/** Shows reported nutrition values as top-to-bottom layers, from the smallest reference share. */
@Composable
fun NutritionPackagePreview(
    analysis: NutritionAnalysis,
    isUserEntered: Boolean,
    modifier: Modifier = Modifier,
    packageQuantity: String? = null
) {
    val layers = remember(analysis.nutrients) { NutritionLayerLayout.build(analysis.nutrients) }
    if (layers.isEmpty()) return

    val heightFractions = remember(layers) { NutritionLayerLayout.heightFractions(layers) }
    val textures = rememberMaterialTextures()
    val sourceDescription = if (isUserEntered) "girilen" else "kaynakta bildirilen"
    val packageSummary = remember(analysis, packageQuantity) {
        PackageNutritionSummary.build(analysis, packageQuantity)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                NutritionPackageCardShape
            )
            .padding(14.dp)
    ) {
        Text(
            "Besin değerleri",
            color = Color(0xFF237A4B),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "Yetişkin referans payı en düşük olan besin üstte · dikey şeffaf cam kap şeması",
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
                    .aspectRatio(PRODUCT_GLASS_VESSEL_ASPECT_RATIO),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawProductGlassVesselBase()
                    drawNutritionPackageContents(layers, heightFractions, textures)
                }

                val layerCenters = remember(heightFractions) {
                    productGlassVesselLayerCenterFractions(heightFractions, startAtBottom = false)
                }
                layers.forEachIndexed { index, layer ->
                    val fraction = heightFractions.getOrElse(index) { 0.0 }
                    val centerY = layerCenters.getOrElse(index) { 0.5f }
                    val layerHeightDp = maxHeight.value * PRODUCT_GLASS_VESSEL_CONTENT_HEIGHT_FRACTION * fraction.toFloat()
                    val assessment = layer.assessment
                    val amount = assessment.amountPer100 ?: 0.0
                    val basis = assessment.basis?.label.orEmpty()
                    val referencePercent = assessment.referenceIntakePercent
                        ?: layer.referenceIntakePercent.roundToInt()
                    val detail = "${formatAmount(amount)} ${assessment.id.unit} / $basis · ~%$referencePercent RI"
                    val compact = layerHeightDp < 38f
                    val labelFontSize = if (compact) {
                        (layerHeightDp * 0.24f).coerceIn(7f, 9f).sp
                    } else {
                        (layerHeightDp * 0.22f).coerceIn(9f, 12f).sp
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = maxHeight * (centerY - 0.5f))
                            .widthIn(max = maxWidth * 0.62f)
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

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawProductGlassVesselFinish()
                }
            }
        }

        Text(
            "$sourceDescription besin değerleri gösterilir. Farklı birimler yetişkin referans alım yüzdesine göre karşılaştırılır; katman yükseklikleri okunabilirlik için temsili ve alt sınırlandırılmıştır, renkler ve dokular da temsildir. Katmanlar gerçek besin miktarını, ürün bileşimini veya malzeme yoğunluğunu göstermez. Dikey, düz şeffaf cam kap çizimi şematiktir. Bildirilmeyen değerler gösterilmez.",
            modifier = Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        packageSummary?.let { summary ->
            Text(
                summary,
                modifier = Modifier.padding(top = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private fun DrawScope.drawNutritionPackageContents(
    layers: List<NutritionLayer>,
    heightFractions: List<Double>,
    textures: MaterialTextures
) {
    val width = size.width
    val height = size.height
    val interior = productGlassVesselInteriorPath(width, height)

    clipPath(interior) {
        drawRect(
            color = Color(0xFFF7F5EF).copy(alpha = 0.38f),
            topLeft = Offset(0f, height * PRODUCT_GLASS_VESSEL_CONTENT_TOP_FRACTION),
            size = Size(width, height * PRODUCT_GLASS_VESSEL_CONTENT_HEIGHT_FRACTION)
        )

        val fillTop = height * PRODUCT_GLASS_VESSEL_CONTENT_TOP_FRACTION
        val fillBottom = height * PRODUCT_GLASS_VESSEL_CONTENT_BOTTOM_FRACTION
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
            val texture = when (layer.assessment.id) {
                NutrientId.ENERGY -> textures.sparkling
                NutrientId.FAT -> textures.liquid
                NutrientId.SATURATED_FAT, NutrientId.CARBOHYDRATES -> textures.cola
                NutrientId.SUGARS, NutrientId.SALT -> textures.crystals
                NutrientId.PROTEIN -> textures.grain
            }
            val liquidAppearance = when (layer.assessment.id) {
                NutrientId.ENERGY,
                NutrientId.FAT,
                NutrientId.SATURATED_FAT,
                NutrientId.CARBOHYDRATES -> true
                NutrientId.SUGARS,
                NutrientId.PROTEIN,
                NutrientId.SALT -> false
            }
            drawMaterialTexture(
                texture = texture,
                top = currentTop,
                bottom = layerBottom,
                tint = palette[1],
                isLiquid = liquidAppearance
            )
            if (!liquidAppearance) {
                drawLine(
                    color = Color.White.copy(alpha = 0.62f),
                    start = Offset(width * 0.14f, currentTop),
                    end = Offset(width * 0.86f, currentTop),
                    strokeWidth = 1.2f
                )
            }
            currentTop = layerBottom
        }
    }
}

private fun nutritionPalette(id: NutrientId): List<Color> = when (id) {
    NutrientId.ENERGY -> listOf(Color(0xFFD8E7ED), Color(0xFFB7D0DB), Color(0xFFEAF2F3))
    NutrientId.FAT -> listOf(Color(0xFFF2D77B), Color(0xFFD8A637), Color(0xFFFFEB9C))
    NutrientId.SATURATED_FAT -> listOf(Color(0xFF9A5737), Color(0xFF66321E), Color(0xFFB9784E))
    NutrientId.CARBOHYDRATES -> listOf(Color(0xFF8A4A28), Color(0xFF502818), Color(0xFFA9673B))
    NutrientId.SUGARS -> listOf(Color(0xFFF5F0E5), Color(0xFFE1D6C1), Color(0xFFFFFCF5))
    NutrientId.PROTEIN -> listOf(Color(0xFFE9DEC9), Color(0xFFD3C3A6), Color(0xFFF6EEDC))
    NutrientId.SALT -> listOf(Color(0xFFE3E6E0), Color(0xFFBDC5BD), Color(0xFFF8FAF5))
}

private fun formatAmount(value: Double): String {
    val symbols = DecimalFormatSymbols.getInstance(Locale("tr", "TR"))
    return DecimalFormat("0.##", symbols).format(value)
}
