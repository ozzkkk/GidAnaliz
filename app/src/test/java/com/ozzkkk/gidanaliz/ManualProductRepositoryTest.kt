package com.ozzkkk.gidanaliz

import com.ozzkkk.gidanaliz.data.local.FavoriteEntity
import com.ozzkkk.gidanaliz.data.local.FavoriteWithProduct
import com.ozzkkk.gidanaliz.data.local.FoodProductEntity
import com.ozzkkk.gidanaliz.data.local.ManualProductEntity
import com.ozzkkk.gidanaliz.data.local.ManualProductInput
import com.ozzkkk.gidanaliz.data.local.ProductDao
import com.ozzkkk.gidanaliz.data.local.ScanHistoryEntity
import com.ozzkkk.gidanaliz.data.local.ScanHistoryWithProduct
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualProductRepositoryTest {
    @Test
    fun `manual entry is saved under exact scanned barcode and stays unverified`() = runBlocking {
        val dao = RecordingProductDao()
        val repository = ProductRepository(dao)

        val result = repository.saveManualProduct(
            scannedBarcode = BARCODE,
            input = manualInput(barcode = BARCODE)
        )

        assertEquals(BARCODE, dao.savedManualProduct?.barcode)
        assertNull(dao.savedFoodProduct)
        assertEquals(BARCODE, result.barcode)
        assertNull(result.product?.productType)
        assertEquals(ProductLookupStatus.MANUAL_FOUND, result.status)
        assertTrue(result.source.contains("kullanıcı", ignoreCase = true))
        assertTrue(result.message.orEmpty().contains("doğrulanmamıştır", ignoreCase = true))
    }

    @Test
    fun `manual entry cannot replace scanned barcode with another code`() {
        val dao = RecordingProductDao()
        val repository = ProductRepository(dao)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.saveManualProduct(
                    scannedBarcode = BARCODE,
                    input = manualInput(barcode = "8684992020401")
                )
            }
        }

        assertNull(dao.savedManualProduct)
    }

    @Test
    fun `manual entry requires user to attest that the item is food`() {
        val dao = RecordingProductDao()
        val repository = ProductRepository(dao)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.saveManualProduct(
                    scannedBarcode = BARCODE,
                    input = manualInput(barcode = BARCODE, foodAttested = false)
                )
            }
        }

        assertNull(dao.savedManualProduct)
    }

    private fun manualInput(
        barcode: String,
        foodAttested: Boolean = true
    ) = ManualProductInput(
        barcode = barcode,
        productName = "Elma suyu",
        brands = "Örnek Marka",
        quantity = "1 L",
        ingredientsText = null,
        allergens = null,
        nutriments = null,
        foodAttested = foodAttested
    )

    private class RecordingProductDao : ProductDao {
        var savedManualProduct: ManualProductEntity? = null
        var savedFoodProduct: FoodProductEntity? = null

        override suspend fun getFoodProduct(barcode: String): FoodProductEntity? = null

        override suspend fun upsertFoodProduct(product: FoodProductEntity) {
            savedFoodProduct = product
        }

        override suspend fun getManualProduct(barcode: String): ManualProductEntity? =
            savedManualProduct?.takeIf { it.barcode == barcode }

        override suspend fun upsertManualProduct(product: ManualProductEntity) {
            savedManualProduct = product
        }

        override suspend fun deleteManualProduct(barcode: String) {
            if (savedManualProduct?.barcode == barcode) savedManualProduct = null
        }

        override suspend fun deleteFoodProduct(barcode: String) {
            if (savedFoodProduct?.barcode == barcode) savedFoodProduct = null
        }

        override suspend fun addScanHistory(entry: ScanHistoryEntity) = Unit

        override suspend fun getRecentHistory(limit: Int): List<ScanHistoryWithProduct> = emptyList()

        override suspend fun trimHistory(maxEntries: Int) = Unit

        override suspend fun addFavorite(favorite: FavoriteEntity) = Unit

        override suspend fun removeFavorite(barcode: String) = Unit

        override suspend fun isFavorite(barcode: String): Boolean = false

        override suspend fun getFavorites(): List<FavoriteWithProduct> = emptyList()
    }

    private companion object {
        const val BARCODE = "8684992020400"
    }
}
