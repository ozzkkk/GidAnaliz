package com.ozzkkk.gidanaliz

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal const val PRODUCT_PACKAGE_LOGICAL_WIDTH = 520f
internal const val PRODUCT_PACKAGE_LOGICAL_HEIGHT = 320f
internal const val PRODUCT_PACKAGE_ASPECT_RATIO = PRODUCT_PACKAGE_LOGICAL_WIDTH / PRODUCT_PACKAGE_LOGICAL_HEIGHT
internal const val PRODUCT_PACKAGE_CONTENT_LEFT_FRACTION = 70f / PRODUCT_PACKAGE_LOGICAL_WIDTH
internal const val PRODUCT_PACKAGE_CONTENT_RIGHT_FRACTION = 450f / PRODUCT_PACKAGE_LOGICAL_WIDTH
internal const val PRODUCT_PACKAGE_CONTENT_TOP_FRACTION = 88f / PRODUCT_PACKAGE_LOGICAL_HEIGHT
internal const val PRODUCT_PACKAGE_CONTENT_BOTTOM_FRACTION = 232f / PRODUCT_PACKAGE_LOGICAL_HEIGHT
internal const val PRODUCT_PACKAGE_CONTENT_WIDTH_FRACTION = (450f - 70f) / PRODUCT_PACKAGE_LOGICAL_WIDTH
internal const val PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION = (232f - 88f) / PRODUCT_PACKAGE_LOGICAL_HEIGHT

internal fun productPackageLayerCenterFractions(
    heightFractions: List<Double>,
    startAtBottom: Boolean
): List<Float> {
    if (heightFractions.isEmpty()) return emptyList()

    var cursor = if (startAtBottom) {
        PRODUCT_PACKAGE_CONTENT_BOTTOM_FRACTION.toDouble()
    } else {
        PRODUCT_PACKAGE_CONTENT_TOP_FRACTION.toDouble()
    }
    return heightFractions.map { fraction ->
        val segmentFraction = PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION * fraction
        val center = if (startAtBottom) cursor - segmentFraction / 2.0 else cursor + segmentFraction / 2.0
        cursor += if (startAtBottom) -segmentFraction else segmentFraction
        center.toFloat()
    }
}

internal fun productPackageInteriorPath(width: Float, height: Float): Path {
    val x = width / PRODUCT_PACKAGE_LOGICAL_WIDTH
    val y = height / PRODUCT_PACKAGE_LOGICAL_HEIGHT
    return Path().apply {
        moveTo(82f * x, 88f * y)
        lineTo(438f * x, 88f * y)
        quadraticTo(450f * x, 88f * y, 450f * x, 100f * y)
        lineTo(450f * x, 220f * y)
        quadraticTo(450f * x, 232f * y, 438f * x, 232f * y)
        lineTo(82f * x, 232f * y)
        quadraticTo(70f * x, 232f * y, 70f * x, 220f * y)
        lineTo(70f * x, 100f * y)
        quadraticTo(70f * x, 88f * y, 82f * x, 88f * y)
        close()
    }
}

internal fun DrawScope.drawProductPackageBase() {
    val packageSurface = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFC7D1C8),
            Color(0xFFF0F4F0),
            Color(0xFFFCFDFC),
            Color(0xFFE7EEE7),
            Color(0xFFC4CFC5)
        ),
        startX = 0f,
        endX = size.width
    )
    drawPath(productPackageOuterPath(size.width, size.height), brush = packageSurface)
}

internal fun DrawScope.drawProductPackageFinish() {
    val xScale = size.width / PRODUCT_PACKAGE_LOGICAL_WIDTH
    val yScale = size.height / PRODUCT_PACKAGE_LOGICAL_HEIGHT
    val sealBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFFD0D9D1), Color(0xFFF5F8F5), Color(0xFFD3DDD4)),
        startX = 0f,
        endX = size.width
    )

    drawPath(productPackageLeftSealPath(size.width, size.height), brush = sealBrush)
    drawPath(productPackageRightSealPath(size.width, size.height), brush = sealBrush)
    drawCrimpRibs(left = true, xScale = xScale, yScale = yScale)
    drawCrimpRibs(left = false, xScale = xScale, yScale = yScale)

    val outer = productPackageOuterPath(size.width, size.height)
    drawPath(
        outer,
        color = Color(0xFF718173).copy(alpha = 0.76f),
        style = Stroke(width = 1.55f * xScale)
    )
    drawPath(
        productPackageInteriorPath(size.width, size.height),
        color = Color.White.copy(alpha = 0.72f),
        style = Stroke(width = 1.0f * xScale)
    )

    val seam = Path().apply {
        moveTo(66f * xScale, 73f * yScale)
        quadraticTo(91f * xScale, 73f * yScale, 111f * xScale, 91f * yScale)
        quadraticTo(124f * xScale, 103f * yScale, 143f * xScale, 103f * yScale)
        lineTo(377f * xScale, 103f * yScale)
        quadraticTo(396f * xScale, 103f * yScale, 409f * xScale, 91f * yScale)
        quadraticTo(429f * xScale, 73f * yScale, 454f * xScale, 73f * yScale)
        moveTo(66f * xScale, 247f * yScale)
        quadraticTo(91f * xScale, 247f * yScale, 111f * xScale, 229f * yScale)
        quadraticTo(124f * xScale, 217f * yScale, 143f * xScale, 217f * yScale)
        lineTo(377f * xScale, 217f * yScale)
        quadraticTo(396f * xScale, 217f * yScale, 409f * xScale, 229f * yScale)
        quadraticTo(429f * xScale, 247f * yScale, 454f * xScale, 247f * yScale)
    }
    drawPath(
        seam,
        color = Color(0xFF718173).copy(alpha = 0.34f),
        style = Stroke(width = 0.95f * xScale)
    )
}

private fun DrawScope.drawCrimpRibs(left: Boolean, xScale: Float, yScale: Float) {
    val path = Path()
    for (index in 0..27) {
        val y = (52f + index * 8f) * yScale
        val outerX = when {
            left && index % 2 == 0 -> 17f
            left -> 23f
            index % 2 == 0 -> 503f
            else -> 497f
        } * xScale
        val innerX = (if (left) 66f else 454f) * xScale
        path.moveTo(outerX, y)
        path.lineTo(innerX, y + 3f * yScale)
    }
    drawPath(
        path,
        color = Color(0xFF708173).copy(alpha = 0.31f),
        style = Stroke(width = 0.65f * xScale)
    )
}

private fun productPackageOuterPath(width: Float, height: Float): Path {
    val x = width / PRODUCT_PACKAGE_LOGICAL_WIDTH
    val y = height / PRODUCT_PACKAGE_LOGICAL_HEIGHT
    return Path().apply {
        moveTo(18f * x, 48f * y)
        lineTo(49f * x, 48f * y)
        quadraticTo(68f * x, 48f * y, 86f * x, 66f * y)
        quadraticTo(106f * x, 86f * y, 134f * x, 86f * y)
        lineTo(386f * x, 86f * y)
        quadraticTo(414f * x, 86f * y, 434f * x, 66f * y)
        quadraticTo(452f * x, 48f * y, 471f * x, 48f * y)
        lineTo(502f * x, 48f * y)
        for (index in 0..27) {
            val yPosition = (56f + index * 8f) * y
            val xPosition = (if (index % 2 == 0) 506f else 498f) * x
            lineTo(xPosition, yPosition)
        }
        lineTo(471f * x, 272f * y)
        quadraticTo(452f * x, 272f * y, 434f * x, 254f * y)
        quadraticTo(414f * x, 234f * y, 386f * x, 234f * y)
        lineTo(134f * x, 234f * y)
        quadraticTo(106f * x, 234f * y, 86f * x, 254f * y)
        quadraticTo(68f * x, 272f * y, 49f * x, 272f * y)
        lineTo(18f * x, 272f * y)
        for (index in 0..27) {
            val yPosition = (272f - index * 8f) * y
            val xPosition = (if (index % 2 == 0) 14f else 22f) * x
            lineTo(xPosition, yPosition)
        }
        close()
    }
}

private fun productPackageLeftSealPath(width: Float, height: Float): Path {
    val x = width / PRODUCT_PACKAGE_LOGICAL_WIDTH
    val y = height / PRODUCT_PACKAGE_LOGICAL_HEIGHT
    return Path().apply {
        moveTo(18f * x, 48f * y)
        lineTo(66f * x, 48f * y)
        lineTo(70f * x, 58f * y)
        lineTo(64f * x, 66f * y)
        lineTo(70f * x, 74f * y)
        lineTo(64f * x, 82f * y)
        lineTo(70f * x, 90f * y)
        lineTo(70f * x, 230f * y)
        lineTo(64f * x, 238f * y)
        lineTo(70f * x, 246f * y)
        lineTo(64f * x, 254f * y)
        lineTo(70f * x, 262f * y)
        lineTo(66f * x, 272f * y)
        lineTo(18f * x, 272f * y)
        for (index in 0..27) {
            val yPosition = (272f - index * 8f) * y
            val xPosition = (if (index % 2 == 0) 14f else 22f) * x
            lineTo(xPosition, yPosition)
        }
        close()
    }
}

private fun productPackageRightSealPath(width: Float, height: Float): Path {
    val x = width / PRODUCT_PACKAGE_LOGICAL_WIDTH
    val y = height / PRODUCT_PACKAGE_LOGICAL_HEIGHT
    return Path().apply {
        moveTo(454f * x, 48f * y)
        lineTo(502f * x, 48f * y)
        for (index in 0..27) {
            val yPosition = (56f + index * 8f) * y
            val xPosition = (if (index % 2 == 0) 506f else 498f) * x
            lineTo(xPosition, yPosition)
        }
        lineTo(502f * x, 272f * y)
        lineTo(454f * x, 272f * y)
        lineTo(450f * x, 262f * y)
        lineTo(456f * x, 254f * y)
        lineTo(450f * x, 246f * y)
        lineTo(456f * x, 238f * y)
        lineTo(450f * x, 230f * y)
        lineTo(450f * x, 90f * y)
        lineTo(456f * x, 82f * y)
        lineTo(450f * x, 74f * y)
        lineTo(456f * x, 66f * y)
        lineTo(450f * x, 58f * y)
        close()
    }
}
