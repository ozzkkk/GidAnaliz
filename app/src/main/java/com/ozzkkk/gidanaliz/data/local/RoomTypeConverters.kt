package com.ozzkkk.gidanaliz.data.local

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class RoomTypeConverters {
    private val gson = Gson()
    private val stringListType = object : TypeToken<List<String>>() {}.type
    private val nutrientMapType = object : TypeToken<Map<String, Any?>>() {}.type

    @TypeConverter
    fun encodeStringList(value: List<String>?): String? = value?.let(gson::toJson)

    @TypeConverter
    fun decodeStringList(value: String?): List<String>? = value?.let {
        gson.fromJson<List<String>>(it, stringListType)
    }

    @TypeConverter
    fun encodeNutriments(value: Map<String, Any?>?): String? = value?.let(gson::toJson)

    @TypeConverter
    fun decodeNutriments(value: String?): Map<String, Any?>? = value?.let {
        gson.fromJson<Map<String, Any?>>(it, nutrientMapType)
    }
}
