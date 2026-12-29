package com.ct106.placelog.ui.screens.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ct106.placelog.AppLanguage
import com.ct106.placelog.PlacelogApp
import com.ct106.placelog.data.db.entity.ActivityTypeEntity
import com.ct106.placelog.data.db.entity.PlaceEntity
import com.ct106.placelog.data.model.TimelineItem
import com.ct106.placelog.data.model.TransportType
import com.ct106.placelog.tr
import com.ct106.placelog.ui.components.FootprintPhotoThumbnail
import com.ct106.placelog.ui.screens.detail.PhotoPagerViewer
import com.ct106.placelog.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Date

internal enum class ActivityAction { DETAIL, GROUP, EDIT, SPLIT, UNGROUP }
internal data class ActivityRequest(
    val day: ActivityDay, val item: TimelineItem, val group: ActivityGroup?, val action: ActivityAction
)

@Composable
internal fun rememberActivityDay(
    date: Date, items: List<TimelineItem>, places: List<PlaceEntity>, types: List<ActivityTypeEntity>
): ActivityDay {
    val prefs = PlacelogApp.instance.preferences
    val edits by remember(date.time) {
        prefs.activityEdits(normalizeTimelineDate(date).time).distinctUntilChanged()
    }.collectAsState(null)
    val snapshot by produceState(ActivityDay(emptyList()), items, places, types, edits, AppLanguage.identifier) {
        val saved = edits ?: return@produceState
        value = withContext(Dispatchers.Default) { activityDay(items, places, types, saved) }
    }
    return snapshot
}

private fun TimelineItem.label(): String = when (this) {
    is TimelineItem.FootprintItem -> footprint.address?.takeIf { it.isNotBlank() }?.let(AppLanguage::placeLabel) ?: tr("未知地点")
    is TimelineItem.TransportItem -> TransportType.from(transport.manualTypeRaw ?: transport.typeRaw).localizedName
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ActivitySummary(
    group: ActivityGroup, onMember: (TimelineItem) -> Unit,
    onMemberLongPress: (TimelineItem) -> Unit,
    allPlaces: List<PlaceEntity>, activityTypes: List<ActivityTypeEntity>, modifier: Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(group.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
        Text(group.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            group.members.forEach { item ->
                Surface(modifier = Modifier.padding(vertical = 3.dp), shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.combinedClickable(onClick = { onMember(item) }, onLongClick = { onMemberLongPress(item) })
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        when (item) {
                            is TimelineItem.TransportItem -> TimelineTransportMarker(item.transport.manualTypeRaw ?: item.transport.typeRaw)
                            is TimelineItem.FootprintItem -> {
                                val type = group.previewTypes[item.id]
                                TimelineFootprintMarker(type?.icon ?: "place", parseActivityColor(type?.colorHex))
                                Text(item.label(), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        if (group.photos.isNotEmpty()) {
            var viewer by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.photos.forEachIndexed { index, uri ->
                    FootprintPhotoThumbnail(uri, Modifier.size(TimelineLayout.photoThumbnailSize)
                        .clickable { viewer = group.photos to index }, tr("足迹照片"))
                }
            }
            viewer?.let {
                PhotoPagerViewer(it.first, it.second,
                    group.members.filterIsInstance<TimelineItem.FootprintItem>().map { member -> member.footprint },
                    allPlaces, activityTypes) { viewer = null }
            }
        }
    }
}

private fun ActivityRequest.updatedEdits(selected: Set<String>, name: String, type: String?): String {
    val members = group?.members.orEmpty().map { it.id }
    return when (action) {
        ActivityAction.EDIT -> day.replaceGroups(listOf(members), name = name.trim(), type = type, edited = true)
        ActivityAction.UNGROUP -> day.replaceGroups(emptyList(), removed = members)
        ActivityAction.SPLIT -> {
            val pieces = mutableListOf<MutableList<String>>()
            for (id in members) {
                if (pieces.isEmpty() || id in selected) pieces.add(mutableListOf())
                pieces.last().add(id)
            }
            day.replaceGroups(pieces)
        }
        ActivityAction.GROUP -> {
            val rows = day.items
            val range = rows.subList(rows.indexOfFirst { it.id in selected }, rows.indexOfLast { it.id in selected } + 1)
            require(range.all { (it is TimelineItem.TransportItem || it.id in selected) && it.endTime.after(it.startTime) })
            day.replaceGroups(listOf(range.map { it.id }))
        }
        ActivityAction.DETAIL -> error("Read-only")
    }
}

internal suspend fun saveActivityRequest(
    request: ActivityRequest, date: Date, viewModel: MainViewModel,
    selected: Set<String>, name: String, type: String?
): ActivityDay {
    val latest = viewModel.getTimelineItems(date).first()
    return withContext(Dispatchers.Default) {
        val day = request.day
        check(latest.sortedWith(activityOrder).map { it.id } == day.items.map { it.id })
        val updated = request.updatedEdits(selected, name, type)
        val projection = activityDay(day.items, day.places, day.types, updated)
        PlacelogApp.instance.preferences.updateActivityEdits(normalizeTimelineDate(date).time, day.edits, updated)
        projection
    }
}

@Composable
internal fun ActivityPresentation(
    request: ActivityRequest, date: Date, viewModel: MainViewModel,
    onSaved: (ActivityDay) -> Unit = {}, dismiss: () -> Unit
) {
    val group = request.group
    val day = request.day
    val action = request.action
    if (action == ActivityAction.DETAIL) {
        ActivityDetail(request, date, viewModel, dismiss)
        return
    }
    val split = action == ActivityAction.SPLIT
    val editing = action == ActivityAction.EDIT
    val ungroup = action == ActivityAction.UNGROUP
    var name by remember { mutableStateOf(TextFieldValue(group?.savedName.orEmpty())) }
    var type by remember { mutableStateOf(group?.savedType) }
    var picking by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(if (split) emptySet<String>() else setOf(request.item.id)) }
    var saving by remember { mutableStateOf(ungroup) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(saving) {
        if (!saving) return@LaunchedEffect
        try {
            val updated = saveActivityRequest(request, date, viewModel, selected, name.text, type)
            onSaved(updated)
            dismiss()
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            saving = false
            failed = true
        }
    }
    if (ungroup && !failed) return
    val title = when (action) {
        ActivityAction.EDIT -> tr("编辑出行")
        ActivityAction.SPLIT -> tr("拆成多次出行")
        ActivityAction.UNGROUP -> tr("取消出行组合")
        else -> tr("出行组合")
    }
    AlertDialog(
        onDismissRequest = { if (!saving) dismiss() },
        title = { Text(title) },
        text = {
            Column {
                if (editing) {
                    val focus = remember { FocusRequester() }
                    val keyboard = LocalSoftwareKeyboardController.current
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(300)
                        runCatching { focus.requestFocus(); keyboard?.show() }
                    }
                    OutlinedTextField(name, { name = it }, label = { Text(tr("出行名称")) },
                        singleLine = true, modifier = Modifier.focusRequester(focus))
                    Box {
                        TextButton(onClick = { picking = true }) {
                            Text(day.types.firstOrNull { it.id == type }?.displayName ?: tr("选择活动类型"))
                        }
                        ActivityPickerMenu(picking, emptyList(), day.types, { picking = false }, clearTitle = tr("自动")) {
                            type = it
                            picking = false
                        }
                    }
                    Text(tr("留空时，优先用你选的活动类型作为标题。"))
                } else if (!ungroup) {
                    Text(if (split) tr("勾选从哪条记录开始新的出行，可以选多处。")
                        else tr("选择同一天的连续记录。起止之间的足迹需要全部选中，中间的交通会自动纳入。"))
                    val rows = group?.members ?: day.items
                    val clock = remember { AppLanguage.dateFormat("Hm") }
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                            val checked = row.id in selected
                            val enabled = !saving && (!split || index > 0)
                            Row(Modifier.fillMaxWidth().clickable(enabled = enabled) {
                                selected = if (checked) selected - row.id else selected + row.id
                            }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked, null, enabled = enabled)
                                Text(clock.format(row.startTime), Modifier.padding(horizontal = 8.dp))
                                Text(row.label())
                            }
                        }
                    }
                }
                if (failed) Text(tr("无法更新出行组合"), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && (editing || ungroup || if (split) selected.isNotEmpty() else selected.size >= 2),
                onClick = { saving = true }) { Text(tr("保存")) }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !saving) { Text(tr("取消")) } }
    )
}
