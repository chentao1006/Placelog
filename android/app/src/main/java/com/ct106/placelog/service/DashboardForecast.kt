package com.ct106.placelog.service

import com.ct106.placelog.AppConfig
import com.ct106.placelog.BuildConfig
import com.ct106.placelog.PlacelogApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.Date
import java.util.Locale

internal data class DashboardForecast(
    val time: Long,
    val localTime: String,
    val degrees: String,
    val condition: String,
    val night: Boolean,
    val area: String,
    val terrainMeters: String?
)

internal object DashboardWeatherService {
    // Honour the provider's Expires and Last-Modified across dashboard sessions.
    private val client by lazy {
        OkHttpClient.Builder().cache(Cache(File(PlacelogApp.instance.cacheDir, "forecast"),
            AppConfig.DASHBOARD_WEATHER_CACHE_BYTES)).build()
    }

    fun areaKey(latitude: Double, longitude: Double): String {
        val precision = AppConfig.DASHBOARD_WEATHER_COORDINATE_DECIMALS
        return String.format(Locale.US, "?lat=%.${precision}f&lon=%.${precision}f", latitude, longitude)
    }

    suspend fun nextHour(query: String): DashboardForecast? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(AppConfig.DASHBOARD_WEATHER_URL + query)
            .header("User-Agent", "Placelog/${BuildConfig.VERSION_NAME} https://placelog.ct106.com/").build()
        val payload = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            JSONObject(response.body?.string() ?: return@withContext null)
        }
        val hours = payload.getJSONObject("properties").getJSONArray("timeseries")
        // MET GeoJSON: longitude, latitude, modelled ground elevation in metres.
        val terrain = payload.optJSONObject("geometry")?.optJSONArray("coordinates")
            ?.optDouble(2)?.takeIf { it.isFinite() }

        val now = System.currentTimeMillis()
        for (index in 0 until hours.length()) {
            val hour = hours.getJSONObject(index)
            val time = Instant.parse(hour.getString("time")).toEpochMilli()
            if (time <= now) continue
            val data = hour.getJSONObject("data")
            val temperature = data.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature")
            val symbol = data.getJSONObject("next_1_hours").getJSONObject("summary").getString("symbol_code")
            val condition = when {
                "thunder" in symbol -> "雷暴"
                "sleet" in symbol -> "雨夹雪"
                "snow" in symbol -> "降雪"
                "rain" in symbol -> "降雨"
                "fog" in symbol -> "有雾"
                "clearsky" in symbol -> "晴朗"
                "fair" in symbol || "partlycloudy" in symbol -> "少云"
                else -> "多云"
            }
            val context = PlacelogApp.instance
            val localTime = android.text.format.DateFormat.getTimeFormat(context).format(Date(time))
            val degrees = String.format(context.resources.configuration.locales[0], "%.0f", temperature)
            return@withContext DashboardForecast(time, localTime, degrees, condition, symbol.endsWith("_night"),
                query, terrain?.let { String.format(context.resources.configuration.locales[0], "%.0f", it) })
        }
        null
    }
}
