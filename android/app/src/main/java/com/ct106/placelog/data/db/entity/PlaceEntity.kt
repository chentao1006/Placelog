package com.ct106.placelog.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * 地点实体（对应 iOS Place @Model）
 */
@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey
    val placeID: String = UUID.randomUUID().toString(),
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radius: Float = 50f,
    val address: String? = null,
    val isIgnored: Boolean = false,
    val isUserDefined: Boolean = true,
    val isPriority: Boolean = false,
    val category: String? = null
) {
    /** 对应 iOS `Place.isHome`：名称为任一语言下“家”的重要地点；不改写已保存的名称。 */
    val isHome: Boolean
        get() = isUserDefined && name in com.ct106.placelog.AppLanguage.homePlaceNames
}
