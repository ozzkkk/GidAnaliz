package com.ozzkkk.gidanaliz

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal const val PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH = 346f
internal const val PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT = 517f
internal const val PRODUCT_GLASS_VESSEL_ASPECT_RATIO =
    PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH / PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT
internal const val PRODUCT_GLASS_VESSEL_CONTENT_LEFT_FRACTION = 64f / PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH
internal const val PRODUCT_GLASS_VESSEL_CONTENT_RIGHT_FRACTION = 282f / PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH
internal const val PRODUCT_GLASS_VESSEL_CONTENT_TOP_FRACTION = 104f / PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT
internal const val PRODUCT_GLASS_VESSEL_CONTENT_BOTTOM_FRACTION = 454f / PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT
internal const val PRODUCT_GLASS_VESSEL_CONTENT_WIDTH_FRACTION =
    (282f - 64f) / PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH
internal const val PRODUCT_GLASS_VESSEL_CONTENT_HEIGHT_FRACTION =
    (454f - 104f) / PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT

internal fun productGlassVesselLayerCenterFractions(
    heightFractions: List<Double>,
    startAtBottom: Boolean
): List<Float> {
    if (heightFractions.isEmpty()) return emptyList()

    var cursor = if (startAtBottom) {
        PRODUCT_GLASS_VESSEL_CONTENT_BOTTOM_FRACTION.toDouble()
    } else {
        PRODUCT_GLASS_VESSEL_CONTENT_TOP_FRACTION.toDouble()
    }
    return heightFractions.map { fraction ->
        val segmentFraction = PRODUCT_GLASS_VESSEL_CONTENT_HEIGHT_FRACTION * fraction
        val center = if (startAtBottom) cursor - segmentFraction / 2.0 else cursor + segmentFraction / 2.0
        cursor += if (startAtBottom) -segmentFraction else segmentFraction
        center.toFloat()
    }
}

internal fun productGlassVesselInteriorPath(width: Float, height: Float): Path {
    val x = width / PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH
    val y = height / PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT
    return Path().apply {
        moveTo(68f * x, 104f * y)
        lineTo(278f * x, 104f * y)
        quadraticTo(282f * x, 104f * y, 282f * x, 110f * y)
        lineTo(282f * x, 444f * y)
        quadraticTo(282f * x, 454f * y, 272f * x, 454f * y)
        lineTo(74f * x, 454f * y)
        quadraticTo(64f * x, 454f * y, 64f * x, 444f * y)
        lineTo(64f * x, 110f * y)
        quadraticTo(64f * x, 104f * y, 68f * x, 104f * y)
        close()
    }
}

internal fun DrawScope.drawProductGlassVesselBase() {
    val glassSurface = Brush.horizontalGradient(
        colors = listOf(
            Color(0x4FAABFC1),
            Color(0x1AFFFFFF),
            Color(0x08FFFFFF),
            Color(0x19FFFFFF),
            Color(0x4A9FB6B8)
        ),
        startX = 0f,
        endX = size.width
    )
    drawPath(productGlassVesselOuterPath(size.width, size.height), brush = glassSurface)
    drawPath(
        productGlassVesselInteriorPath(size.width, size.height),
        color = Color.White.copy(alpha = 0.06f)
    )
}

internal fun DrawScope.drawProductGlassVesselFinish() {
    val xScale = size.width / PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH
    val yScale = size.height / PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT
    val outer = productGlassVesselOuterPath(size.width, size.height)

    drawPath(
        outer,
        color = Color(0xFF839698).copy(alpha = 0.68f),
        style = Stroke(width = 1.65f * xScale)
    )

    val reflections = Path().apply {
        moveTo(54f * xScale, 110f * yScale)
        lineTo(54f * xScale, 445f * yScale)
        moveTo(64f * xScale, 116f * yScale)
        lineTo(64f * xScale, 437f * yScale)
        moveTo(292f * xScale, 110f * yScale)
        lineTo(292f * xScale, 445f * yScale)
        moveTo(281f * xScale, 116f * yScale)
        lineTo(281f * xScale, 437f * yScale)
    }
    drawPath(
        reflections,
        color = Color.White.copy(alpha = 0.74f),
        style = Stroke(width = 2.1f * xScale)
    )

    val baseCurve = Path().apply {
        moveTo(50f * xScale, 449f * yScale)
        quadraticTo(173f * xScale, 467f * yScale, 296f * xScale, 449f * yScale)
    }
    drawPath(
        baseCurve,
        color = Color(0xFF829597).copy(alpha = 0.54f),
        style = Stroke(width = 1.2f * xScale)
    )
    drawPath(
        baseCurve,
        color = Color.White.copy(alpha = 0.78f),
        style = Stroke(width = 0.65f * xScale)
    )

    val rimBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFF8FCFB).copy(alpha = 0.86f),
            Color(0xFFD9E5E4).copy(alpha = 0.72f),
            Color(0xFFFAFDFD).copy(alpha = 0.9f)
        ),
        startY = 76f * yScale,
        endY = 112f * yScale
    )
    drawOval(
        brush = rimBrush,
        topLeft = Offset(43f * xScale, 77f * yScale),
        size = Size(260f * xScale, 35f * yScale)
    )
    drawOval(
        color = Color(0xFF829597).copy(alpha = 0.68f),
        topLeft = Offset(43f * xScale, 77f * yScale),
        size = Size(260f * xScale, 35f * yScale),
        style = Stroke(width = 1.35f * xScale)
    )
    drawOval(
        color = Color.White.copy(alpha = 0.92f),
        topLeft = Offset(55f * xScale, 82f * yScale),
        size = Size(236f * xScale, 22f * yScale),
        style = Stroke(width = 0.9f * xScale)
    )
}

private fun productGlassVesselOuterPath(width: Float, height: Float): Path {
    val x = width / PRODUCT_GLASS_VESSEL_LOGICAL_WIDTH
    val y = height / PRODUCT_GLASS_VESSEL_LOGICAL_HEIGHT
    return Path().apply {
        moveTo(61f * x, 92f * y)
        lineTo(285f * x, 92f * y)
        quadraticTo(299f * x, 92f * y, 299f * x, 107f * y)
        lineTo(299f * x, 450f * y)
        quadraticTo(299f * x, 474f * y, 275f * x, 474f * y)
        lineTo(71f * x, 474f * y)
        quadraticTo(47f * x, 474f * y, 47f * x, 450f * y)
        lineTo(47f * x, 107f * y)
        quadraticTo(47f * x, 92f * y, 61f * x, 92f * y)
        close()
    }
}
