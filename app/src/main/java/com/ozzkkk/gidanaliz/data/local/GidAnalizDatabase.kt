package com.ozzkkk.gidanaliz.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [FoodProductEntity::class, ManualProductEntity::class, ScanHistoryEntity::class, FavoriteEntity::class],
    version = 3,
    exportSchema = true
)
@TypeConverters(RoomTypeConverters::class)
abstract class GidAnalizDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """CREATE TABLE IF NOT EXISTS `manual_products` (
                        `barcode` TEXT NOT NULL,
                        `productName` TEXT NOT NULL,
                        `brands` TEXT,
                        `quantity` TEXT,
                        `ingredientsText` TEXT,
                        `allergens` TEXT,
                        `nutriments` TEXT,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`barcode`)
                    )"""
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `food_products` ADD COLUMN `ingredients` TEXT")
            }
        }

        @Volatile
        private var instance: GidAnalizDatabase? = null

        fun getInstance(context: Context): GidAnalizDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GidAnalizDatabase::class.java,
                    "gidanaliz-local.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build().also { instance = it }
            }
    }
}
