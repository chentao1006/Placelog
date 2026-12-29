@file:Suppress("DEPRECATION")

package com.ct106.placelog.ui.screens.detail

import com.ct106.placelog.ui.shared.matchedPlaceByAddress
import com.ct106.placelog.ui.screens.map.clearPlacelogOverlays
import com.ct106.placelog.ui.screens.map.createPlacelogMapView
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ct106.placelog.AppLanguage
import com.ct106.placelog.data.db.entity.ActivityTypeEntity
import com.ct106.placelog.data.db.entity.FootprintEntity
import com.ct106.placelog.data.db.entity.PlaceEntity
import androidx.compose.ui.text.style.TextOverflow
import com.ct106.placelog.tr
import com.ct106.placelog.ui.components.decodeSampledPhotoBitmap
import com.ct106.placelog.ui.components.PhotoZoomSources
import com.ct106.placelog.ui.components.photoBoundsOnScreen
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import com.ct106.placelog.ui.components.getIconForName
import com.tencent.tencentmap.mapsdk.maps.CameraUpdateFactory
import com.tencent.tencentmap.mapsdk.maps.TencentMap
import com.tencent.tencentmap.mapsdk.maps.model.BitmapDescriptorFactory
import com.tencent.tencentmap.mapsdk.maps.model.LatLng
import com.tencent.tencentmap.mapsdk.maps.model.LatLngBounds
import com.tencent.tencentmap.mapsdk.maps.model.MarkerOptions
import com.tencent.tencentmap.mapsdk.maps.model.PolylineOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val DfkAccent = Color(0xFF00A0AC)
internal val SplitBlue = Color(0xFF007AFF)
internal val SplitGreen = Color(0xFF34C759)

internal fun hmText(date: Date): String = SimpleDateFormat("HH:mm", Locale.CHINA).format(date)

internal fun parseHexColor(hex: String?, fallback: Color = Color.Gray): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

internal fun distanceText(meters: Double): String =
    if (meters >= 1000) tr("%.1f 公里", meters / 1000) else tr("%.0f 米", meters)

/** iOS durationString: "X 小时 Y 分钟" / "X 小时" / "N 分钟". */
internal fun stayDurationText(ms: Long): String {
    val total = (ms / 60_000L).toInt()
    return if (total >= 60) {
        val h = total / 60
        val m = total % 60
        if (m > 0) tr("%@ 小时 %@ 分钟", h, m) else tr("%@ 小时", h)
    } else tr("%@ 分钟", maxOf(1, total))
}

private fun dotBitmap(color: Int, diameterPx: Int): Bitmap {
    val bmp = Bitmap.createBitmap(diameterPx, diameterPx, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val r = diameterPx / 2f
    c.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE })
    c.drawCircle(r, r, r * 0.72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    return bmp
}

/** Inputs last drawn by [TrackPreviewMap]; plain fields so drawing never triggers recomposition. */
private class TrackPreviewDrawState {
    var segments: List<MapSegment>? = null
    var dots: List<MapDot>? = null
    var marker: LatLng? = null
    var markerColor: Color? = null
    var isDark: Boolean? = null
}

/** A polyline segment drawn on [TrackPreviewMap]. */
data class MapSegment(val points: List<LatLng>, val color: Color, val dashed: Boolean = false, val width: Float = 10f)

/** A dot marker drawn on [TrackPreviewMap]. */
data class MapDot(val point: LatLng, val color: Color, val diameterDp: Int = 10)

/**
 * Small Tencent map preview used by time-adjust / split / place sheets.
 * Camera fits all segments + dots (+ marker) whenever the content changes.
 */
@Composable
fun TrackPreviewMap(
    segments: List<MapSegment>,
    modifier: Modifier = Modifier,
    dots: List<MapDot> = emptyList(),
    marker: LatLng? = null,
    markerColor: Color = Color.Red,
    interactive: Boolean = true,
    fitKey: Any? = null
) {
    val isDark = isSystemInDarkTheme()
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    var lastFit by remember { mutableStateOf<Any?>(Unit) }
    val drawn = remember { TrackPreviewDrawState() }
    AndroidView(
        factory = { ctx -> createPlacelogMapView(ctx).apply { onResume() } },
        modifier = modifier,
        onRelease = { it.onPause(); it.onDestroy() }
    ) { view ->
        val map = view.map
        map.mapType = if (isDark) TencentMap.MAP_TYPE_DARK else TencentMap.MAP_TYPE_NORMAL
        map.uiSettings.apply {
            isZoomControlsEnabled = false
            isMyLocationButtonEnabled = false
            isRotateGesturesEnabled = false
            isTiltGesturesEnabled = false
            isScrollGesturesEnabled = interactive
            isZoomGesturesEnabled = interactive
        }
        // Callers pass precomputed lists; redraw only when their identity (or the look) changes.
        if (drawn.segments === segments && drawn.dots === dots && drawn.marker == marker &&
            drawn.markerColor == markerColor && drawn.isDark == isDark
        ) return@AndroidView
        drawn.segments = segments
        drawn.dots = dots
        drawn.marker = marker
        drawn.markerColor = markerColor
        drawn.isDark = isDark
        map.clearPlacelogOverlays()
        segments.filter { it.points.size >= 2 }.forEach { s ->
            val opts = PolylineOptions().addAll(s.points).width(s.width).color(s.color.toArgb())
            if (s.dashed) opts.lineType(PolylineOptions.LineType.LINE_TYPE_DOTTEDLINE)
            map.addPolyline(opts)
        }
        val descriptorCache = HashMap<Pair<Int, Int>, com.tencent.tencentmap.mapsdk.maps.model.BitmapDescriptor>()
        dots.forEach { d ->
            val px = (d.diameterDp * density).toInt().coerceAtLeast(4)
            val desc = descriptorCache.getOrPut(d.color.toArgb() to px) { BitmapDescriptorFactory.fromBitmap(dotBitmap(d.color.toArgb(), px)) }
            map.addMarker(MarkerOptions(d.point).icon(desc).anchor(0.5f, 0.5f))
        }
        marker?.let {
            val px = (18 * density).toInt()
            map.addMarker(MarkerOptions(it).icon(BitmapDescriptorFactory.fromBitmap(dotBitmap(markerColor.toArgb(), px))).anchor(0.5f, 0.5f).zIndex(10f))
        }
        val all = segments.flatMap { it.points } + dots.map { it.point } + listOfNotNull(marker)
        val key = fitKey ?: all.size
        if (all.isNotEmpty() && lastFit != key) {
            lastFit = key
            if (all.size == 1 || all.all { it.latitude == all[0].latitude && it.longitude == all[0].longitude }) {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(all[0], 17f))
            } else {
                val b = LatLngBounds.Builder()
                all.forEach { b.include(it) }
                val bounds = b.build()
                view.post {
                    runCatching {
                        if (lastFit != key || !view.isAttachedToWindow) return@post
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngBounds(bounds, (40 * density).toInt()),
                            object : TencentMap.CancelableCallback {
                                override fun onCancel() = Unit
                                override fun onFinish() {
                                    if (lastFit == key && view.isAttachedToWindow && map.cameraPosition.zoom > 18f) {
                                        map.animateCamera(CameraUpdateFactory.zoomTo(18f))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Black capsule badge "N 个原始点" / "加载轨迹点...". */
@Composable
internal fun RawPointBadge(loading: Boolean, count: Int, modifier: Modifier = Modifier) {
    Text(
        if (loading) tr("加载轨迹点...") else tr("%@ 个原始点", count),
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .padding(12.dp)
            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

/** Full-screen editor scaffold with ✕ (leading) and ✓ (trailing), iOS NavigationStack sheet style. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorDialogScaffold(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean,
    busy: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                CenterAlignedTopAppBar(
                    title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss, enabled = !busy) { Icon(Icons.Default.Close, contentDescription = tr("关闭")) }
                    },
                    actions = {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(22.dp).padding(end = 4.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                        } else {
                            IconButton(onClick = onConfirm, enabled = confirmEnabled) {
                                Icon(Icons.Default.Check, contentDescription = tr("确定"))
                            }
                        }
                    }
                )
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    content = content
                )
            }
        }
    }
}

/** Grey rounded card with "调整时间"/"分割点" title + big monospaced value, slider and range labels. */
@Composable
internal fun TimeControlCard(
    label: String,
    value: String,
    leftLabel: String,
    rightLabel: String,
    slider: @Composable () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) { slider() }
        Row {
            Text(leftLabel, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(rightLabel, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * iOS StableActivityPickerPopover: 无 / 推荐活动 / 所有活动 / 添加活动类型.
 * [onAdd] null hides the "添加活动类型" row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityPickerSheet(
    suggested: List<ActivityTypeEntity>,
    all: List<ActivityTypeEntity>,
    selectedId: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
    onAdd: (() -> Unit)? = null
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            PickerRow(tr("无"), Icons.Default.Block, null, selectedId == null) { onSelect(null); onDismiss() }
            if (suggested.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                PickerSectionTitle(tr("推荐活动"))
                suggested.forEach { t ->
                    PickerRow(t.displayName, getIconForName(t.icon), parseHexColor(t.colorHex), selectedId == t.id) { onSelect(t.id); onDismiss() }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            if (all.isEmpty()) {
                PickerRow(tr("暂无活动类型"), Icons.Default.ErrorOutline, null, false) {}
            } else {
                PickerSectionTitle(tr("所有活动"))
                all.forEach { t ->
                    PickerRow(t.displayName, getIconForName(t.icon), parseHexColor(t.colorHex), selectedId == t.id) { onSelect(t.id); onDismiss() }
                }
            }
            if (onAdd != null) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                PickerRow(tr("添加活动类型"), Icons.Default.Add, null, false) { onDismiss(); onAdd() }
            }
        }
    }
}

@Composable
private fun PickerSectionTitle(title: String) {
    Text(
        title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun PickerRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint ?: MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Default.Check, null, tint = DfkAccent)
    }
}

/** Compact activity selector used in split preview cards. */
@Composable
internal fun ActivityChipSelector(
    activities: List<ActivityTypeEntity>,
    selectedId: String?,
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = activities.firstOrNull { it.id == selectedId }
    Box {
        Surface(onClick = { expanded = true }, shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (selected != null) getIconForName(selected.icon) else Icons.Default.HelpOutline,
                    null, Modifier.size(16.dp), tint = selected?.let { parseHexColor(it.colorHex) } ?: Color.Gray
                )
                Spacer(Modifier.width(6.dp))
                Text(selected?.displayName ?: tr("选择活动"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Default.UnfoldMore, null, Modifier.size(14.dp), tint = Color.Gray)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(tr("无")) }, leadingIcon = { Icon(Icons.Default.Block, null) }, onClick = { onSelect(null); expanded = false })
            activities.forEach { t ->
                DropdownMenuItem(
                    text = { Text(t.displayName) },
                    leadingIcon = { Icon(getIconForName(t.icon), null, tint = parseHexColor(t.colorHex)) },
                    trailingIcon = { if (t.id == selectedId) Icon(Icons.Default.Check, null) },
                    onClick = { onSelect(t.id); expanded = false }
                )
            }
        }
    }
}

/** iOS PhotoFullscreenView: swipeable full-screen viewer. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoPagerViewer(
    uris: List<String>, initialIndex: Int,
    footprints: List<FootprintEntity> = emptyList(),
    places: List<PlaceEntity> = emptyList(),
    activityTypes: List<ActivityTypeEntity> = emptyList(),
    onDismiss: () -> Unit
) {
    val photoUris = remember { uris.toList() }
    val sourceFootprints = remember { footprints.toList() }
    val sourcePlaces = remember { places.toList() }
    val sourceTypes = remember { activityTypes.toList() }
    if (photoUris.isEmpty()) return
    val openingUri = remember { photoUris[initialIndex.coerceIn(0, photoUris.lastIndex)] }
    val openingSource = remember { PhotoZoomSources.source(openingUri) }
    val pager = rememberPagerState(initialPage = initialIndex.coerceIn(0, photoUris.lastIndex)) { photoUris.size }
    // Resolve by actual photo URI, not the activity's first footprint. Do
    // all metadata IO and matching outside composition.
    val context = LocalContext.current
    val currentUri = photoUris.getOrNull(pager.currentPage)
    val loadedHeader by produceState<Triple<String, String, String?>?>(null, currentUri) {
        value = null
        val uri = currentUri ?: return@produceState
        value = withContext(Dispatchers.IO) {
            val date = photoTakenDate(context, uri)
            val matches = sourceFootprints.filter { uri in footprintPhotoUris(it) }
            val footprint = matches.singleOrNull() ?: date?.let { taken ->
                matches.filter { !taken.before(it.startTime) && !taken.after(it.endTime) }.singleOrNull()
            }
            val place = footprint?.let {
                matchedPlaceByAddress(it, sourcePlaces)?.name ?: it.address
            }?.trim()?.takeIf { it.isNotEmpty() }?.let(AppLanguage::placeLabel)
            val activity = footprint?.activityTypeValue?.let { id ->
                sourceTypes.firstOrNull { it.id == id || it.name == id }?.displayName
            }
            val title = listOfNotNull(place, activity).filter { it.isNotBlank() }.joinToString(" · ")
            Triple(uri, title, date?.let { AppLanguage.dateFormat("yMMMdHms").format(it) })
        }
    }
    val header = loadedHeader?.takeIf { it.first == currentUri }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // No second system dim layer: the underlying screen must show through
        // the same stationary scrim whose alpha follows the actual drag.
        val dialogView = LocalView.current
        val window = (dialogView.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.apply {
                setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                statusBarColor = android.graphics.Color.TRANSPARENT
                navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    isNavigationBarContrastEnforced = false
                    isStatusBarContrastEnforced = false
                }
            }
            onDispose { }
        }
        val scope = rememberCoroutineScope()
        val dismissLatest by rememberUpdatedState(onDismiss)
        var dragOffset by remember { mutableFloatStateOf(0f) }
        var openingProgress by remember { mutableFloatStateOf(0f) }
        var openingFinished by remember { mutableStateOf(false) }
        var viewerBounds by remember { mutableStateOf<Rect?>(null) }
        LaunchedEffect(viewerBounds != null) {
            if (viewerBounds == null || openingFinished) return@LaunchedEffect
            withFrameNanos { }
            animate(0f, 1f, animationSpec = tween(280)) { value, _ -> openingProgress = value }
            openingFinished = true
        }
        var finishing by remember { mutableStateOf(false) }
        var hasExited by remember { mutableStateOf(false) }
        var settleJob by remember { mutableStateOf<Job?>(null) }
        fun restore() {
            settleJob?.cancel()
            settleJob = scope.launch {
                animate(dragOffset, 0f, animationSpec = spring()) { value, _ -> dragOffset = value }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned {
            viewerBounds = photoBoundsOnScreen(dialogView, it)
        }) {
            val height = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
            val alpha = openingProgress * (1f - abs(dragOffset) / (height * 0.55f)).coerceIn(0f, 1f)
            val width = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)
            val source = openingSource?.bounds
            val bitmap = openingSource?.bitmap
            val ratio = bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
            val fitWidth = ratio?.let { minOf(width, height * it) } ?: width
            val fitHeight = ratio?.let { minOf(height, width / it) } ?: height
            val initialScale = source?.let { maxOf(it.width / fitWidth, it.height / fitHeight).coerceIn(0.01f, 1f) } ?: 0.94f
            val scale = initialScale + (1f - initialScale) * openingProgress
            val dx = (source?.center?.x?.let { x -> viewerBounds?.center?.x?.let { x - it } } ?: 0f) * (1f - openingProgress)
            val dy = (source?.center?.y?.let { y -> viewerBounds?.center?.y?.let { y - it } } ?: 0f) * (1f - openingProgress)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = alpha))
                .pointerInput(height, openingFinished) {
                    if (!openingFinished) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { if (!finishing) settleJob?.cancel() },
                        onVerticalDrag = { change, amount ->
                            if (!finishing) {
                                change.consume()
                                dragOffset += amount
                            }
                        },
                        onDragCancel = { if (!finishing) restore() },
                        onDragEnd = {
                            if (!finishing) {
                                if (abs(dragOffset) > 120.dp.toPx()) {
                                    finishing = true
                                    val target = (if (dragOffset > 0) 1 else -1) * maxOf(height * 1.25f, abs(dragOffset))
                                    settleJob = scope.launch {
                                        animate(dragOffset, target, animationSpec = tween(250)) { value, _ -> dragOffset = value }
                                        // The custom exit was the only transition. Suppress the
                                        // dialog window's second exit animation and hide its content.
                                        hasExited = true
                                        window?.setWindowAnimations(0)
                                        withFrameNanos { }
                                        dismissLatest()
                                    }
                                } else restore()
                            }
                        }
                    )
                }) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    translationY = dragOffset
                    this.alpha = if (hasExited) 0f else 1f
                }) {
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = dx
                        translationY = dy
                        this.alpha = if (viewerBounds == null) 0f else if (openingSource == null) openingProgress else 1f
                    }) { page ->
                        val uri = photoUris[page]
                        val context = LocalContext.current
                        // Decode a screen-sized bitmap on IO instead of a full-resolution setImageURI on main.
                        val bitmap by produceState<Bitmap?>(null, uri) {
                            val metrics = context.resources.displayMetrics
                            val targetPixels = maxOf(metrics.widthPixels, metrics.heightPixels)
                            value = withContext(Dispatchers.IO) { decodeSampledPhotoBitmap(context, uri, targetPixels) }
                        }
                        AndroidView(
                            factory = { ctx ->
                                android.widget.ImageView(ctx).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }
                            },
                            update = { iv ->
                                val displayed = bitmap ?: openingSource?.bitmap?.takeIf { uri == openingUri }
                                if (iv.tag !== displayed) {
                                    iv.tag = displayed
                                    iv.setImageBitmap(displayed)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(16.dp)
                            .graphicsLayer { this.alpha = openingProgress },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Spacer(Modifier.size(48.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Column(
                                Modifier.background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(header?.second?.takeIf { it.isNotBlank() } ?: tr("照片"),
                                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                header?.third?.let { date ->
                                    Text(date, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        ) { Icon(Icons.Default.Close, contentDescription = tr("关闭"), tint = Color.White) }
                    }
                    if (photoUris.size > 1) {
                        Text(
                            "${pager.currentPage + 1} / ${photoUris.size}", color = Color.White, fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp)
                                .graphicsLayer { this.alpha = openingProgress }
                        )
                    }
                }
            }
        }
    }
}
