package com.ct106.placelog.ui.screens.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.repeatOnLifecycle
import com.ct106.placelog.AppConfig
import com.ct106.placelog.service.DashboardForecast
import com.ct106.placelog.service.DashboardWeatherService
import com.ct106.placelog.tr
import com.tencent.tencentmap.mapsdk.maps.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal data class DashboardWeatherState(
    val reading: DashboardForecast?, val failed: Boolean, val estimatedElevation: String?
)

@Composable
internal fun rememberDashboardWeather(point: LatLng?): DashboardWeatherState {
    val area by produceState<String?>(null, point) {
        value = withContext(Dispatchers.Default) {
            point?.let { DashboardWeatherService.areaKey(it.latitude, it.longitude) }
        }
    }
    val context = LocalContext.current
    val lifecycle = remember(context) { context.findComponentActivity()?.lifecycle }
    var forecast by remember { mutableStateOf<DashboardForecast?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(lifecycle, area != null) {
        lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                val query = area ?: break
                if ((forecast?.time ?: 0) <= System.currentTimeMillis()) forecast = null
                val next = try {
                    DashboardWeatherService.nextHour(query)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w("DashboardWeather", error.javaClass.simpleName)
                    null
                }
                val now = System.currentTimeMillis()
                forecast = (next ?: forecast)?.takeIf { it.time > now }
                failed = next == null
                val interval = if (failed) AppConfig.DASHBOARD_WEATHER_RETRY_MS else AppConfig.DASHBOARD_WEATHER_REFRESH_MS
                delay(minOf(interval, forecast?.let { it.time - now } ?: interval))
            }
        }
    }

    return DashboardWeatherState(forecast, failed, forecast?.takeIf { it.area == area }?.terrainMeters)
}

@Composable
internal fun DashboardWeather(state: DashboardWeatherState, modifier: Modifier) {
    val reading = state.reading
    val secondary = Color.White.copy(alpha = 0.7f)
    if (reading == null) {
        Text(if (state.failed) tr("暂不可用") else "—", modifier, color = secondary,
            fontSize = 11.sp, lineHeight = 14.sp)
        return
    }
    val icon = when (reading.condition) {
        "雷暴" -> Icons.Default.Thunderstorm
        "雨夹雪", "降雪" -> Icons.Default.AcUnit
        "降雨" -> Icons.Default.WaterDrop
        "有雾" -> Icons.Default.Waves
        "晴朗" -> if (reading.night) Icons.Default.Nightlight else Icons.Default.WbSunny
        "少云" -> Icons.Default.WbCloudy
        else -> Icons.Default.Cloud
    }
    val uri = LocalUriHandler.current
    val label = tr("%@ 预报，%@", reading.localTime, tr(reading.condition))
    val value = tr("%@ 摄氏度", reading.degrees)
    Column(modifier.clickable(role = Role.Button) { uri.openUri(AppConfig.DASHBOARD_WEATHER_LICENSE) }
        .clearAndSetSemantics { contentDescription = "$label. $value. MET Norway" }) {
        Text(reading.localTime, color = secondary, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icon, null, Modifier.size(18.dp), tint = Color.White)
            Text("${reading.degrees}°C", color = Color.White, fontSize = 14.sp, lineHeight = 21.sp, maxLines = 1)
        }
        Text("MET.no", color = secondary, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1)
    }
}
