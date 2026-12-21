package com.ozzkkk.gidanaliz

import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class ProductApiResponse(
    val code: String? = null,
    val status: String? = null,
    @SerializedName("product_type") val productType: String? = null,
    val product: ProductData? = null
)

data class ProductData(
    val code: String? = null,
    @SerializedName("product_name") val productName: String? = null,
    val brands: String? = null,
    val quantity: String? = null,
    val categories: String? = null,
    @SerializedName("categories_tags") val categoriesTags: List<String>? = null,
    @SerializedName("product_type") val productType: String? = null,
    @SerializedName("ingredients_text") val ingredientsText: String? = null,
    val allergens: String? = null,
    @SerializedName("image_front_url") val imageFrontUrl: String? = null,
    val nutriments: Map<String, Any?>? = null
)

interface OpenFoodFactsApi {
    @GET("api/v3/product/{barcode}")
    suspend fun getProduct(
        @Path("barcode") barcode: String,
        @Query("product_type") productType: String = "all",
        @Query("fields") fields: String =
            "code,product_name,brands,quantity,categories,categories_tags,product_type,ingredients_text,allergens,image_front_url,nutriments"
    ): ProductApiResponse
}

object ProductApiClient {
    val api: OpenFoodFactsApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://world.openfoodfacts.org/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenFoodFactsApi::class.java)
    }
}

enum class ProductCategory(val displayName: String) {
    FOOD("Gıda"),
    BEAUTY("Kozmetik / kişisel bakım"),
    PET_FOOD("Evcil hayvan ürünü"),
    OTHER("Gıda dışı ürün"),
    UNKNOWN("Ürün türü doğrulanamadı")
}

data class ProductLookupResult(
    val barcode: String,
    val product: ProductData?,
    val category: ProductCategory,
    val source: String,
    val message: String? = null
)

object ProductClassifier {
    fun classify(response: ProductApiResponse): ProductCategory {
        val type = (response.productType ?: response.product?.productType)
            ?.trim()?.lowercase()
        when (type) {
            "food" -> return ProductCategory.FOOD
            "beauty" -> return ProductCategory.BEAUTY
            "petfood", "pet_food" -> return ProductCategory.PET_FOOD
            "product", "non-food", "non_food" -> return ProductCategory.OTHER
        }
        val tags = response.product?.categoriesTags.orEmpty().map { it.lowercase() }
        if (tags.any { it.contains("beauty") || it.contains("cosmetic") || it.contains("skincare") }) return ProductCategory.BEAUTY
        if (tags.any { it.contains("pet-food") || it.contains("petfood") || it.contains("animal-food") }) return ProductCategory.PET_FOOD
        if (tags.any { it == "en:foods" || it == "tr:gıdalar" || it == "tr:gidalar" }) return ProductCategory.FOOD
        return ProductCategory.UNKNOWN
    }
}
