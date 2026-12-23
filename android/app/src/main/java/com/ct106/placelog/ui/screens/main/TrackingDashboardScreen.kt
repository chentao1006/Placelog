package com.ct106.placelog.ui.screens.main

import com.ct106.placelog.ui.screens.map.createPlacelogMapView
import com.ct106.placelog.tr
import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Speed
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ct106.placelog.service.tracking.dashboardSpeeds
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ct106.placelog.AppConfig
import com.ct106.placelog.service.LocationTrackingService
import com.tencent.tencentmap.mapsdk.maps.CameraUpdateFactory
import com.tencent.tencentmap.mapsdk.maps.model.BitmapDescriptorFactory
import com.tencent.tencentmap.mapsdk.maps.model.LatLng
import com.tencent.tencentmap.mapsdk.maps.model.Marker
import com.tencent.tencentmap.mapsdk.maps.model.MarkerOptions
import com.tencent.tencentmap.mapsdk.maps.model.Polyline
import com.tencent.tencentmap.mapsdk.maps.model.PolylineOptions
import com.tencent.tencentmap.mapsdk.maps.model.CameraPosition
import com.tencent.tencentmap.mapsdk.maps.model.TencentMapGestureListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

/** Android-native counterpart of the iOS live footprint dashboard. */
@Composable
internal fun TrackingDashboardScreen(onClose: () -> Unit) {
    val trackingState by LocationTrackingService.stateFlow.collectAsState()
    // A dashboard reading is a presentation session, not the lifetime of the
    // current trip or stay. This mirrors iOS: closing the dashboard ends this
    // meter; reopening starts a clean one.
    val dashboardStartedAt = remember { SystemClock.elapsedRealtime() }
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("dashboard_layout", Context.MODE_PRIVATE) }
    var showsClock by remember(preferences) { mutableStateOf(preferences.getBoolean("dashboardShowsClock", false)) }
    val timeReading by produceState(Triple(0L, "", ""), context, dashboardStartedAt) {
        withContext(Dispatchers.Default) {
            val clockFormat = android.text.format.DateFormat.getTimeFormat(context)
            val locale = context.resources.configuration.locales[0]
            while (true) {
                val elapsedMs = SystemClock.elapsedRealtime() - dashboardStartedAt
                val seconds = elapsedMs / 1_000
                value = Triple(seconds, formatDashboardDuration(seconds, locale), clockFormat.format(java.util.Date()))
                delay(1_000 - elapsedMs % 1_000)
            }
        }
    }
    val (elapsed, timer, clock) = timeReading
    val altitude by produceState<String?>(null, context) {
        withContext(Dispatchers.Default) {
            val locale = context.resources.configuration.locales[0]
            LocationTrackingService.liveStatusFlow.collect { status ->
                value = status.altitudeMeters?.let { String.format(locale, "%.0f", it) }
            }
        }
    }
    var speed by remember { mutableDoubleStateOf(0.0) }
    var highestSpeed by remember { mutableDoubleStateOf(0.0) }
    val lifecycle = remember(context) { context.findComponentActivity()?.lifecycle }
    LaunchedEffect(lifecycle) {
        lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            dashboardSpeeds(context).collect { reading ->
                speed = reading
                highestSpeed = maxOf(highestSpeed, reading)
            }
        }
    }
    val dashboardPoints = remember { mutableStateListOf<LatLng>() }
    var confirmClose by remember { mutableStateOf(false) }
    LaunchedEffect(trackingState) {
        val point = when (val state = trackingState) {
            is LocationTrackingService.TrackingState.Tracking -> state.lat?.let { lat -> state.lon?.let { lon -> LatLng(lat, lon) } }
            is LocationTrackingService.TrackingState.OngoingStay -> LatLng(state.lat, state.lon)
            LocationTrackingService.TrackingState.Idle -> null
        }?.takeIf { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 && (it.latitude != 0.0 || it.longitude != 0.0) }
        if (point != null && dashboardPoints.lastOrNull() != point) {
            dashboardPoints += point
            // The dashboard does not need unbounded history; its route is a
            // live visual aid while the full trajectory remains in RawLocationStore.
            if (dashboardPoints.size > DashboardRoutePointLimit) dashboardPoints.removeAt(0)
        }
    }
    val routePoints = dashboardPoints.toList()
    val weather = rememberDashboardWeather(routePoints.lastOrNull())
    val sessionDistanceMeters by produceState(0.0, routePoints) {
        value = withContext(Dispatchers.Default) {
            routePoints.zipWithNext().sumOf { (first, second) -> dashboardDistanceMeters(first, second) }
        }
    }
    val averageSpeed = if (elapsed > 0) sessionDistanceMeters / elapsed * 3.6 else 0.0

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val horizontal = maxWidth > maxHeight
        val extent = if (horizontal) maxWidth else maxHeight
        val extentPx = with(density) { extent.toPx() }.coerceAtLeast(1f)
        val fractionKey = if (horizontal) "dashboardLandscapeMapFraction" else "dashboardPortraitMapFraction"
        val limits = 0.35f..0.60f
        var fraction by remember(fractionKey) {
            mutableFloatStateOf(preferences.getFloat(fractionKey, 0.5f).coerceIn(limits))
        }
        val mapExtent = extent * fraction
        Box(Modifier.fillMaxSize()) {
            Box(if (horizontal) Modifier.width(mapExtent).fillMaxHeight() else Modifier.fillMaxWidth().height(mapExtent)) {
                DashboardRouteMap(routePoints, Modifier.fillMaxSize())
                IconButton(
                    onClick = { confirmClose = true },
                    modifier = Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(10.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                ) { Icon(Icons.Default.Close, tr("退出仪表盘"), tint = Color.White) }
                // Match iOS .id(horizontal) so the gesture detector uses the new axis.
                key(horizontal) {
                    DashboardMapResizeHandle(
                        horizontal = horizontal,
                        modifier = Modifier.align(if (horizontal) Alignment.CenterEnd else Alignment.BottomCenter),
                        onDrag = { delta -> fraction = (fraction + delta / extentPx).coerceIn(limits) },
                        onDragEnd = { preferences.edit().putFloat(fractionKey, fraction).apply() }
                    )
                }
            }
            Column(
                Modifier.align(Alignment.BottomEnd)
                    .then(if (horizontal) Modifier.width(extent - mapExtent).fillMaxHeight()
                        else Modifier.fillMaxWidth().height(extent - mapExtent))
                    .background(Color(0xFF041216))
                    .windowInsetsPadding(if (horizontal) WindowInsets.safeDrawing else WindowInsets.navigationBars)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    DashboardWeather(weather, Modifier.width(68.dp))
                    Column(
                        Modifier.weight(1f).heightIn(min = 48.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (showsClock) tr("切换到计时器") else tr("切换到当前时间")
                            ) {
                                showsClock = !showsClock
                                preferences.edit().putBoolean("dashboardShowsClock", showsClock).apply()
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val timeText = if (showsClock) clock else timer
                        BoxWithConstraints {
                            val available = with(density) { maxWidth.toSp().value }
                            val width = maxOf(clock.length, timer.length, 1) * 0.62f
                            val size = listOf(44f, 44f * .85f, 44f * .7f, 44f * .55f)
                                .firstOrNull { width * it <= available } ?: (available / width)
                            Text(timeText, color = Color.White, fontSize = size.sp, lineHeight = 50.sp,
                                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        Text(if (showsClock) timer else clock, color = Color.White.copy(alpha = 0.62f),
                            fontSize = 11.sp, lineHeight = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                    }
                    DashboardInstrumentMetric(tr("里程"), String.format(Locale.CHINA, "%.2f", sessionDistanceMeters / 1_000.0), "km", Alignment.End, Modifier.widthIn(min = 68.dp))
                }
                Column(
                    Modifier.fillMaxWidth().weight(1f).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                ) {
                    DashboardSegmentSpeed(speed, Modifier.fillMaxWidth().weight(1f, fill = false).height(108.dp))
                    Text("km/h", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.fillMaxWidth()) {
                    DashboardInstrumentMetric(tr("均速"), String.format(Locale.CHINA, "%.1f", averageSpeed), "km/h", Alignment.Start, Modifier.weight(1f))
                    val estimate = weather.estimatedElevation?.takeIf { altitude == null }
                    DashboardInstrumentMetric(tr("海拔"), altitude ?: estimate?.let { "≈$it" } ?: "—",
                        "m", Alignment.CenterHorizontally, Modifier.weight(1f).then(
                            if (estimate == null) Modifier else Modifier.clearAndSetSemantics {
                                contentDescription = tr("海拔") + " " + tr("约%@米", estimate)
                            }
                        ))
                    DashboardInstrumentMetric(tr("最高"), String.format(Locale.CHINA, "%.1f", highestSpeed), "km/h", Alignment.End, Modifier.weight(1f))
                }
            }
        }
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text(tr("退出仪表盘？")) },
            text = { Text(tr("关闭仪表盘不会停止后台足迹记录；你可以随时从足迹地图重新打开。")) },
            dismissButton = { TextButton(onClick = { confirmClose = false }) { Text(tr("继续使用")) } },
            confirmButton = { TextButton(onClick = onClose) { Text(tr("退出")) } }
        )
    }
}

@Composable
private fun DashboardRouteMap(points: List<LatLng>, modifier: Modifier = Modifier) {
    val routeColor = MaterialTheme.colorScheme.primary
    val holder = remember { DashboardMapHolder() }
    AndroidView(
        factory = { context -> createPlacelogMapView(context).apply { onResume() } },
        modifier = modifier,
        onRelease = { view -> view.onPause(); view.onDestroy() }
    ) { view ->
        val map = view.map
        if (!holder.gestureInstalled) {
            holder.gestureInstalled = true
            map.addTencentMapGestureListener(object : TencentMapGestureListener {
                override fun onDoubleTap(x: Float, y: Float) = false
                override fun onSingleTap(x: Float, y: Float) = false
                override fun onFling(x: Float, y: Float) = false
                override fun onScroll(x: Float, y: Float): Boolean {
                    val token = ++holder.followToken
                    view.postDelayed({
                        if (holder.followToken == token && view.isAttachedToWindow) {
                            holder.followToken = 0
                            holder.latest?.let { map.animateCamera(CameraUpdateFactory.newLatLngZoom(it, DashboardMapZoom)) }
                        }
                    }, AppConfig.DASHBOARD_FOLLOW_RESUME_MS)
                    return false
                }
                override fun onLongPress(x: Float, y: Float) = false
                override fun onDown(x: Float, y: Float) = false
                override fun onUp(x: Float, y: Float) = false
                override fun onTwoFingerMoveAgainst(
                    status: TencentMapGestureListener.TwoFingerMoveAgainstStatus?,
                    position: CameraPosition?
                ) = false
                override fun onMapStable() = Unit
            })
        }
        map.uiSettings.apply {
            isZoomControlsEnabled = false
            isMyLocationButtonEnabled = false
            isRotateGesturesEnabled = false
            isTiltGesturesEnabled = false
        }
        val latest = points.lastOrNull()
        if (holder.points != points) {
            holder.points = points
            holder.route?.remove()
            holder.route = points.takeIf { it.size > 1 }?.let {
                map.addPolyline(PolylineOptions().addAll(it).width(12f).color(routeColor.toArgb()))
            }
        }
        if (holder.latest != latest) {
            holder.latest = latest
            holder.marker?.remove()
            holder.marker = latest?.let {
                map.addMarker(MarkerOptions().position(it).anchor(0.5f, 0.5f)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)))
            }
            if (holder.followToken == 0L) {
                latest?.let { map.animateCamera(CameraUpdateFactory.newLatLngZoom(it, DashboardMapZoom)) }
            }
        }
    }
}

private class DashboardMapHolder {
    var points: List<LatLng> = emptyList()
    var latest: LatLng? = null
    var marker: Marker? = null
    var route: Polyline? = null
    var gestureInstalled = false
    var followToken = 0L
}

private fun dashboardDistanceMeters(first: LatLng, second: LatLng): Double {
    val distance = FloatArray(1)
    android.location.Location.distanceBetween(first.latitude, first.longitude, second.latitude, second.longitude, distance)
    return distance[0].toDouble()
}

private const val DashboardRoutePointLimit = 1_200
private const val DashboardMapZoom = 16f

@Composable
private fun DashboardMapResizeHandle(
    horizontal: Boolean,
    modifier: Modifier,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    Box(
        modifier
            .then(if (horizontal) Modifier.fillMaxHeight().width(26.dp) else Modifier.fillMaxWidth().height(26.dp))
            .background(Color.Black.copy(alpha = 0.44f))
            .draggable(
                state = rememberDraggableState(onDrag),
                orientation = if (horizontal) Orientation.Horizontal else Orientation.Vertical,
                onDragStopped = { onDragEnd() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            (if (horizontal) Modifier.size(4.dp, 42.dp) else Modifier.size(42.dp, 4.dp))
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.58f))
        )
    }
}

@Composable
private fun DashboardInstrumentMetric(
    label: String,
    value: String,
    unit: String,
    alignment: Alignment.Horizontal,
    modifier: Modifier = Modifier
) {
    Column(modifier, horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(value, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text(unit, color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

/** Android Canvas equivalent of iOS SegmentSpeed: three luminous seven-segment digits. */
@Composable
private fun DashboardSegmentSpeed(speed: Double, modifier: Modifier = Modifier) {
    val masks = intArrayOf(0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f)
    Canvas(modifier) {
        val number = speed.takeIf { it.isFinite() }?.toInt()?.coerceIn(0, 999)
        val digitHeight = minOf(size.height, size.width / (3 + 2 * 0.16f) * 1.5f)
        val digitWidth = digitHeight / 1.5f
        val gap = digitWidth * 0.16f
        val fullWidth = digitWidth * 3 + gap * 2
        val left = (size.width - fullWidth) / 2f
        val top = size.height - digitHeight
        fun segment(x: Float, y: Float, w: Float, h: Float, active: Boolean) {
            drawRoundRect(
                color = if (active) Color(0xFFFFFFFF) else Color.White.copy(alpha = 0.07f),
                topLeft = Offset(x, y), size = Size(w, h), cornerRadius = CornerRadius(h / 2)
            )
        }
        listOf(100, 10, 1).forEachIndexed { index, divisor ->
            val visible = number != null && (divisor == 1 || number >= divisor)
            val mask = if (visible) masks[(number / divisor) % 10] else 0
            val x = left + index * (digitWidth + gap)
            val thickness = digitWidth * 0.14f
            val vertical = (digitHeight - thickness * 3) / 2f
            segment(x + thickness, top, digitWidth - thickness * 2, thickness, mask and 0x01 != 0)
            segment(x + digitWidth - thickness, top + thickness, thickness, vertical, mask and 0x02 != 0)
            segment(x + digitWidth - thickness, top + thickness * 2 + vertical, thickness, vertical, mask and 0x04 != 0)
            segment(x + thickness, top + digitHeight - thickness, digitWidth - thickness * 2, thickness, mask and 0x08 != 0)
            segment(x, top + thickness * 2 + vertical, thickness, vertical, mask and 0x10 != 0)
            segment(x, top + thickness, thickness, vertical, mask and 0x20 != 0)
            segment(x + thickness, top + thickness + vertical, digitWidth - thickness * 2, thickness, mask and 0x40 != 0)
        }
    }
}

// Swift Duration.TimeFormatStyle.minuteSecond / hourMinute(roundSeconds: .down).
private fun formatDashboardDuration(totalSeconds: Long, locale: Locale): String {
    val units = if (totalSeconds < 3_600) totalSeconds else totalSeconds / 60
    return String.format(locale, "%d:%02d", units / 60, units % 60)
}
