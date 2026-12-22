package com.ozzkkk.gidanaliz.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface ProductDao {
    @Query("SELECT * FROM food_products WHERE barcode = :barcode LIMIT 1")
    suspend fun getFoodProduct(barcode: String): FoodProductEntity?

    @Upsert
    suspend fun upsertFoodProduct(product: FoodProductEntity)

    @Query("SELECT * FROM manual_products WHERE barcode = :barcode LIMIT 1")
    suspend fun getManualProduct(barcode: String): ManualProductEntity?

    @Upsert
    suspend fun upsertManualProduct(product: ManualProductEntity)

    @Query("DELETE FROM manual_products WHERE barcode = :barcode")
    suspend fun deleteManualProduct(barcode: String)

    @Query("DELETE FROM food_products WHERE barcode = :barcode")
    suspend fun deleteFoodProduct(barcode: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addScanHistory(entry: ScanHistoryEntity)

    @Transaction
    @Query("SELECT * FROM scan_history ORDER BY scannedAtEpochMs DESC LIMIT :limit")
    suspend fun getRecentHistory(limit: Int): List<ScanHistoryWithProduct>

    @Query("""
        DELETE FROM scan_history
        WHERE id NOT IN (
            SELECT id FROM scan_history
            ORDER BY scannedAtEpochMs DESC
            LIMIT :maxEntries
        )
    """)
    suspend fun trimHistory(maxEntries: Int)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE barcode = :barcode")
    suspend fun removeFavorite(barcode: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE barcode = :barcode)")
    suspend fun isFavorite(barcode: String): Boolean

    @Transaction
    @Query("SELECT * FROM favorites ORDER BY addedAtEpochMs DESC")
    suspend fun getFavorites(): List<FavoriteWithProduct>
}
