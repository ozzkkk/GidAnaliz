package com.ozzkkk.gidanaliz

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal const val PRODUCT_PACKAGE_ASPECT_RATIO = 346f / 517f
internal const val PRODUCT_PACKAGE_CONTENT_TOP_FRACTION = 69f / 517f
internal const val PRODUCT_PACKAGE_CONTENT_BOTTOM_FRACTION = 444f / 517f
internal const val PRODUCT_PACKAGE_CONTENT_HEIGHT_FRACTION = (444f - 69f) / 517f

internal fun productPackageInteriorPath(width: Float, height: Float): Path {
    val x = width / 346f
    val y = height / 517f
    return Path().apply {
        moveTo(82f * x, 69f * y)
        lineTo(264f * x, 69f * y)
        quadraticTo(270f * x, 69f * y, 270f * x, 77f * y)
        lineTo(270f * x, 431f * y)
        quadraticTo(270f * x, 440f * y, 263f * x, 444f * y)
        lineTo(83f * x, 444f * y)
        quadraticTo(76f * x, 440f * y, 76f * x, 431f * y)
        lineTo(76f * x, 77f * y)
        quadraticTo(76f * x, 69f * y, 82f * x, 69f * y)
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
    val x = size.width / 346f
    val y = size.height / 517f
    val sealBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFFD0D9D1), Color(0xFFF5F8F5), Color(0xFFD3DDD4)),
        startX = 0f,
        endX = size.width
    )
    drawPath(productPackageTopSealPath(size.width, size.height), brush = sealBrush)
    drawPath(productPackageBottomSealPath(size.width, size.height), brush = sealBrush)

    val outer = productPackageOuterPath(size.width, size.height)
    drawPath(
        outer,
        color = Color(0xFF718173).copy(alpha = 0.72f),
        style = Stroke(width = 1.45f * x)
    )
    drawPath(
        productPackageInteriorPath(size.width, size.height),
        color = Color.White.copy(alpha = 0.62f),
        style = Stroke(width = 0.9f * x)
    )

    val seamColor = Color(0xFF718173).copy(alpha = 0.34f)
    val highlight = Color.White.copy(alpha = 0.72f)
    drawLine(seamColor, Offset(73f * x, 69f * y), Offset(273f * x, 69f * y), 0.9f * x)
    drawLine(seamColor, Offset(70f * x, 444f * y), Offset(276f * x, 444f * y), 0.9f * x)
    drawLine(highlight, Offset(77f * x, 78f * y), Offset(77f * x, 430f * y), 1.2f * x)
    drawLine(seamColor, Offset(269f * x, 78f * y), Offset(269f * x, 430f * y), 1.0f * x)

    drawHeatSealRibs(top = true, xScale = x, yScale = y)
    drawHeatSealRibs(top = false, xScale = x, yScale = y)
}

private fun DrawScope.drawHeatSealRibs(top: Boolean, xScale: Float, yScale: Float) {
    val path = Path()
    for (index in 0..48) {
        val x = (76f + index * 4f) * xScale
        val y = (if (top) 41f else 457f) + if (index % 2 == 0) 0f else 2.5f
        if (index == 0) path.moveTo(x, y * yScale) else path.lineTo(x, y * yScale)
    }
    drawPath(
        path,
        color = Color(0xFF708173).copy(alpha = 0.36f),
        style = Stroke(width = 0.7f * xScale)
    )
}

private fun productPackageOuterPath(width: Float, height: Float): Path {
    val x = width / 346f
    val y = height / 517f
    return Path().apply {
        moveTo(80f * x, 34f * y)
        lineTo(266f * x, 34f * y)
        lineTo(279f * x, 44f * y)
        lineTo(273f * x, 52f * y)
        lineTo(283f * x, 63f * y)
        lineTo(276f * x, 72f * y)
        lineTo(276f * x, 432f * y)
        lineTo(283f * x, 445f * y)
        lineTo(274f * x, 456f * y)
        lineTo(280f * x, 475f * y)
        lineTo(66f * x, 475f * y)
        lineTo(72f * x, 456f * y)
        lineTo(63f * x, 445f * y)
        lineTo(70f * x, 432f * y)
        lineTo(70f * x, 72f * y)
        lineTo(63f * x, 63f * y)
        lineTo(73f * x, 52f * y)
        lineTo(67f * x, 44f * y)
        close()
    }
}

private fun productPackageTopSealPath(width: Float, height: Float): Path {
    val x = width / 346f
    val y = height / 517f
    return Path().apply {
        moveTo(80f * x, 37f * y)
        lineTo(266f * x, 37f * y)
        lineTo(275f * x, 44f * y)
        lineTo(269f * x, 52f * y)
        lineTo(278f * x, 63f * y)
        lineTo(273f * x, 68f * y)
        lineTo(73f * x, 68f * y)
        lineTo(68f * x, 63f * y)
        lineTo(77f * x, 52f * y)
        lineTo(71f * x, 44f * y)
        close()
    }
}

private fun productPackageBottomSealPath(width: Float, height: Float): Path {
    val x = width / 346f
    val y = height / 517f
    return Path().apply {
        moveTo(70f * x, 444f * y)
        lineTo(276f * x, 444f * y)
        lineTo(281f * x, 445f * y)
        lineTo(272f * x, 455f * y)
        lineTo(278f * x, 466f * y)
        lineTo(273f * x, 472f * y)
        lineTo(73f * x, 472f * y)
        lineTo(68f * x, 466f * y)
        lineTo(74f * x, 455f * y)
        lineTo(65f * x, 445f * y)
        close()
    }
}
