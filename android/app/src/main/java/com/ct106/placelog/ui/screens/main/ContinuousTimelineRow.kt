package com.ct106.placelog.ui.screens.main

import com.ct106.placelog.AppLanguage
import com.ct106.placelog.tr
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ct106.placelog.data.db.entity.ActivityTypeEntity
import com.ct106.placelog.data.db.entity.FootprintEntity
import com.ct106.placelog.data.db.entity.PlaceEntity
import com.ct106.placelog.data.model.TimelineItem
import com.ct106.placelog.data.model.TransportType
import com.ct106.placelog.ui.components.FootprintPhotoThumbnail
import com.ct106.placelog.ui.components.getIconForName
import com.ct106.placelog.ui.components.timelineTransportIcon
import com.ct106.placelog.ui.theme.DfkAccent
import com.ct106.placelog.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** iOS ContinuousTimelineLayout. */
internal object TimelineLayout {
    val timeColumnWidth = 48.dp
    val dateColumnWidth = 64.dp
    val markerSpacing = 12.dp
    val markerSize = 26.dp
    val markerCenterX = timeColumnWidth + markerSpacing + markerSize / 2
    val minItemSpacing = 12.dp
    val maxItemSpacing = 160.dp
    val photoThumbnailSize = 58.dp
}

@Composable
internal fun timelineLineColor(): Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

internal fun parseActivityColor(hex: String?): Color = runCatching {
    if (hex.isNullOrBlank()) Color.Gray else Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Color.Gray)

internal data class RowActions(
    val onTap: () -> Unit,
    val onMerge: () -> Unit,
    val onSplit: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onSetImportantPlace: () -> Unit,
    val onIgnore: () -> Unit,
    val onDelete: () -> Unit
)

/** Keep the selected item and its menu inputs fixed until dismissal. */
private data class RowMenuPresentation(
    val group: ActivityGroup?,
    val footprint: FootprintEntity?,
    val allPlaces: List<PlaceEntity>,
    val canMerge: Boolean,
    val actions: RowActions,
    val onActivity: ((ActivityAction) -> Unit)?
)

/**
 * iOS ContinuousTimelineRow: time column, marker with connecting line,
 * title/detail/note and photo thumbnail; long-press menu; tapping the marker
 * opens the activity (footprint) or transport-type picker.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ContinuousTimelineRow(
    item: TimelineItem,
    nextStartTime: Date?,
    activityTypes: List<ActivityTypeEntity>,
    allPlaces: List<PlaceEntity>,
    usesMinimumBottomSpacing: Boolean,
    canMergeItem: Boolean,
    viewModel: MainViewModel,
    actions: RowActions,
    group: ActivityGroup? = null,
    onActivity: ((ActivityAction) -> Unit)? = null,
    onMenuChange: (Boolean) -> Unit = {},
    memberActions: (TimelineItem) -> RowActions,
    canMergeMember: (TimelineItem) -> Boolean,
    onMemberActivity: ((TimelineItem, ActivityAction) -> Unit)? = null
) {
    val footprint = (item as? TimelineItem.FootprintItem)?.footprint
    val transport = (item as? TimelineItem.TransportItem)?.transport
    if (footprint == null && transport == null) return
    val isTransport = transport != null && group == null
    var menu by remember { mutableStateOf<RowMenuPresentation?>(null) }
    fun showMenu(presentation: RowMenuPresentation) {
        onMenuChange(true)
        menu = presentation
    }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }

    // A4: retry placeholder addresses once, pulsing the title meanwhile.
    val unresolvedID = footprint?.takeIf {
        (it.address?.trim() ?: "") in MainViewModel.UNRESOLVED_ADDRESSES
    }?.footprintID
    var isResolving by remember(unresolvedID) { mutableStateOf(false) }
    LaunchedEffect(unresolvedID) {
        if (unresolvedID != null) {
            isResolving = true
            try { viewModel.retryUnknownAddress(footprint) } finally { isResolving = false }
        }
    }

    val bottomSpacing = remember(item, nextStartTime, usesMinimumBottomSpacing, group) {
        if (usesMinimumBottomSpacing) TimelineLayout.minItemSpacing else {
            val reference = group?.members?.last()?.endTime ?: nextStartTime ?: item.endTime
            val minutes = maxOf(1.0, (reference.time - item.startTime.time) / 60_000.0)
            val progress = minOf(1.0, minutes / 60.0 / 14.0).toFloat()
            TimelineLayout.minItemSpacing + (TimelineLayout.maxItemSpacing - TimelineLayout.minItemSpacing) * progress
        }
    }

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .height(IntrinsicSize.Min)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (group == null) actions.onTap() else onActivity?.invoke(ActivityAction.DETAIL) },
                    onLongClick = {
                        showMenu(RowMenuPresentation(group, footprint, allPlaces.toList(), canMergeItem, actions, onActivity))
                    }
                )
                .padding(horizontal = 16.dp)
        ) {
            Text(
                timeFormat.format(item.startTime),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = if (isTransport) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.width(TimelineLayout.timeColumnWidth).padding(top = 4.dp)
            )
            Spacer(Modifier.width(TimelineLayout.markerSpacing))
            Box(Modifier.width(TimelineLayout.markerSize).fillMaxHeight()) {
                Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (group != null) {
                        TimelineFootprintMarker(group.type?.icon ?: "place", group.type?.let { parseActivityColor(it.colorHex) } ?: DfkAccent)
                    } else if (footprint != null) {
                        FootprintMarkerWithPicker(footprint, activityTypes, allPlaces, viewModel)
                    } else if (transport != null) {
                        TransportMarkerWithMenu(transport.recordID, transport.manualTypeRaw ?: transport.typeRaw, viewModel)
                    }
                    Box(
                        Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(timelineLineColor())
                    )
                }
                if (group == null && footprint?.isHighlight == true) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = TimelineLayout.markerSize + 2.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(3.dp)
                    ) {
                        Icon(Icons.Default.Star, null, tint = Color(0xFFFFCC00), modifier = Modifier.size(10.dp))
                    }
                }
            }
            Spacer(Modifier.width(TimelineLayout.markerSpacing))
            Row(
                modifier = Modifier.weight(1f).padding(bottom = bottomSpacing),
                verticalAlignment = Alignment.Top
            ) {
                if (group != null) {
                    ActivitySummary(
                        group = group,
                        onMember = { memberActions(it).onTap() },
                        onMemberLongPress = { member ->
                            showMenu(RowMenuPresentation(
                                group = null,
                                footprint = (member as? TimelineItem.FootprintItem)?.footprint,
                                allPlaces = allPlaces.toList(),
                                canMerge = canMergeMember(member),
                                actions = memberActions(member),
                                onActivity = onMemberActivity?.let { callback -> { action -> callback(member, action) } }
                            ))
                        },
                        allPlaces = allPlaces,
                        activityTypes = activityTypes,
                        modifier = Modifier.weight(1f)
                    )
                } else if (transport != null) {
                    val duration = (transport.endTime.time - transport.startTime.time) / 1000
                    Text(
                        "${formattedTimelineDistance(transport.distance)} · ${formattedTimelineDuration(duration)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(top = 5.dp)
                    )
                } else if (footprint != null) {
                    val homeIds by viewModel.homePlaceIds.collectAsState()
                    FootprintRowText(footprint, activityTypes, isResolving, footprint.placeID in homeIds, Modifier.weight(1f))
                    val photos = remember(footprint.photoAssetIDsJson) { footprintPhotos(footprint) }
                    // iOS ContinuousTimelinePhotoThumbnail: show the latest taken.
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val latestPhoto by produceState(photos.firstOrNull(), photos) {
                        value = com.ct106.placelog.service.PhotoService.getInstance(context).latestPhotoUri(photos)
                    }
                    if (photos.isNotEmpty()) {
                        Spacer(Modifier.width(12.dp))
                        Box(
                            Modifier
                                .size(TimelineLayout.photoThumbnailSize)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                        ) {
                            latestPhoto?.let { FootprintPhotoThumbnail(it, Modifier.fillMaxSize(), tr("足迹照片")) }
                            if (photos.size > 1) {
                                Text(
                                    "${photos.size}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(50))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        menu?.let { presentation ->
            RowContextMenu(
                group = presentation.group,
                onActivity = presentation.onActivity,
                expanded = true,
                onDismiss = { menu = null; onMenuChange(false) },
                footprint = presentation.footprint,
                allPlaces = presentation.allPlaces,
                canMerge = presentation.canMerge,
                actions = presentation.actions
            )
        }
    }
}

@Composable
private fun FootprintRowText(
    footprint: FootprintEntity,
    activityTypes: List<ActivityTypeEntity>,
    isResolving: Boolean,
    isHome: Boolean,
    modifier: Modifier
) {
    val pulse = rememberInfiniteTransition(label = "unresolved_place")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.38f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "unresolved_alpha"
    )
    val title = if (isHome) tr("家") else footprint.address?.trim()?.takeIf { it.isNotEmpty() }
        ?.let(AppLanguage::placeLabel) ?: tr("未知地点")
    val duration = formattedTimelineDuration((footprint.endTime.time - footprint.startTime.time) / 1000)
    val activityName = activityTypes.firstOrNull { it.id == footprint.activityTypeValue }?.displayName
    val detail = activityName?.let { "$it · $duration" } ?: duration
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.graphicsLayer { this.alpha = if (isResolving) alpha else 1f }
        )
        Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        footprint.reason?.trim()?.takeIf { it.isNotEmpty() }?.let { note ->
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun footprintPhotos(footprint: FootprintEntity): List<String> = runCatching {
    val array = org.json.JSONArray(footprint.photoAssetIDsJson)
    List(array.length()) { array.getString(it) }.filter { it.isNotBlank() }
}.getOrDefault(emptyList())

/** White ring + gradient activity disc + white glyph; tap opens the activity picker (A2). */
@Composable
private fun FootprintMarkerWithPicker(
    footprint: FootprintEntity,
    activityTypes: List<ActivityTypeEntity>,
    allPlaces: List<PlaceEntity>,
    viewModel: MainViewModel
) {
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var suggested by remember { mutableStateOf<List<ActivityTypeEntity>>(emptyList()) }
    val activity = activityTypes.firstOrNull { it.id == footprint.activityTypeValue }
    val tint = activity?.let { parseActivityColor(it.colorHex) } ?: Color.Gray
    Box {
        TimelineFootprintMarker(
            icon = activity?.icon ?: "place",
            tint = tint,
            modifier = Modifier.clickable {
                    scope.launch {
                        suggested = viewModel.suggestedActivities(footprint, activityTypes, allPlaces)
                        showPicker = true
                    }
                }
        )
        ActivityPickerMenu(
            expanded = showPicker,
            suggested = suggested,
            all = activityTypes,
            onDismiss = { showPicker = false },
            onSelect = { id ->
                showPicker = false
                viewModel.setFootprintActivity(footprint.footprintID, id)
            }
        )
    }
}

/** iOS StableActivityPickerPopover: 无 / 推荐活动 / 所有活动. */
@Composable
internal fun ActivityPickerMenu(
    expanded: Boolean,
    suggested: List<ActivityTypeEntity>,
    all: List<ActivityTypeEntity>,
    onDismiss: () -> Unit,
    clearTitle: String = tr("无"),
    onSelect: (String?) -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.heightIn(max = 480.dp)) {
        DropdownMenuItem(
            text = { Text(clearTitle) },
            leadingIcon = { Icon(Icons.Default.Block, null) },
            onClick = { onSelect(null) }
        )
        if (suggested.isNotEmpty()) {
            HorizontalDivider()
            PickerSectionTitle(tr("推荐活动"))
            suggested.forEach { activity ->
                DropdownMenuItem(
                    text = { Text(activity.displayName) },
                    leadingIcon = { Icon(getIconForName(activity.icon), null, tint = parseActivityColor(activity.colorHex)) },
                    onClick = { onSelect(activity.id) }
                )
            }
        }
        HorizontalDivider()
        if (all.isEmpty()) {
            DropdownMenuItem(
                text = { Text(tr("暂无活动类型"), color = MaterialTheme.colorScheme.onSurfaceVariant) },
                leadingIcon = { Icon(Icons.Default.ErrorOutline, null) },
                onClick = {},
                enabled = false
            )
        } else {
            PickerSectionTitle(tr("所有活动"))
            all.forEach { activity ->
                DropdownMenuItem(
                    text = { Text(activity.displayName) },
                    leadingIcon = { Icon(getIconForName(activity.icon), null, tint = parseActivityColor(activity.colorHex)) },
                    onClick = { onSelect(activity.id) }
                )
            }
        }
    }
}

@Composable
private fun PickerSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

/** Smaller accent-stroked transport marker; tap lists every TransportType (A2). */
@Composable
private fun TransportMarkerWithMenu(recordID: String, typeRaw: String, viewModel: MainViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.size(TimelineLayout.markerSize), contentAlignment = Alignment.Center) {
        TimelineTransportMarker(typeRaw, Modifier.clickable { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TransportType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(type.localizedName) },
                    leadingIcon = { Icon(timelineTransportIcon(type.raw), null) },
                    trailingIcon = if (type.raw == typeRaw) {
                        { Icon(Icons.Default.Check, null) }
                    } else null,
                    onClick = {
                        expanded = false
                        viewModel.setTransportType(recordID, type)
                    }
                )
            }
        }
    }
}

@Composable
internal fun TimelineFootprintMarker(icon: String, tint: Color, modifier: Modifier = Modifier, markerSize: Dp = TimelineLayout.markerSize) {
    Box(
        modifier = modifier.size(markerSize).shadow(2.dp, CircleShape).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(markerSize - 5.dp * (markerSize / TimelineLayout.markerSize)).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.25f), tint))),
            contentAlignment = Alignment.Center
        ) {
            Icon(getIconForName(icon), null, tint = Color.White,
                modifier = Modifier.size(12.dp * (markerSize / TimelineLayout.markerSize)))
        }
    }
}

@Composable
internal fun TimelineTransportMarker(typeRaw: String, modifier: Modifier = Modifier) {
    Box(Modifier.size(TimelineLayout.markerSize), contentAlignment = Alignment.Center) {
        Box(
            modifier = modifier.size(TimelineLayout.markerSize - 4.dp).shadow(2.dp, CircleShape).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface).border(1.2.dp, DfkAccent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(timelineTransportIcon(typeRaw), null, tint = DfkAccent, modifier = Modifier.size(11.dp))
        }
    }
}

/** iOS ContinuousTimelineRow.contextMenu (A1). */
@Composable
private fun RowContextMenu(
    group: ActivityGroup?,
    onActivity: ((ActivityAction) -> Unit)?,
    expanded: Boolean,
    onDismiss: () -> Unit,
    footprint: FootprintEntity?,
    allPlaces: List<PlaceEntity>,
    canMerge: Boolean,
    actions: RowActions
) {
    fun run(action: () -> Unit): () -> Unit = { onDismiss(); action() }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (group != null && onActivity != null) {
            DropdownMenuItem(text = { Text(tr("编辑出行")) }, onClick = run { onActivity(ActivityAction.EDIT) })
            if (group.members.size > 1) {
                DropdownMenuItem(text = { Text(tr("拆成多次出行")) }, onClick = run { onActivity(ActivityAction.SPLIT) })
            }
            DropdownMenuItem(text = { Text(tr("取消出行组合")) }, onClick = run { onActivity(ActivityAction.UNGROUP) })
            return@DropdownMenu
        }
        if (onActivity != null) {
            DropdownMenuItem(text = { Text(tr("多选并组合出行")) }, onClick = run { onActivity(ActivityAction.GROUP) })
        }
        if (footprint != null) {
            val isFavorite = footprint.isHighlight == true
            DropdownMenuItem(
                text = { Text(if (isFavorite) tr("取消收藏") else tr("收藏")) },
                leadingIcon = { Icon(if (isFavorite) Icons.Outlined.StarOutline else Icons.Default.Star, null) },
                onClick = run(actions.onToggleFavorite)
            )
            val address = footprint.address?.trim().orEmpty()
            val isImportant = allPlaces.any { place ->
                place.isUserDefined && (place.placeID == footprint.placeID ||
                    (address.isNotEmpty() && (place.name.trim() == address || place.address?.trim() == address)))
            }
            if (!isImportant) {
                DropdownMenuItem(
                    text = { Text(tr("设为重要地点")) },
                    leadingIcon = { Icon(Icons.Default.AddLocationAlt, null) },
                    onClick = run(actions.onSetImportantPlace)
                )
            }
            HorizontalDivider()
            if (canMerge) {
                DropdownMenuItem(
                    text = { Text(tr("合并相邻足迹")) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.MergeType, null) },
                    onClick = run(actions.onMerge)
                )
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text(tr("拆分足迹")) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.CallSplit, null) },
                onClick = run(actions.onSplit)
            )
        } else {
            if (canMerge) {
                DropdownMenuItem(
                    text = { Text(tr("合并相邻交通")) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.MergeType, null) },
                    onClick = run(actions.onMerge)
                )
            }
            DropdownMenuItem(
                text = { Text(tr("拆分交通")) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.CallSplit, null) },
                onClick = run(actions.onSplit)
            )
        }
        DropdownMenuItem(
            text = { Text(tr("编辑")) },
            leadingIcon = { Icon(Icons.Default.Edit, null) },
            onClick = run(actions.onTap)
        )
        HorizontalDivider()
        if (footprint != null) {
            DropdownMenuItem(
                text = { Text(tr("忽略地点")) },
                leadingIcon = { Icon(Icons.Default.LocationOff, null) },
                onClick = run(actions.onIgnore)
            )
        }
        DropdownMenuItem(
            text = { Text(tr("删除"), color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
            onClick = run(actions.onDelete)
        )
    }
}
