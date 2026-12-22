package com.ozzkkk.gidanaliz

import android.util.Log
import com.ozzkkk.gidanaliz.data.local.FavoriteEntity
import com.ozzkkk.gidanaliz.data.local.FavoriteWithProduct
import com.ozzkkk.gidanaliz.data.local.FoodProductEntity
import com.ozzkkk.gidanaliz.data.local.ManualProductEntity
import com.ozzkkk.gidanaliz.data.local.ManualProductInput
import com.ozzkkk.gidanaliz.data.local.ProductDao
import com.ozzkkk.gidanaliz.data.local.ScanHistoryEntity
import com.ozzkkk.gidanaliz.data.local.ScanHistoryWithProduct
import com.ozzkkk.gidanaliz.data.local.toFoodProductEntity
import com.ozzkkk.gidanaliz.data.local.toLookupResult
import com.ozzkkk.gidanaliz.data.local.toManualProductEntity
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

class ProductRepository(private val productDao: ProductDao) {
    suspend fun findByBarcode(barcode: String): ProductLookupResult {
        if (barcode.isBlank() || barcode.any { !it.isDigit() }) {
            return failure(
                barcode = barcode,
                status = ProductLookupStatus.INVALID_BARCODE,
                message = "Barkod biçimi geçersiz."
            )
        }

        val now = System.currentTimeMillis()
        val cachedProduct = getCachedProduct(barcode)
        if (cachedProduct != null && now - cachedProduct.cachedAtEpochMs <= CACHE_TTL_MS) {
            recordSuccessfulFoodScan(barcode, now)
            return cachedProduct.toLookupResult()
        }

        // Keep manual records separate from the verified cache. Always give an exact online food match
        // priority, and use manual data only when the source confirms no match or is unavailable.
        val manualProduct = getManualProduct(barcode)
        val onlineResult = lookupOnline(barcode)
        if (onlineResult.status == ProductLookupStatus.FOUND &&
            onlineResult.category == ProductCategory.FOOD &&
            onlineResult.product != null
        ) {
            persistFoodProduct(onlineResult, now)
            return onlineResult
        }

        if (onlineResult.status == ProductLookupStatus.NOT_FOUND ||
            onlineResult.status == ProductLookupStatus.UNSUPPORTED_PRODUCT
        ) {
            forgetCachedProduct(barcode)
        }

        // Sadece bağlantı/servis hatasında daha önce doğrulanmış gıda kopyasını kullan.
        // NOT_FOUND veya gıda dışı yanıt, eski ürünü göstermeye gerekçe olamaz.
        if (cachedProduct != null && onlineResult.status in CACHE_FALLBACK_STATUSES) {
            recordSuccessfulFoodScan(barcode, now)
            return cachedProduct.toLookupResult(isStale = true)
        }

        // A confirmed non-food/unknown category must never be overridden by the user's self-attestation.
        // For not-found or source outages, a stored local entry remains available with its unverified label.
        if (manualProduct != null && (
                onlineResult.status == ProductLookupStatus.NOT_FOUND ||
                    onlineResult.status in CACHE_FALLBACK_STATUSES
            )
        ) {
            return manualProduct.toLookupResult()
        }

        return onlineResult
    }

    suspend fun getRecentHistory(limit: Int = DEFAULT_HISTORY_LIMIT): List<ScanHistoryWithProduct> =
        productDao.getRecentHistory(limit.coerceIn(1, MAX_HISTORY_ENTRIES))

    suspend fun getFavorites(): List<FavoriteWithProduct> = productDao.getFavorites()

    suspend fun isFavorite(barcode: String): Boolean = productDao.isFavorite(barcode)

    /** Saves a private device-only product after an explicit food attestation. Never publishes it. */
    suspend fun saveManualProduct(
        scannedBarcode: String,
        input: ManualProductInput
    ): ProductLookupResult {
        require(scannedBarcode.isNotBlank() && scannedBarcode.all { it.isDigit() }) {
            "Barkod yalnızca rakamlardan oluşmalıdır."
        }
        require(input.barcode == scannedBarcode) {
            "Ürün barkodu taranan barkodla eşleşmiyor."
        }
        require(input.productName.isNotBlank()) { "Ürün adı gereklidir." }
        require(input.foodAttested) { "Ürünün gıda olduğu onaylanmalıdır." }

        val entity = input.toManualProductEntity(System.currentTimeMillis())
        productDao.upsertManualProduct(entity)
        return entity.toLookupResult()
    }

    /** Returns the new favorite state. Only a product already verified and cached as food can be favorited. */
    suspend fun toggleFavorite(barcode: String): Boolean {
        if (productDao.getFoodProduct(barcode) == null) return false
        return if (productDao.isFavorite(barcode)) {
            productDao.removeFavorite(barcode)
            false
        } else {
            productDao.addFavorite(FavoriteEntity(barcode, System.currentTimeMillis()))
            productDao.isFavorite(barcode)
        }
    }

    suspend fun removeFavorite(barcode: String) {
        productDao.removeFavorite(barcode)
    }

    private suspend fun lookupOnline(barcode: String): ProductLookupResult = try {
        val response = ProductApiClient.api.getProduct(barcode = barcode)
        val product = response.product

        // Bir kayıt yalnızca dönen barkod taranan barkodla birebir aynıysa kabul edilir.
        // Benzer isimli veya farklı kodlu kayıtlar kesinlikle eşleştirilmez.
        if (product == null || response.status?.equals("failure", ignoreCase = true) == true || product.code != barcode) {
            failure(
                barcode = barcode,
                status = ProductLookupStatus.NOT_FOUND,
                message = "Open Food Facts'te bu barkod için eşleşen kayıt bulunamadı. ${barcode} barkodlu ürünü kataloğumuza henüz eklememiş olabiliriz; bu cihaza manuel olarak ekleyebilirsiniz."
            )
        } else {
            val category = ProductClassifier.classify(response)
            if (category == ProductCategory.FOOD) {
                ProductLookupResult(
                    barcode = barcode,
                    product = product,
                    category = category,
                    source = sourceFor(category),
                    status = ProductLookupStatus.FOUND
                )
            } else {
                // Gıda dışı veya türü belirsiz kayıtları Room'a ya da UI'a ürün olarak taşımıyoruz.
                ProductLookupResult(
                    barcode = barcode,
                    product = null,
                    category = category,
                    source = sourceFor(category),
                    status = ProductLookupStatus.UNSUPPORTED_PRODUCT,
                    message = unsupportedProductMessage(category)
                )
            }
        }
    } catch (e: CancellationException) {
        // LaunchedEffect veya ekran kapatıldığında iptal sinyalini yutma.
        throw e
    } catch (e: HttpException) {
        Log.w(TAG, "HTTP ${e.code()} while looking up barcode $barcode", e)
        when (e.code()) {
            400, 422 -> failure(
                barcode,
                ProductLookupStatus.INVALID_BARCODE,
                "Veri kaynağı bu barkod biçimini geçerli kabul etmedi."
            )
            404 -> failure(
                barcode,
                ProductLookupStatus.NOT_FOUND,
                "Open Food Facts'te bu barkod için eşleşen kayıt bulunamadı. ${barcode} barkodlu ürünü kataloğumuza henüz eklememiş olabiliriz; bu cihaza manuel olarak ekleyebilirsiniz."
            )
            429, 503 -> failure(
                barcode,
                ProductLookupStatus.SERVICE_UNAVAILABLE,
                "Open Food Facts şu anda yoğun. Birkaç saniye sonra tekrar deneyebilirsin."
            )
            in 500..599 -> failure(
                barcode,
                ProductLookupStatus.SERVICE_UNAVAILABLE,
                "Open Food Facts şu anda yanıt vermiyor. Biraz sonra tekrar deneyebilirsin."
            )
            else -> failure(
                barcode,
                ProductLookupStatus.SOURCE_ERROR,
                "Open Food Facts isteği kabul etmedi. Biraz sonra tekrar deneyebilirsin."
            )
        }
    } catch (e: IOException) {
        Log.w(TAG, "Network error while looking up barcode $barcode", e)
        failure(
            barcode,
            ProductLookupStatus.NETWORK_ERROR,
            "Open Food Facts'e şu anda ulaşılamıyor. İnternet bağlantını kontrol edip tekrar deneyebilirsin."
        )
    } catch (e: Exception) {
        Log.e(TAG, "Unexpected error while looking up barcode $barcode", e)
        failure(
            barcode,
            ProductLookupStatus.SOURCE_ERROR,
            "Ürün verisi okunamadı. Biraz sonra tekrar deneyebilirsin."
        )
    }

    private suspend fun getCachedProduct(barcode: String): FoodProductEntity? = try {
        productDao.getFoodProduct(barcode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Could not read local product cache for barcode $barcode", e)
        null
    }

    private suspend fun getManualProduct(barcode: String): ManualProductEntity? = try {
        productDao.getManualProduct(barcode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Could not read manual local product $barcode", e)
        null
    }

    private suspend fun forgetCachedProduct(barcode: String) {
        try {
            // A source-confirmed not-found/non-food response invalidates the old cached food entry.
            productDao.deleteFoodProduct(barcode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Could not invalidate local product cache for barcode $barcode", e)
        }
    }

    private suspend fun persistFoodProduct(result: ProductLookupResult, scannedAt: Long) {
        val product = result.product ?: return
        if (result.status != ProductLookupStatus.FOUND || result.category != ProductCategory.FOOD) return

        try {
            productDao.upsertFoodProduct(
                product.toFoodProductEntity(
                    barcode = result.barcode,
                    source = result.source,
                    cachedAtEpochMs = scannedAt
                )
            )
            recordSuccessfulFoodScan(result.barcode, scannedAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Yerel disk hatası ürünün çevrimiçi sonucunu engellememeli.
            Log.e(TAG, "Could not cache verified food product ${result.barcode}", e)
        }
    }

    private suspend fun recordSuccessfulFoodScan(barcode: String, scannedAt: Long) {
        try {
            productDao.addScanHistory(ScanHistoryEntity(barcode = barcode, scannedAtEpochMs = scannedAt))
            productDao.trimHistory(MAX_HISTORY_ENTRIES)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Could not save scan history for barcode $barcode", e)
        }
    }

    private fun unsupportedProductMessage(category: ProductCategory): String = when (category) {
        ProductCategory.FOOD -> "Bu barkod gıda ürünü olarak doğrulandı."
        ProductCategory.BEAUTY -> "Bu barkod kozmetik veya kişisel bakım ürününe ait. Lütfen bir gıda ürünü barkodu tarayın."
        ProductCategory.PET_FOOD -> "Bu barkod evcil hayvan ürününe ait. Lütfen bir gıda ürünü barkodu tarayın."
        ProductCategory.OTHER -> "Bu barkod gıda dışı bir ürüne ait. Lütfen bir gıda ürünü barkodu tarayın."
        ProductCategory.UNKNOWN -> "Ürünün gıda olduğu doğrulanamadı. Lütfen bir gıda ürünü barkodu tarayın."
    }

    private fun sourceFor(category: ProductCategory): String = when (category) {
        ProductCategory.FOOD -> "Open Food Facts"
        ProductCategory.BEAUTY -> "Open Beauty Facts"
        ProductCategory.PET_FOOD -> "Open Pet Food Facts"
        ProductCategory.OTHER -> "Open Products Facts"
        ProductCategory.UNKNOWN -> "Open Food Facts"
    }

    private fun failure(
        barcode: String,
        status: ProductLookupStatus,
        message: String
    ) = ProductLookupResult(
        barcode = barcode,
        product = null,
        category = ProductCategory.UNKNOWN,
        source = SOURCE,
        status = status,
        message = message
    )

    companion object {
        private const val TAG = "GidAnalizRepo"
        private const val SOURCE = "Open Food Facts"
        private const val DEFAULT_HISTORY_LIMIT = 50
        private const val MAX_HISTORY_ENTRIES = 200
        private val CACHE_TTL_MS = TimeUnit.DAYS.toMillis(7)
        private val CACHE_FALLBACK_STATUSES = setOf(
            ProductLookupStatus.NETWORK_ERROR,
            ProductLookupStatus.SERVICE_UNAVAILABLE,
            ProductLookupStatus.SOURCE_ERROR
        )
    }
}
