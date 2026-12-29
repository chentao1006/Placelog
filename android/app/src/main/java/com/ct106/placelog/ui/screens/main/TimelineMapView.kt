@file:Suppress("DEPRECATION")

package com.ct106.placelog.ui.screens.main

import com.ct106.placelog.ui.screens.map.clearPlacelogOverlays
import com.ct106.placelog.ui.screens.map.createPlacelogMapView
import com.ct106.placelog.tr
import android.graphics.Bitmap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.ct106.placelog.AppConfig
import com.ct106.placelog.data.model.TimelineItem
import com.ct106.placelog.data.db.entity.PlaceEntity
import com.ct106.placelog.data.db.entity.ActivityTypeEntity
import com.ct106.placelog.ui.components.addPreparedFootprintMarker
import com.ct106.placelog.ui.components.buildFootprintMapMarkers
import com.ct106.placelog.ui.components.FootprintMapMarker
import com.ct106.placelog.ui.components.PreparedFootprintMarker
import com.ct106.placelog.ui.components.addPreparedFootprintMarkers
import com.ct106.placelog.ui.components.prepareFootprintMarkers
import com.ct106.placelog.ui.components.addImportantPlaceCircles
import com.ct106.placelog.ui.share.GeoPoint
import com.tencent.tencentmap.mapsdk.maps.CameraUpdateFactory
import com.tencent.tencentmap.mapsdk.maps.TencentMap
import com.tencent.tencentmap.mapsdk.maps.TextureMapView
import com.tencent.tencentmap.mapsdk.maps.model.BitmapDescriptorFactory
import com.tencent.tencentmap.mapsdk.maps.model.CameraPosition
import com.tencent.tencentmap.mapsdk.maps.model.LatLng
import com.tencent.tencentmap.mapsdk.maps.model.LatLngBounds
import com.tencent.tencentmap.mapsdk.maps.model.Marker
import com.tencent.tencentmap.mapsdk.maps.model.MarkerOptions
import com.tencent.tencentmap.mapsdk.maps.model.PolylineOptions
import com.tencent.tencentmap.mapsdk.maps.model.TencentMapGestureListener
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TimelinePlaybackControls {
    var paused by mutableStateOf(!android.animation.ValueAnimator.areAnimatorsEnabled())
    var follows by mutableStateOf(false)
    var progress by mutableStateOf(0f)
    var scrubbing by mutableStateOf(false)
    var exporting by mutableStateOf(false)
    var editingMetadata by mutableStateOf(false)
    var seek by mutableStateOf<Float?>(null)
    val suspended get() = paused || scrubbing || exporting || editingMetadata
}

/** Everything drawn on the home map. A new instance triggers one redraw. */
data class TimelineMapOverlays(
    val markers: List<FootprintMapMarker>,
    /** Route JSON arrays ([[lat,lon],...]); [0,0] separates segments. */
    val routes: List<String>,
    val places: List<PlaceEntity>,
    val playbackItems: List<TimelineItem>? = null,
    val playbackTypes: List<ActivityTypeEntity> = emptyList()
)

/**
 * A camera framing request. The map applies it per distinct [key] and settled viewport;
 * [skipMove] records the key without moving (iOS: dismissing a detail sheet
 * restores the timeline without jumping the camera).
 */
data class TimelineCameraFit(
    val key: String,
    val points: List<LatLng>,
    val singlePointZoom: Float = 15f,
    val skipMove: Boolean = false
) {
    // Both timeline and playback requests are prepared off the UI thread.
    val center = if (points.isNotEmpty() && spanMeters(points) < AppConfig.TIMELINE_MAP_SINGLE_POINT_SPAN_METERS)
        centerOf(points) else null
    val bounds = if (center == null && points.isNotEmpty())
        LatLngBounds.builder().apply { points.forEach { include(it) } }.build() else null
}

/** Overlays with routes smoothed and pin bitmaps rendered off main; a new instance triggers one redraw. */
private class PreparedTimelineMapOverlays(
    val places: List<PlaceEntity>,
    val routes: List<List<List<LatLng>>>,
    /** Ordered, render-ready points for playback; assembled off main with routes. */
    val playbackCoordinates: List<LatLng>,
    /** Frame transitions and durations prepared off main, including short stays. */
    val nextFrames: List<Int>,
    val arrivals: List<Pair<Int, PreparedFootprintMarker>>,
    val playbackDelaysMillis: List<Long>,
    val markers: List<PreparedFootprintMarker>
)

private class TimelineMapHolder {
    var lastPrepared: PreparedTimelineMapOverlays? = null
    var userMarker: Marker? = null
    var lastFitKey: String? = null
    var lastFollowRequest: Int = 0
    var lastPlaybackRequest: Int = 0
    var lastUser: LatLng? = null
    var lastBottomPadding: Int = -1
    var lastFitSize = IntSize.Zero
    var ownsFit = false
    var gestureInstalled = false
    var onUserPan: () -> Unit = {}
    var onMarkerClick: (String) -> Unit = {}
}

/**
 * Full-screen Tencent map behind the home timeline sheet (iOS
 * ContinuousTimelineView.mapContent). Redraws only when overlays change, frames
 * the camera per [cameraFit] inside the exposed viewport, and
 * reports user pans so the caller can collapse the sheet. A maximized timeline
 * can keep overlays current while [suspendCameraUpdates] freezes the hidden map.
 */
@Composable
fun TimelineMapView(
    overlays: TimelineMapOverlays,
    cameraFit: TimelineCameraFit?,
    bottomPaddingPx: Int,
    creditOffsetPx: Int,
    suspendCameraUpdates: Boolean,
    userLocation: LatLng?,
    isFollowingUser: Boolean,
    followUserRequest: Int,
    playbackRequest: Int,
    playbackCancelRequest: Int,
    photoBitmaps: Map<String, Bitmap>,
    onPlaybackStateChange: (Boolean) -> Unit = {},
    onRoutePrepared: (List<GeoPoint>) -> Unit = {},
    onUserPan: () -> Unit,
    onMarkerClick: (String) -> Unit,
    controls: TimelinePlaybackControls? = null,
    modifier: Modifier = Modifier
) {
    val holder = remember { TimelineMapHolder() }
    val viewport = remember { mutableStateOf(IntSize.Zero) }
    val mapLoaded = remember { mutableStateOf(false) }
    val mapView = remember { mutableStateOf<TextureMapView?>(null) }
    holder.onUserPan = onUserPan
    holder.onMarkerClick = onMarkerClick
    val isDark = isSystemInDarkTheme()
    val routeColor = MaterialTheme.colorScheme.primary.toArgb()
    val prepared by produceState<PreparedTimelineMapOverlays?>(null, overlays, photoBitmaps, isDark) {
        value = withContext(Dispatchers.Default) {
            val arrivals = mutableListOf<Pair<Int, PreparedFootprintMarker>>()
            val timedPoints = overlays.playbackItems?.let { items ->
                buildList<TimelinePlaybackPoint> {
                    for (item in items) when (item) {
                        is TimelineItem.TransportItem -> addAll(parseTimelinePlaybackPoints(item.transport.pointsJson))
                        is TimelineItem.FootprintItem -> {
                            val point = item.footprint.coordinate() ?: continue
                            // Prepare each visit independently so repeat visits cannot
                            // contribute a future duration or icon to an earlier stop.
                            val pins = buildFootprintMapMarkers(listOf(item.footprint), overlays.playbackTypes)
                            val pin = prepareFootprintMarkers(pins, isDark, photoBitmaps).firstOrNull()
                            if (pin != null) arrivals.add(size to pin)
                            add(TimelinePlaybackPoint(point, item.startTime.time, isStop = true))
                            add(TimelinePlaybackPoint(point, item.endTime.time, isStop = true))
                        }
                    }
                }
            } ?: overlays.routes.flatMap(::parseTimelinePlaybackPoints)
            val routes = overlays.routes.map(::prepareSmoothedTimelineRoute)
            val delays = timelinePlaybackDelays(timedPoints.map { it.timestampMillis })
            val step = maxOf(1, timedPoints.size / AppConfig.ROUTE_PLAYBACK_MAX_FRAMES)
            var nextStop = timedPoints.lastIndex
            val nextFrames = MutableList(timedPoints.size) { 0 }
            val cumulative = delays.runningFold(0L, Long::plus)
            for (index in timedPoints.indices.reversed()) {
                nextFrames[index] = minOf(index + step, nextStop)
                if (timedPoints[index].isStop) nextStop = index
            }
            PreparedTimelineMapOverlays(
                places = overlays.places,
                routes = routes,
                // Keep playback samples aligned with timestamps. Routes above
                // remain independently smoothed for visual rendering.
                playbackCoordinates = timedPoints.map { it.coordinate },
                nextFrames = nextFrames,
                arrivals = arrivals,
                playbackDelaysMillis = nextFrames.mapIndexed { index, next ->
                    (cumulative[next] - cumulative[index]).coerceAtLeast(AppConfig.ROUTE_PLAYBACK_FRAME_INTERVAL_MS)
                },
                markers = if (overlays.markers.isEmpty()) emptyList()
                else prepareFootprintMarkers(overlays.markers, isDark, photoBitmaps)
            )
        }
    }
    LaunchedEffect(prepared?.playbackCoordinates) {
        val coordinates = prepared?.playbackCoordinates ?: return@LaunchedEffect
        onRoutePrepared(withContext(Dispatchers.Default) { coordinates.map { GeoPoint(it.latitude, it.longitude) } })
    }
    // Geometry is parsed and smoothed by [prepared] off main. This effect only
    // drives the SDK marker and the visible, animated camera movement.
    val currentMapView = mapView.value
    // Changing [playbackCancelRequest] cancels the running effect. Its finally
    // block removes the marker and returns the UI to the non-playback state.
    LaunchedEffect(playbackRequest, playbackCancelRequest, prepared, currentMapView, mapLoaded.value) {
        if (!mapLoaded.value) return@LaunchedEffect
        if (playbackRequest == 0 || (controls == null && playbackRequest == holder.lastPlaybackRequest)) return@LaunchedEffect
        val map = currentMapView?.map ?: return@LaunchedEffect
        val playback = prepared ?: return@LaunchedEffect
        val route = playback.playbackCoordinates
        if (route.size < 2) return@LaunchedEffect
        val playbackFit = withContext(Dispatchers.Default) {
            TimelineCameraFit(key = "playback:$playbackRequest", points = route)
        }
        holder.lastPlaybackRequest = playbackRequest
        val previousCamera = map.cameraPosition
        holder.ownsFit = false
        var playbackMarker: Marker? = null
        val revealedStops = mutableListOf<Marker>()
        // Cancellation can arrive during initial framing, before a marker exists.
        try {
            // Day playback collapses the timeline before framing. The activity
            // sheet can expose its controls once the initial camera move ends.
            if (controls == null) onPlaybackStateChange(true)
            // Day playback first takes over the map: frame the full route above
            // the collapsed timeline, then start moving the marker and camera.
            // Without this handoff the marker appears to animate in place in the
            // current browsing viewport.
            val framed = CompletableDeferred<Unit>()
            applyFit(
                map = map,
                view = currentMapView,
                fit = playbackFit,
                bottomPaddingPx = bottomPaddingPx,
                density = currentMapView.resources.displayMetrics.density,
                onSettled = { framed.complete(Unit) }
            )
            framed.await()
            var index = ((controls?.progress ?: 0f) * route.lastIndex).toInt().coerceIn(route.indices)
            val marker = map.addMarker(
                MarkerOptions().position(route[index]).anchor(0.5f, 0.5f)
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
                    .zIndex(300f)
            )
            playbackMarker = marker
            if (controls != null) onPlaybackStateChange(true)
            while (true) {
                val seek = controls?.seek
                if (controls != null && seek != null) {
                    index = (route.lastIndex * seek).toInt().coerceIn(route.indices)
                    controls.seek = null
                }
                // Use the resolved frame for forward play, seeks and loop restarts.
                while (revealedStops.isNotEmpty() && playback.arrivals[revealedStops.lastIndex].first > index) {
                    revealedStops.removeAt(revealedStops.lastIndex).remove()
                }
                while (revealedStops.size < playback.arrivals.size) {
                    val (arrival, pin) = playback.arrivals[revealedStops.size]
                    if (arrival > index) break
                    revealedStops.add(map.addPreparedFootprintMarker(pin))
                }
                val current = route[index]
                if (marker.position != current) marker.position = current
                if (controls == null || controls.follows && (seek != null || !controls.suspended)) {
                    map.animateCamera(CameraUpdateFactory.newLatLng(current))
                }
                if (controls != null && !controls.scrubbing) controls.progress = index.toFloat() / route.lastIndex
                if (controls != null && controls.suspended) {
                    androidx.compose.runtime.snapshotFlow {
                        controls.seek != null || !controls.suspended
                    }.first { it }
                    continue
                }
                kotlinx.coroutines.delay(playback.playbackDelaysMillis[index])
                if (controls != null && controls.suspended) continue
                if (index == route.lastIndex && controls == null) break
                index = if (index == route.lastIndex) 0 else playback.nextFrames[index]
            }
        } finally {
            onPlaybackStateChange(false)
            if (currentMapView.isAttachedToWindow) {
                revealedStops.forEach { it.remove() }
                playbackMarker?.remove()
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(previousCamera.target, previousCamera.zoom))
            }
        }
    }
    AndroidView(
        factory = { ctx -> createPlacelogMapView(ctx).apply {
            map.addOnMapLoadedCallback { mapLoaded.value = true }
            onResume()
            mapView.value = this
        } },
        modifier = modifier.onSizeChanged { viewport.value = it },
        onRelease = { view ->
            view.onPause()
            view.onDestroy()
        }
    ) { view ->
        view.creditOffsetPx = creditOffsetPx
        val map = view.map
        if (!holder.gestureInstalled) {
            holder.gestureInstalled = true
            map.uiSettings.apply {
                isZoomControlsEnabled = false
                isMyLocationButtonEnabled = false
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isScrollGesturesEnabled = true
                isZoomGesturesEnabled = true
            }
            map.addTencentMapGestureListener(object : TencentMapGestureListener {
                override fun onDoubleTap(x: Float, y: Float) = false
                override fun onSingleTap(x: Float, y: Float) = false
                override fun onFling(x: Float, y: Float) = false
                override fun onScroll(x: Float, y: Float): Boolean {
                    holder.ownsFit = false
                    view.post { holder.onUserPan() }
                    return false
                }
                override fun onLongPress(x: Float, y: Float) = false
                override fun onDown(x: Float, y: Float) = false
                override fun onUp(x: Float, y: Float) = false
                override fun onTwoFingerMoveAgainst(
                    status: TencentMapGestureListener.TwoFingerMoveAgainstStatus?,
                    position: CameraPosition?
                ) = false
                override fun onMapStable() {}
            })
        }
        val current = prepared
        val needsRedraw = current != null && holder.lastPrepared !== current
        if (needsRedraw && current != null) {
            holder.lastPrepared = current
            map.clearPlacelogOverlays()
            holder.userMarker = null
            map.addImportantPlaceCircles(current.places)
            current.routes.forEach { addSmoothedTimelineRoute(map, it, routeColor) }
            if (current.markers.isNotEmpty()) {
                map.addPreparedFootprintMarkers(
                    current.markers,
                    onMarkerClick = { id -> holder.onMarkerClick(id) }
                )
            }
        }
        // The user marker moves on every GPS fix; update it alone instead of redrawing everything.
        val userChanged = holder.lastUser != userLocation
        if (needsRedraw || userChanged) {
            holder.lastUser = userLocation
            holder.userMarker?.remove()
            holder.userMarker = userLocation?.let {
                map.addMarker(
                    MarkerOptions()
                        .position(it)
                        .anchor(0.5f, 0.5f)
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
                        .zIndex(200f)
                        .title(tr("当前位置"))
                )
            }
        }

        val density = view.context.resources.displayMetrics.density

        if (suspendCameraUpdates || !mapLoaded.value) return@AndroidView
        if (isFollowingUser && userLocation != null) holder.ownsFit = false
        if (isFollowingUser && followUserRequest != holder.lastFollowRequest && userLocation != null) {
            holder.lastFollowRequest = followUserRequest
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(userLocation, 15f))
        } else if (isFollowingUser && userLocation != null && (needsRedraw || userChanged)) {
            map.animateCamera(CameraUpdateFactory.newLatLng(userLocation))
        }

        val fit = cameraFit
        val size = viewport.value
        val resizeFit = holder.ownsFit && (holder.lastBottomPadding != bottomPaddingPx || holder.lastFitSize != size)
        if (fit != null && fit.points.isNotEmpty() && (fit.key != holder.lastFitKey || resizeFit)) {
            holder.lastFitKey = fit.key
            holder.lastBottomPadding = bottomPaddingPx
            holder.lastFitSize = size
            holder.ownsFit = !fit.skipMove && (!isFollowingUser || userLocation == null)
            if (holder.ownsFit) applyFit(map, view, fit, bottomPaddingPx, density)
        }
    }
}

/** A route point with its optional persisted epoch-millis timestamp. */
internal data class TimelinePlaybackPoint(val coordinate: LatLng, val timestampMillis: Long?, val isStop: Boolean = false)

/** Parses the same legacy route shapes as [parseRouteSegments], preserving time when present. */
internal fun parseTimelinePlaybackPoints(pointsJson: String?): List<TimelinePlaybackPoint> {
    if (pointsJson.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = org.json.JSONArray(pointsJson)
        buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONArray(i)
                val objectItem = if (item == null) array.optJSONObject(i) else null
                val first = if (item != null) item.optDouble(0, Double.NaN) else
                    objectItem?.let { it.optDouble("lat", it.optDouble("latitude", Double.NaN)) } ?: Double.NaN
                val second = if (item != null) item.optDouble(1, Double.NaN) else
                    objectItem?.let { it.optDouble("lon", it.optDouble("longitude", Double.NaN)) } ?: Double.NaN
                if (!first.isFinite() || !second.isFinite() || (first == 0.0 && second == 0.0)) continue
                val timestamp = when {
                    item != null && item.length() >= 3 -> normalizeTimelineTimestamp(item.optDouble(2, Double.NaN))
                    objectItem?.has("timestamp") == true -> normalizeTimelineTimestamp(objectItem.optDouble("timestamp", Double.NaN))
                    else -> null
                }
                val coordinate = if (kotlin.math.abs(first) > 90.0) LatLng(second, first) else LatLng(first, second)
                add(TimelinePlaybackPoint(coordinate, timestamp))
            }
        }
    }.getOrDefault(emptyList())
}

private fun normalizeTimelineTimestamp(raw: Double): Long? = when {
    !raw.isFinite() || raw <= 0 -> null
    raw > 1e11 -> raw.toLong()
    raw >= 1e9 -> (raw * 1_000).toLong()
    else -> ((raw + 978_307_200.0) * 1_000).toLong()
}

/** Keeps the configured short preview duration while retaining recorded relative timing. */
internal fun timelinePlaybackDelays(times: List<Long?>): List<Long> {
    if (times.size < 2) return emptyList()
    val fallback = AppConfig.ROUTE_PLAYBACK_FRAME_INTERVAL_MS
    val validDeltas = times.zipWithNext().map { (start, end) ->
        if (start != null && end != null && end > start) end - start else null
    }
    val total = validDeltas.filterNotNull().sum().takeIf { it > 0 } ?: return List(times.size) { fallback }
    val targetTotal = AppConfig.ROUTE_PLAYBACK_MAX_FRAMES * fallback
    return validDeltas.map { delta ->
        if (delta == null) fallback else (delta.toDouble() / total * targetTotal)
            .toLong().coerceIn(16L, 1_000L)
    } + fallback
}

internal fun applyFit(
    map: TencentMap,
    view: TextureMapView,
    fit: TimelineCameraFit,
    bottomPaddingPx: Int,
    density: Float,
    onSettled: (() -> Unit)? = null
) {
    val side = (40 * density).toInt()
    // The map layer already offsets the center by half the sheet height.
    // Reserve the obscured space symmetrically so bounds fitting never offsets it twice.
    val vertical = (bottomPaddingPx / 2 + (48 * density).toInt()).coerceAtMost((view.height - 1).coerceAtLeast(0) / 2)
    runCatching {
        val update = when {
            fit.center != null -> CameraUpdateFactory.newLatLngZoom(fit.center, fit.singlePointZoom)
            fit.bounds != null -> CameraUpdateFactory.newLatLngBoundsRect(fit.bounds, side, side, vertical, vertical)
            else -> { onSettled?.invoke(); return }
        }
        if (onSettled == null) map.animateCamera(update)
        else map.animateCamera(update, object : TencentMap.CancelableCallback {
            override fun onCancel() = onSettled()
            override fun onFinish() = onSettled()
        })
    }.onFailure { onSettled?.invoke() }
}

private fun centerOf(points: List<LatLng>): LatLng =
    LatLng(points.map { it.latitude }.average(), points.map { it.longitude }.average())

private fun spanMeters(points: List<LatLng>): Float {
    if (points.size < 2) return 0f
    val minLat = points.minOf { it.latitude }
    val maxLat = points.maxOf { it.latitude }
    val minLon = points.minOf { it.longitude }
    val maxLon = points.maxOf { it.longitude }
    val result = FloatArray(1)
    android.location.Location.distanceBetween(minLat, minLon, maxLat, maxLon, result)
    return result[0]
}

/** Parses a route JSON array into segments split by [0,0] separators. */
internal fun parseRouteSegments(pointsJson: String?): List<List<LatLng>> {
    if (pointsJson.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = org.json.JSONArray(pointsJson)
        val segments = mutableListOf<MutableList<LatLng>>()
        var current = mutableListOf<LatLng>()
        for (i in 0 until array.length()) {
            val p = array.optJSONArray(i)
            val lat: Double
            val lon: Double
            if (p != null) {
                lat = p.optDouble(0, Double.NaN)
                lon = p.optDouble(1, Double.NaN)
            } else {
                val o = array.optJSONObject(i) ?: continue
                lat = o.optDouble("lat", o.optDouble("latitude", Double.NaN))
                lon = o.optDouble("lon", o.optDouble("longitude", Double.NaN))
            }
            if (!lat.isFinite() || !lon.isFinite()) continue
            if (lat == 0.0 && lon == 0.0) {
                if (current.isNotEmpty()) {
                    segments.add(current)
                    current = mutableListOf()
                }
            } else {
                // Some legacy rows store [lon, lat].
                current.add(if (kotlin.math.abs(lat) > 90.0) LatLng(lon, lat) else LatLng(lat, lon))
            }
        }
        if (current.isNotEmpty()) segments.add(current)
        segments as List<List<LatLng>>
    }.getOrDefault(emptyList())
}

/** Distance-filtered, moving-average + Catmull-Rom smoothed polyline (as the old MiniMapView). */
internal fun smoothTimelineRoute(segment: List<LatLng>): List<LatLng> {
    if (segment.size < 2) return segment
    val filtered = mutableListOf(segment.first())
    val result = FloatArray(1)
    for (i in 1 until segment.size - 1) {
        val prev = filtered.last()
        val curr = segment[i]
        android.location.Location.distanceBetween(prev.latitude, prev.longitude, curr.latitude, curr.longitude, result)
        if (result[0] > 4f) filtered.add(curr)
    }
    filtered.add(segment.last())
    val averaged = filtered.indices.map { i ->
        if (i == 0 || i == filtered.lastIndex) filtered[i] else {
            val s = maxOf(0, i - 2)
            val e = minOf(filtered.lastIndex, i + 2)
            val window = filtered.subList(s, e + 1)
            LatLng(window.map { it.latitude }.average(), window.map { it.longitude }.average())
        }
    }
    if (averaged.size < 3) return averaged
    val out = mutableListOf<LatLng>()
    val granularity = 10
    for (i in 0 until averaged.size - 1) {
        val p0 = averaged[maxOf(i - 1, 0)]
        val p1 = averaged[i]
        val p2 = averaged[i + 1]
        val p3 = averaged[minOf(i + 2, averaged.lastIndex)]
        for (step in 0 until granularity) {
            val t = step / granularity.toDouble()
            val t2 = t * t
            val t3 = t2 * t
            fun cr(a: Double, b: Double, c: Double, d: Double) =
                0.5 * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (-a + 3 * b - 3 * c + d) * t3)
            out.add(LatLng(cr(p0.latitude, p1.latitude, p2.latitude, p3.latitude), cr(p0.longitude, p1.longitude, p2.longitude, p3.longitude)))
        }
    }
    out.add(averaged.last())
    return out
}

/** Parses and smooths a route JSON; pure geometry, call from a background dispatcher. */
internal fun prepareSmoothedTimelineRoute(pointsJson: String): List<List<LatLng>> =
    parseRouteSegments(pointsJson).map(::smoothTimelineRoute).filter { it.size >= 2 }

/** Adds segments produced by [prepareSmoothedTimelineRoute]; map mutation only (main thread). */
internal fun addSmoothedTimelineRoute(map: TencentMap, segments: List<List<LatLng>>, color: Int) {
    segments.forEach { map.addPolyline(PolylineOptions().addAll(it).width(12f).color(color)) }
}

internal fun drawSmoothedTimelineRoute(map: TencentMap, pointsJson: String, color: Int) {
    addSmoothedTimelineRoute(map, prepareSmoothedTimelineRoute(pointsJson), color)
}
