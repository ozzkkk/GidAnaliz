package com.ozzkkk.gidanaliz.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [FoodProductEntity::class, ScanHistoryEntity::class, FavoriteEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(RoomTypeConverters::class)
abstract class GidAnalizDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao

    companion object {
        @Volatile
        private var instance: GidAnalizDatabase? = null

        fun getInstance(context: Context): GidAnalizDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GidAnalizDatabase::class.java,
                    "gidanaliz-local.db"
                ).build().also { instance = it }
            }
    }
}
