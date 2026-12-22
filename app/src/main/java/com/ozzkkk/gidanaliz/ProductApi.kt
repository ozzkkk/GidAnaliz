package com.ozzkkk.gidanaliz

import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.lang.reflect.Type
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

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
    @SerializedName("image_front_small_url") val imageFrontSmallUrl: String? = null,
    @SerializedName("image_url") val imageUrl: String? = null,
    @SerializedName("selected_images") val selectedImages: Map<String, Map<String, Map<String, String>>>? = null,
    val nutriments: Map<String, Any?>? = null,
    val ingredients: List<ProductIngredientData>? = null
)

/** Top-level Open Food Facts ingredient data; percentEstimate is not necessarily a label declaration. */
data class ProductIngredientData(
    val text: String? = null,
    @SerializedName("percent_estimate") val percentEstimate: Double? = null
)

object ProductImageUrl {
    private val allowedHosts = setOf("images.openfoodfacts.org", "static.openfoodfacts.org")

    fun safe(value: String?): String? {
        val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)
            || allowedHosts.none { it.equals(host, ignoreCase = true) }
            || uri.rawUserInfo != null
            || uri.port != -1
        ) return null
        return uri.toASCIIString()
    }

    fun candidates(product: ProductData): List<String> {
        val candidates = mutableListOf<String?>()
        val front = product.selectedImages?.get("front").orEmpty()
        candidates += product.imageFrontUrl

        fun appendLocalized(size: String) {
            front[size].orEmpty().entries
                .sortedWith(compareBy({ languagePriority(it.key) }, { it.key }))
                .forEach { candidates += it.value }
        }

        listOf("display", "large", "400", "small", "thumb").forEach { appendLocalized(it) }
        candidates += product.imageFrontSmallUrl
        candidates += product.imageUrl
        return candidates.mapNotNull(::safe).distinct()
    }

    fun from(product: ProductData): String? = candidates(product).firstOrNull()

    private fun languagePriority(language: String): Int = when (language.lowercase(Locale.ROOT)) {
        "en" -> 0
        "tr" -> 1
        else -> 2
    }
}

interface OpenFoodFactsApi {
    @GET("api/v3/product/{barcode}")
    suspend fun getProduct(
        @Path("barcode") barcode: String,
        @Query("product_type") productType: String = "all",
        @Query("fields") fields: String =
            "code,product_name,brands,quantity,categories,categories_tags,product_type,ingredients_text,ingredients,allergens,image_front_url,image_front_small_url,image_url,selected_images,nutriments"
    ): ProductApiResponse
}

/**
 * Open Food Facts API v3, uygulamanın kendini tanıtan bir User-Agent bekler.
 * Bu olmadan gelen istekler bot sanılıp engellenebilir.
 * Biçim: AppName/Version (platform).
 */
private class UserAgentInterceptor : okhttp3.Interceptor {
    override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val request = chain.request().newBuilder()
            .header("User-Agent", "GidAnaliz/0.6.2 (Android)")
            .build()
        return chain.proceed(request)
    }
}

/**
 * v3 yanıtında status/code alanları sürüme göre metin veya sayı olabilir.
 * Gson sayı beklerken metin (veya tersi) görürse ayrıştırma hatası verir;
 * bu deserializer her iki biçimi de metne çevirir.
 */
private class FlexibleStringDeserializer : JsonDeserializer<String> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): String? {
        if (json == null || json.isJsonNull) return null
        return when {
            json.isJsonPrimitive -> json.asString
            else -> json.toString()
        }
    }
}

object ProductApiClient {
    val api: OpenFoodFactsApi by lazy {
        val gson = GsonBuilder()
            .registerTypeAdapter(String::class.java, FlexibleStringDeserializer())
            .create()
        val client = OkHttpClient.Builder()
            .addInterceptor(UserAgentInterceptor())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl("https://world.openfoodfacts.org/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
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

enum class ProductLookupStatus {
    FOUND,
    MANUAL_FOUND,
    NOT_FOUND,
    UNSUPPORTED_PRODUCT,
    INVALID_BARCODE,
    NETWORK_ERROR,
    SERVICE_UNAVAILABLE,
    SOURCE_ERROR
}

data class ProductLookupResult(
    val barcode: String,
    val product: ProductData?,
    val category: ProductCategory,
    val source: String,
    val status: ProductLookupStatus,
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
