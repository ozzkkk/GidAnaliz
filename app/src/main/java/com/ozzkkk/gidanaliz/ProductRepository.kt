package com.ozzkkk.gidanaliz

class ProductRepository {
    suspend fun findByBarcode(barcode: String): ProductLookupResult {
        if (barcode.isBlank() || barcode.any { !it.isDigit() }) {
            return ProductLookupResult(barcode, null, ProductCategory.UNKNOWN, "Open Food Facts", "Barkod biçimi geçersiz.")
        }
        return try {
            val response = ProductApiClient.api.getProduct(barcode = barcode)
            val product = response.product
            if (product == null || response.status?.lowercase() == "failure" || product.code != barcode) {
                ProductLookupResult(barcode, null, ProductCategory.UNKNOWN, "Open Food Facts", "Bu barkodla doğrulanmış bir ürün kaydı bulunamadı.")
            } else {
                ProductLookupResult(barcode, product, ProductClassifier.classify(response), "Open Food Facts")
            }
        } catch (_: Exception) {
            ProductLookupResult(barcode, null, ProductCategory.UNKNOWN, "Open Food Facts", "Ürün verisine şu anda ulaşılamıyor. İnternet bağlantını kontrol edip tekrar deneyebilirsin.")
        }
    }
}
