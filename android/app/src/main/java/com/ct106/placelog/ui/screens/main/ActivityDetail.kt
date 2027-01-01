package com.ct106.placelog.ui.screens.main

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ct106.placelog.ui.screens.detail.TimelineDetailToolbar
import com.ct106.placelog.data.db.entity.ActivityTypeEntity
import com.ct106.placelog.data.model.TimelineItem
import com.ct106.placelog.tr
import com.ct106.placelog.ui.share.GeoPoint
import com.ct106.placelog.ui.share.RouteVideoExportSheet
import com.ct106.placelog.ui.theme.DfkAccent
import com.ct106.placelog.viewmodel.MainViewModel
import java.util.Date
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityDetail(request: ActivityRequest, date: Date, viewModel: MainViewModel, dismiss: () -> Unit) {
    var day by remember { mutableStateOf(request.day) }
    val group = day.groups[request.item.id] ?: requireNotNull(request.group)
    val types = day.types
    val scope = rememberCoroutineScope()
    var editor by remember { mutableStateOf<ActivityRequest?>(null) }
    var typePicker by remember { mutableStateOf<ActivityRequest?>(null) }
    var savingType by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val overlays by produceState<TimelineMapOverlays?>(null, group.members, types) {
        value = withContext(Dispatchers.Default) {
            val legs = group.members.filterIsInstance<TimelineItem.TransportItem>()
            TimelineMapOverlays(
                markers = buildTransportMapMarkers(legs),
                routes = legs.map { it.transport.pointsJson },
                places = emptyList(),
                playbackItems = group.members,
                playbackTypes = types
            )
        }
    }
    val controls = remember { TimelinePlaybackControls() }
    LaunchedEffect(editor, typePicker, savingType) {
        controls.editingMetadata = editor != null || typePicker != null || savingType
    }
    var playbackReady by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf<List<GeoPoint>?>(null) }
    TimelineDetailSheet(onDismiss = dismiss, containsMap = true) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().navigationBarsPadding()) {
            TimelineDetailToolbar(tr("出行详情"), dismiss)
            Box(Modifier.fillMaxWidth().weight(1f)) {
                overlays?.let { snapshot ->
                    TimelineMapView(
                        overlays = snapshot, cameraFit = null, bottomPaddingPx = 0,
                        creditOffsetPx = 0, suspendCameraUpdates = true,
                        userLocation = null, isFollowingUser = false, followUserRequest = 0,
                        playbackRequest = 1, playbackCancelRequest = 0, photoBitmaps = emptyMap(),
                        onPlaybackStateChange = { playbackReady = it },
                        onRoutePrepared = { route = it }, onUserPan = { controls.follows = false },
                        onMarkerClick = {}, controls = controls, modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        route != null && route.orEmpty().size < 2 -> Text(tr("暂无轨迹点"))
                        !playbackReady || route == null -> Text(tr("正在准备路线…"))
                        else -> {
                            IconToggleButton(controls.follows, { controls.follows = it }) {
                                Icon(Icons.Default.MyLocation, if (controls.follows) tr("关闭镜头跟随") else tr("开启镜头跟随"))
                            }
                            IconButton(onClick = { controls.paused = !controls.paused }) {
                                if (controls.paused) Icon(Icons.Default.PlayArrow, tr("继续路线动画"))
                                else Icon(Icons.Default.Pause, tr("暂停路线动画"))
                            }
                            Slider(
                                value = controls.progress,
                                onValueChange = {
                                    controls.scrubbing = true
                                    controls.progress = it
                                    controls.seek = it
                                },
                                onValueChangeFinished = { controls.scrubbing = false },
                                modifier = Modifier.weight(1f).semantics { contentDescription = tr("路线动画进度") }
                            )
                            IconButton(onClick = { controls.exporting = true }) {
                                Icon(Icons.Default.Movie, tr("导出路线视频"))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box {
                        IconButton(
                            onClick = { typePicker = ActivityRequest(day, request.item, group, ActivityAction.EDIT) },
                            modifier = Modifier.size(52.dp).semantics { contentDescription = tr("选择活动类型") },
                            enabled = !savingType
                        ) {
                            TimelineFootprintMarker(group.type?.icon ?: "place",
                                group.type?.let { parseActivityColor(it.colorHex) } ?: DfkAccent, markerSize = 48.dp)
                        }
                        typePicker?.let { snapshot ->
                            ActivityPickerMenu(true, emptyList(), snapshot.day.types, { typePicker = null }, clearTitle = tr("自动")) { selected ->
                                typePicker = null
                                if (selected != snapshot.group?.savedType) {
                                    savingType = true
                                    scope.launch {
                                        try {
                                            day = saveActivityRequest(snapshot, date, viewModel, emptySet(), snapshot.group?.savedName.orEmpty(), selected)
                                        } catch (error: Exception) {
                                            if (error is kotlinx.coroutines.CancellationException) throw error
                                            failed = true
                                        } finally { savingType = false }
                                    }
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(group.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, modifier = Modifier.weight(1f))
                            IconButton(onClick = { editor = ActivityRequest(day, request.item, group, ActivityAction.EDIT) }, enabled = !savingType) {
                                Icon(Icons.Default.Edit, tr("编辑出行"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(group.timeRange, style = MaterialTheme.typography.bodyMedium)
                        Text(group.summary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        editor?.let { snapshot ->
            ActivityPresentation(snapshot, date, viewModel, onSaved = { day = it }) { editor = null }
        }
        if (failed) {
            AlertDialog(onDismissRequest = { failed = false }, title = { Text(tr("无法保存出行修改")) },
                text = { Text(tr("现有修改没有被覆盖。")) },
                confirmButton = { TextButton(onClick = { failed = false }) { Text(tr("好")) } })
        }
        if (controls.exporting) {
            RouteVideoExportSheet(route.orEmpty(), group.title) { controls.exporting = false }
        }
    }
}
