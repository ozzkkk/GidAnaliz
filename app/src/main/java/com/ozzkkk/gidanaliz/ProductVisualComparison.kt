package com.ozzkkk.gidanaliz

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.ozzkkk.gidanaliz.ingredients.IngredientPackagePreview
import com.ozzkkk.gidanaliz.ingredients.IngredientTextParser
import com.ozzkkk.gidanaliz.nutrition.NutritionAnalyzer
import com.ozzkkk.gidanaliz.nutrition.NutritionPackagePreview

private const val PRODUCT_IMAGE_ASPECT_RATIO = 346f / 517f
private val ProductVisualCardShape = RoundedCornerShape(16.dp)

/** Renders the nutrition package view, ingredient package view, and source photo in reading order. */
@Composable
fun ProductVisualComparison(
    product: ProductData,
    isUserEntered: Boolean
) {
    val imageUrls = remember(
        product.imageFrontUrl,
        product.imageFrontSmallUrl,
        product.imageUrl,
        product.selectedImages
    ) {
        ProductImageUrl.candidates(product)
    }
    val hasPhoto = imageUrls.isNotEmpty()
    val ingredientsText = product.ingredientsText
    val nutrition = remember(product.nutriments) {
        NutritionAnalyzer.analyze(product.nutriments)
    }
    val ingredientEntries = remember(ingredientsText) { IngredientTextParser.parse(ingredientsText) }
    val hasIngredientPackage = ingredientEntries.isNotEmpty()
    val hasNutritionPackage = nutrition.reportedNutrientCount > 0
    val visualCount = listOf(hasNutritionPackage, hasIngredientPackage, hasPhoto).count { it }
    val productName = product.productName?.takeIf { it.isNotBlank() } ?: "Ürün"

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val rowMinimumWidth = if (visualCount >= 3) 960.dp else 600.dp
        if (visualCount >= 2 && maxWidth >= rowMinimumWidth) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (hasNutritionPackage) {
                    NutritionPackagePreview(
                        analysis = nutrition,
                        isUserEntered = isUserEntered,
                        modifier = Modifier.weight(1f),
                        packageQuantity = product.quantity
                    )
                }
                if (hasIngredientPackage) {
                    IngredientPackagePreview(
                        ingredientsText = ingredientsText,
                        modifier = Modifier.weight(1f),
                        isUserEntered = isUserEntered,
                        packageQuantity = product.quantity,
                        nutritionAnalysis = nutrition,
                        ingredientEstimates = product.ingredients
                    )
                }
                if (hasPhoto) ProductPhotoCard(imageUrls, productName, Modifier.weight(1f))
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (hasNutritionPackage) {
                    NutritionPackagePreview(
                        analysis = nutrition,
                        isUserEntered = isUserEntered,
                        packageQuantity = product.quantity
                    )
                }
                if (hasIngredientPackage) {
                    IngredientPackagePreview(
                        ingredientsText = ingredientsText,
                        isUserEntered = isUserEntered,
                        packageQuantity = product.quantity,
                        nutritionAnalysis = nutrition,
                        ingredientEstimates = product.ingredients
                    )
                }
                if (hasPhoto) ProductPhotoCard(imageUrls, productName)
            }
        }
    }
}

@Composable
private fun ProductPhotoCard(
    imageUrls: List<String>,
    productName: String,
    modifier: Modifier = Modifier
) {
    var imageIndex by remember(imageUrls) { mutableIntStateOf(0) }
    val imageUrl = imageUrls.getOrNull(imageIndex) ?: return
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                ProductVisualCardShape
            )
            .padding(14.dp)
    ) {
        Text(
            "Ürün fotoğrafı",
            color = Color(0xFF237A4B),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "Open Food Facts kaydındaki ambalaj görseli",
            modifier = Modifier.padding(top = 3.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .background(Color.White, RoundedCornerShape(12.dp))
                .aspectRatio(PRODUCT_IMAGE_ASPECT_RATIO),
            contentAlignment = Alignment.Center
        ) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "$productName ambalaj fotoğrafı",
                modifier = Modifier.fillMaxSize().padding(8.dp),
                contentScale = ContentScale.Fit,
                onError = {
                    if (imageIndex < imageUrls.lastIndex) imageIndex += 1
                },
                loading = {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color(0xFF237A4B),
                        strokeWidth = 2.dp
                    )
                },
                error = {
                    if (imageIndex < imageUrls.lastIndex) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color(0xFF237A4B),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            "Ürün fotoğrafı yüklenemedi.",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            )
        }
        Text(
            "Fotoğraf Open Food Facts kaynağından alınır.",
            modifier = Modifier.padding(top = 9.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall
        )
    }
}
