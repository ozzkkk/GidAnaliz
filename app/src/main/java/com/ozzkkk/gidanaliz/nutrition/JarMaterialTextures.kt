package com.ozzkkk.gidanaliz.nutrition

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import com.ozzkkk.gidanaliz.R

internal data class JarMaterialTextures(
    val crystals: ImageBitmap,
    val grain: ImageBitmap,
    val liquid: ImageBitmap,
    val sparkling: ImageBitmap,
    val cola: ImageBitmap
)

@Composable
internal fun rememberJarMaterialTextures(): JarMaterialTextures {
    val applicationContext = LocalContext.current.applicationContext
    return remember(applicationContext) {
        val resources = applicationContext.resources
        JarMaterialTextures(
            crystals = BitmapFactory.decodeResource(resources, R.drawable.nutrition_crystal_texture).asImageBitmap(),
            grain = BitmapFactory.decodeResource(resources, R.drawable.nutrition_grain_texture).asImageBitmap(),
            liquid = BitmapFactory.decodeResource(resources, R.drawable.nutrition_liquid_texture).asImageBitmap(),
            sparkling = BitmapFactory.decodeResource(resources, R.drawable.nutrition_sparkling_texture).asImageBitmap(),
            cola = BitmapFactory.decodeResource(resources, R.drawable.nutrition_cola_texture).asImageBitmap()
        )
    }
}

internal fun DrawScope.drawJarMaterialTexture(
    texture: ImageBitmap,
    top: Float,
    bottom: Float,
    tint: Color,
    isLiquid: Boolean = false
) {
    val layerHeight = (bottom - top).coerceAtLeast(1f)
    val layerSize = Size(size.width, layerHeight)
    drawRect(
        brush = ShaderBrush(ImageShader(texture, TileMode.Repeated, TileMode.Repeated)),
        topLeft = Offset(0f, top),
        size = layerSize,
        alpha = if (isLiquid) 0.76f else 0.84f
    )
    drawRect(
        color = tint.copy(alpha = if (isLiquid) 0.17f else 0.2f),
        topLeft = Offset(0f, top),
        size = layerSize
    )

    if (isLiquid) {
        val meniscus = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, top + layerHeight * 0.025f)
            quadraticTo(size.width * 0.5f, top + layerHeight * 0.14f, size.width, top + layerHeight * 0.025f)
            lineTo(size.width, top + layerHeight * 0.15f)
            quadraticTo(size.width * 0.5f, top + layerHeight * 0.25f, 0f, top + layerHeight * 0.15f)
            close()
        }
        drawPath(meniscus, Color.White.copy(alpha = 0.22f))
        val surfaceLine = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, top + layerHeight * 0.025f)
            quadraticTo(size.width * 0.5f, top + layerHeight * 0.14f, size.width, top + layerHeight * 0.025f)
        }
        drawPath(surfaceLine, Color.White.copy(alpha = 0.58f), style = Stroke(width = 1.2f))
        drawRect(
            brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                colors = listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.2f), Color.White.copy(alpha = 0f)),
                startX = size.width * 0.18f,
                endX = size.width * 0.82f
            ),
            topLeft = Offset(0f, top + layerHeight * 0.36f),
            size = Size(size.width, (layerHeight * 0.12f).coerceAtLeast(1f))
        )
    }
}
