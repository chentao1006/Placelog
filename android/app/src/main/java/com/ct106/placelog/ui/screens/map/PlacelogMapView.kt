package com.ct106.placelog.ui.screens.map

import android.content.Context
import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.ct106.placelog.AppConfig
import com.tencent.tencentmap.mapsdk.maps.TencentMap
import com.tencent.tencentmap.mapsdk.maps.model.TileOverlayOptions
import com.ct106.placelog.AppLanguage
import com.tencent.tencentmap.mapsdk.maps.TextureMapView
import com.tencent.tencentmap.mapsdk.maps.model.Language
import com.tencent.tencentmap.mapsdk.maps.model.CameraPosition
import kotlinx.coroutines.*

internal fun createPlacelogMapView(context: Context) = PlacelogMapView(context)

internal class PlacelogMapView(context: Context) : TextureMapView(context) {
    private var coverageJob: Job? = null
    private var listener: TencentMap.OnCameraChangeListener? = null
    private val credit = TextView(context).apply {
        text = "OpenFreeMap © OpenMapTiles\n© OpenStreetMap contributors"
        textSize = 10f
        gravity = Gravity.CENTER
        setTextColor(android.graphics.Color.BLACK)
        setBackgroundColor(0xCCFFFFFF.toInt())
        visibility = GONE
    }

    init {
        val labels = when (AppLanguage.identifier) {
            "zh-Hans" -> Language.zh
            "zh-Hant" -> Language.zh_TW
            else -> Language.en
        }
        map.setLanguage(labels)
        map.setForeignLanguage(labels)
        // The activity is recreated for uiMode changes. Set both layers before first draw.
        val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        map.mapType = if (dark) TencentMap.MAP_TYPE_DARK else TencentMap.MAP_TYPE_NORMAL
        map.installWorldLayer()
        // Keep attribution outside the SDK's child layout. Relayout of its
        // texture during a camera callback can interrupt the next frame.
        overlay.add(credit)
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> positionCredit() }
        map.setOnCameraChangeListener(object : TencentMap.OnCameraChangeListener {
            override fun onCameraChange(position: CameraPosition) {
                listener?.onCameraChange(position)
            }
            override fun onCameraChangeFinished(position: CameraPosition) {
                listener?.onCameraChangeFinished(position)
                post(refreshCredit)
            }
        })
    }

    fun setCameraListener(value: TencentMap.OnCameraChangeListener) { listener = value }

    var creditOffsetPx = 0
        set(value) {
            if (field == value) return
            field = value
            positionCredit()
        }

    private fun positionCredit() {
        if (width == 0) return
        credit.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val left = (width - credit.measuredWidth) / 2
        val top = creditOffsetPx + (40 * resources.displayMetrics.density).toInt()
        credit.layout(left, top, left + credit.measuredWidth, top + credit.measuredHeight)
    }

    private val refreshCredit = Runnable {
        if (!isAttachedToWindow) return@Runnable
        val bounds = map.projection?.visibleRegion?.latLngBounds ?: return@Runnable
        coverageJob?.cancel()
        coverageJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            val show = withContext(Dispatchers.Default) { DomesticCoverage.hasWorldData(bounds) }
            credit.visibility = if (show) VISIBLE else GONE
        }
    }

    override fun onDestroy() {
        removeCallbacks(refreshCredit)
        coverageJob?.cancel()
        listener = null
        super.onDestroy()
    }
}

// Tencent clear() also removes user tile layers.
internal fun TencentMap.clearPlacelogOverlays() {
    clearAllOverlays()
    installWorldLayer()
}

private fun TencentMap.installWorldLayer() {
    val language = AppLanguage.identifier
    val dark = mapType == TencentMap.MAP_TYPE_DARK
    val cacheKey = if (dark) "$language-dark" else language
    addTileOverlay(TileOverlayOptions().tileProvider(WorldMapTiles(language, dark))
        .versionInfo("OpenFreeMap-$cacheKey-${AppConfig.WORLD_MAP_TILE_VERSION}")
        .diskCacheDir("world-$cacheKey"))
}
