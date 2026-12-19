package com.ct106.placelog.data.model

import com.ct106.placelog.tr

enum class LocationAccuracyMode(val id: String, private val titleKey: String, private val descriptionKey: String) {
    AUTOMATIC("automatic", "自动 (推荐)", "停留时降低定位功耗；出门后自动恢复高精度，兼顾轨迹质量与续航。"),
    HIGH("high", "高精度", "强制保持最高精度定位，轨迹最准但耗电量大。"),
    BALANCED("balanced", "均衡", "使用标准精度，适合日常通勤记录。"),
    POWER_SAVING("powerSaving", "省电", "仅在移动距离较大时记录，最大程度省电。");

    val title: String get() = tr(titleKey)
    val description: String get() = tr(descriptionKey)

    companion object {
        fun fromId(id: String): LocationAccuracyMode {
            return values().firstOrNull { it.id == id } ?: AUTOMATIC
        }
    }
}
