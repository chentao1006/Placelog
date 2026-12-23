package com.ct106.placelog.ui.screens.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.util.LruCache
import android.os.Looper
import com.ct106.placelog.AppConfig
import com.ct106.placelog.PlacelogApp
import com.tencent.tencentmap.mapsdk.maps.model.Tile
import com.tencent.tencentmap.mapsdk.maps.model.TileProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.Style
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.snapshotter.MapSnapshotter
import java.io.ByteArrayOutputStream
import kotlin.math.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class WorldMapTiles(private val language: String, private val dark: Boolean) : TileProvider {
    override fun getTile(x: Int, y: Int, zoom: Int): Tile {
        if (Looper.myLooper() == Looper.getMainLooper()) return TileProvider.NO_TILE
        return try {
            val mask = DomesticCoverage.foreignArea(x, y, zoom)
            if (mask.isEmpty) return TileProvider.NO_TILE
            val bytes = runBlocking {
                withTimeout(AppConfig.WORLD_MAP_TILE_TIMEOUT_MS) {
                    WorldRenderer.render(language, dark, x, y, zoom, mask)
                }
            }
            Tile(SIZE, SIZE, bytes)
        } catch (failure: Exception) {
            android.util.Log.w("WorldMap", "Tile unavailable: " + failure.javaClass.simpleName)
            TileProvider.NO_TILE
        }
    }
}

private const val SIZE = 256

// Preproject the coverage polygons once on a tile worker. Keep double precision
// until coordinates are relative to the requested tile at its actual zoom.
internal object DomesticCoverage {
    private fun mercatorY(lat: Double) = (1 - asinh(tan(Math.toRadians(lat))) / PI) / 2

    private val rings by lazy {
        val json = PlacelogApp.instance.assets.open("domestic-map.geojson").bufferedReader().use { it.readText() }
        val polygons = JSONObject(json).getJSONArray("coordinates")
        buildList {
            for (i in 0 until polygons.length()) {
                val polygon = polygons.getJSONArray(i)
                for (j in 0 until polygon.length()) {
                    val ring = polygon.getJSONArray(j)
                    add(DoubleArray(ring.length() * 2).apply {
                        for (k in 0 until ring.length()) {
                            val point = ring.getJSONArray(k)
                            this[2 * k] = (point.getDouble(0) + 180) / 360
                            this[2 * k + 1] = mercatorY(point.getDouble(1))
                        }
                    })
                }
            }
        }
    }

    fun foreignArea(x: Int, y: Int, zoom: Int): Path {
        val scale = (1 shl zoom).toDouble()
        return clip(x / scale, y / scale, scale, scale)
    }

    fun hasWorldData(bounds: com.tencent.tencentmap.mapsdk.maps.model.LatLngBounds): Boolean {
        val left = (bounds.southwest.longitude + 180) / 360
        val top = mercatorY(bounds.northeast.latitude)
        val width = (bounds.northeast.longitude - bounds.southwest.longitude) / 360
        val height = mercatorY(bounds.southwest.latitude) - top
        if (width <= 0 || height <= 0 || !height.isFinite()) return true
        return !clip(left, top, 1 / width, 1 / height).isEmpty
    }

    private fun clip(left: Double, top: Double, sx: Double, sy: Double): Path {
        val domestic = Path().apply { fillType = Path.FillType.EVEN_ODD }
        for (ring in rings) {
            for (i in ring.indices step 2) {
                val px = ((ring[i] - left) * sx * SIZE).toFloat()
                val py = ((ring[i + 1] - top) * sy * SIZE).toFloat()
                if (i == 0) domestic.moveTo(px, py) else domestic.lineTo(px, py)
            }
            domestic.close()
        }
        return Path().apply {
            addRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), Path.Direction.CW)
            check(op(domestic, Path.Op.DIFFERENCE))
        }
    }
}

// One renderer shared across tile workers. MapSnapshotter only allows one
// active snapshot per instance and must be started and cancelled on main.
private object WorldRenderer {
    private val lock = Mutex()
    private val client by lazy { OkHttpClient() }
    private var renderer: MapSnapshotter? = null
    private var activeStyle: Pair<String, Boolean>? = null

    // A parent tile at twice the resolution yields four adjacent child tiles.
    // Keep the last few blocks so parallel requests share style and glyph work.
    private data class Block(val style: Pair<String, Boolean>, val x: Int, val y: Int, val zoom: Int)
    private val blocks = LruCache<Block, Bitmap>(AppConfig.WORLD_MAP_CACHE_BLOCKS)

    suspend fun render(language: String, dark: Boolean, x: Int, y: Int, zoom: Int, mask: Path): ByteArray {
        val key = Block(language to dark, x / 2, y / 2, zoom - 1)
        val bitmap = lock.withLock {
            blocks.get(key) ?: snapshot(key.style, LatLngBounds.from(key.zoom, key.x, key.y))
                .also { blocks.put(key, it) }
        }
        val left = x % 2 * SIZE
        val top = y % 2 * SIZE
        val image = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(image).apply {
            clipPath(mask)
            drawBitmap(bitmap, Rect(left, top, left + SIZE, top + SIZE), Rect(0, 0, SIZE, SIZE), null)
        }
        return ByteArrayOutputStream().use { output ->
            check(image.compress(Bitmap.CompressFormat.PNG, 100, output))
            output.toByteArray()
        }
    }

    private suspend fun snapshot(key: Pair<String, Boolean>, bounds: LatLngBounds): Bitmap {
        val style = if (activeStyle != key || renderer == null) loadStyle(key.first, key.second) else null
        return withContext(Dispatchers.Main.immediate) {
            if (style != null) {
                val context = PlacelogApp.instance
                MapLibre.getInstance(context)
                renderer = MapSnapshotter(context, MapSnapshotter.Options(SIZE * 2, SIZE * 2)
                    .withStyleBuilder(Style.Builder().fromJson(style)).withLogo(false).withAttribution(false).withPixelRatio(1f))
                activeStyle = key
            }
            val engine = requireNotNull(renderer)
            engine.setRegion(bounds)
            try {
                suspendCancellableCoroutine<Bitmap> { pending ->
                    engine.start({ pending.resume(it.bitmap) }, { pending.resumeWithException(java.io.IOException(it)) })
                }
            } catch (failure: Exception) {
                engine.cancel()
                renderer = null
                throw failure
            }
        }
    }

    private fun loadStyle(language: String, dark: Boolean): String {
        val request = Request.Builder().url(if (dark) AppConfig.WORLD_MAP_DARK_STYLE else AppConfig.WORLD_MAP_STYLE).build()
        val style = client.newCall(request).execute().use {
            check(it.isSuccessful)
            JSONObject(requireNotNull(it.body).string())
        }
        val layers = style.getJSONArray("layers")
        // Skip the optional raster relief layer. The vector layer already
        // provides land and water, without a second set of tile downloads.
        for (i in layers.length() - 1 downTo 0) {
            if (layers.getJSONObject(i).optString("type") == "raster") {
                layers.remove(i)
                continue
            }
            val layout = layers.getJSONObject(i).optJSONObject("layout") ?: continue
            val original = layout.opt("text-field") ?: continue
            if (!original.toString().contains("name")) continue
            val labels = JSONArray().put("coalesce")
            for (key in listOf(language, language.substringBefore('-'), "en").distinct()) {
                labels.put(JSONArray().put("get").put("name:$key"))
            }
            layout.put("text-field", labels.put(JSONArray().put("get").put("name")))
        }
        return style.toString()
    }
}
