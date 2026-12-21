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
                    message = "Bu barkodla doğrulanmış bir ürün kaydı bulunamadı."
                )
            } else {
                ProductLookupResult(
                    barcode = barcode,
                    product = product,
                    category = ProductClassifier.classify(response),
                    source = SOURCE,
                    status = ProductLookupStatus.FOUND
                )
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
                    "Bu barkodla doğrulanmış bir ürün kaydı bulunamadı."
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
