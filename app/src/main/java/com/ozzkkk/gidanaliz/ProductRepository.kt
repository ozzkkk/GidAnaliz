package com.ozzkkk.gidanaliz

import android.util.Log
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

class ProductRepository {
    suspend fun findByBarcode(barcode: String): ProductLookupResult {
        if (barcode.isBlank() || barcode.any { !it.isDigit() }) {
            return failure(
                barcode = barcode,
                status = ProductLookupStatus.INVALID_BARCODE,
                message = "Barkod biçimi geçersiz."
            )
        }

        return try {
            val response = ProductApiClient.api.getProduct(barcode = barcode)
            val product = response.product

            // Bir kayıt yalnızca dönen barkod taranan barkodla birebir aynıysa gösterilir.
            // Benzer isimli veya farklı kodlu kayıtlar kesinlikle eşleştirilmez.
            if (product == null || response.status?.equals("failure", ignoreCase = true) == true || product.code != barcode) {
                failure(
                    barcode = barcode,
                    status = ProductLookupStatus.NOT_FOUND,
                    message = "Bu barkod için doğrulanmış bir ürün kaydı bulunamadı. Lütfen bir gıda ürünü barkodu tarayın."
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
                    // Gıda dışı veya türü belirsiz kayıtların ürün detaylarını UI katmanına
                    // hiç taşımıyoruz; böylece ad/marka/içerik yanlışlıkla listelenemez.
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
                    "Bu barkod için doğrulanmış bir ürün kaydı bulunamadı. Lütfen bir gıda ürünü barkodu tarayın."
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
    }
}
