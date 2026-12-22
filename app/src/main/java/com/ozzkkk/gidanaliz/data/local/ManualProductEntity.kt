package com.ozzkkk.gidanaliz.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.ozzkkk.gidanaliz.ProductCategory
import com.ozzkkk.gidanaliz.ProductData
import com.ozzkkk.gidanaliz.ProductLookupResult
import com.ozzkkk.gidanaliz.ProductLookupStatus

/** A user-entered item stored only on this device; it is separate from verified FoodProductEntity rows. */
@Entity(tableName = "manual_products")
data class ManualProductEntity(
    @PrimaryKey val barcode: String,
    val productName: String,
    val brands: String?,
    val quantity: String?,
    val ingredientsText: String?,
    val allergens: String?,
    val nutriments: Map<String, Any?>?,
    val createdAtEpochMs: Long
)

/** Form data is intentionally not considered verified until the user confirms it is food. */
data class ManualProductInput(
    val barcode: String,
    val productName: String,
    val brands: String?,
    val quantity: String?,
    val ingredientsText: String?,
    val allergens: String?,
    val nutriments: Map<String, Any?>?,
    val foodAttested: Boolean
)

fun ManualProductInput.toManualProductEntity(createdAtEpochMs: Long) = ManualProductEntity(
    barcode = barcode,
    productName = productName,
    brands = brands,
    quantity = quantity,
    ingredientsText = ingredientsText,
    allergens = allergens,
    nutriments = nutriments,
    createdAtEpochMs = createdAtEpochMs
)

fun ManualProductEntity.toProductData() = ProductData(
    code = barcode,
    productName = productName,
    brands = brands,
    quantity = quantity,
    productType = null,
    ingredientsText = ingredientsText,
    allergens = allergens,
    nutriments = nutriments
)

fun ManualProductEntity.toLookupResult() = ProductLookupResult(
    barcode = barcode,
    product = toProductData(),
    category = ProductCategory.FOOD,
    source = "Kullanıcı girişi · bu cihazda · doğrulanmamış",
    status = ProductLookupStatus.MANUAL_FOUND,
    message = "Bu bilgiler cihazdaki yerel veritabanında tutulur; Open Food Facts veya ortak katalog tarafından doğrulanmamıştır."
)
