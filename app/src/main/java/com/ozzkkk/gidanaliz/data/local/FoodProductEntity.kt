package com.ozzkkk.gidanaliz.data.local

import androidx.room.Entity
import androidx.room.Embedded
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.ozzkkk.gidanaliz.ProductCategory
import com.ozzkkk.gidanaliz.ProductData
import com.ozzkkk.gidanaliz.ProductImageUrl
import com.ozzkkk.gidanaliz.ProductIngredientData
import com.ozzkkk.gidanaliz.ProductLookupResult
import com.ozzkkk.gidanaliz.ProductLookupStatus

/** Only verified FOOD products are persisted in this table. */
@Entity(tableName = "food_products")
data class FoodProductEntity(
    @PrimaryKey val barcode: String,
    val productName: String?,
    val brands: String?,
    val quantity: String?,
    val categories: String?,
    val categoriesTags: List<String>?,
    val ingredientsText: String?,
    val allergens: String?,
    val imageFrontUrl: String?,
    val nutriments: Map<String, Any?>?,
    /** Original data provider, kept separate from GıdAnaliz's own data. */
    val source: String,
    val cachedAtEpochMs: Long,
    val ingredients: List<ProductIngredientData>? = null
)

@Entity(
    tableName = "scan_history",
    foreignKeys = [
        ForeignKey(
            entity = FoodProductEntity::class,
            parentColumns = ["barcode"],
            childColumns = ["barcode"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["barcode"]), Index(value = ["scannedAtEpochMs"])]
)
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val barcode: String,
    val scannedAtEpochMs: Long
)

@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = FoodProductEntity::class,
            parentColumns = ["barcode"],
            childColumns = ["barcode"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class FavoriteEntity(
    @PrimaryKey val barcode: String,
    val addedAtEpochMs: Long
)

data class ScanHistoryWithProduct(
    @Embedded val scan: ScanHistoryEntity,
    @Relation(parentColumn = "barcode", entityColumn = "barcode")
    val product: FoodProductEntity
)

data class FavoriteWithProduct(
    @Embedded val favorite: FavoriteEntity,
    @Relation(parentColumn = "barcode", entityColumn = "barcode")
    val product: FoodProductEntity
)

fun ProductData.toFoodProductEntity(
    barcode: String,
    source: String,
    cachedAtEpochMs: Long
) = FoodProductEntity(
    barcode = barcode,
    productName = productName,
    brands = brands,
    quantity = quantity,
    categories = categories,
    categoriesTags = categoriesTags,
    ingredientsText = ingredientsText,
    allergens = allergens,
    imageFrontUrl = ProductImageUrl.from(this),
    nutriments = nutriments,
    source = source,
    cachedAtEpochMs = cachedAtEpochMs,
    ingredients = ingredients
)

fun FoodProductEntity.toProductData() = ProductData(
    code = barcode,
    productName = productName,
    brands = brands,
    quantity = quantity,
    categories = categories,
    categoriesTags = categoriesTags,
    productType = "food",
    ingredientsText = ingredientsText,
    allergens = allergens,
    imageFrontUrl = imageFrontUrl,
    nutriments = nutriments,
    ingredients = ingredients
)

fun FoodProductEntity.toLookupResult(isStale: Boolean = false) = ProductLookupResult(
    barcode = barcode,
    product = toProductData(),
    category = ProductCategory.FOOD,
    source = if (isStale) {
        "$source · yerel önbellek (güncelliği doğrulanamadı)"
    } else {
        "$source · yerel önbellek"
    },
    status = ProductLookupStatus.FOUND,
    message = if (isStale) "İnternet bağlantısı olmadığı için yerel kopya gösteriliyor; ürünün güncelliği doğrulanamadı." else null
)
