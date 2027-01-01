package com.ct106.placelog.ui.screens.main

import com.ct106.placelog.AppConfig
import com.ct106.placelog.AppLanguage
import com.ct106.placelog.data.db.entity.ActivityTypeEntity
import com.ct106.placelog.data.db.entity.PlaceEntity
import com.ct106.placelog.data.model.TimelineItem
import com.ct106.placelog.data.model.TransportType
import com.ct106.placelog.service.timeline.GeoMath
import com.ct106.placelog.service.timeline.RouteCodec
import com.ct106.placelog.service.timeline.RouteCoordinate
import com.ct106.placelog.viewmodel.MainViewModel
import com.ct106.placelog.tr
import com.ct106.placelog.ui.screens.detail.timelineTimeRangeText
import java.util.Date
import kotlin.math.roundToLong
import org.json.JSONArray
import org.json.JSONObject

internal data class ActivityGroup(
    val members: List<TimelineItem>,
    val title: String,
    val type: ActivityTypeEntity?,
    val summary: String,
    val timeRange: String,
    val photos: List<String>,
    val previewTypes: Map<String, ActivityTypeEntity>,
    val savedName: String = "",
    val savedType: String? = null
)

internal data class ActivityDay(
    val items: List<TimelineItem>,
    val groups: Map<String, ActivityGroup> = emptyMap(),
    val edits: String = "{}",
    val types: List<ActivityTypeEntity> = emptyList(),
    val isReady: Boolean = false,
    val places: List<PlaceEntity> = emptyList()
)

private fun JSONArray.ids() = List(length()) { getString(it) }
private fun JSONObject.members() = getJSONArray("ids").ids()

// Only the projection is stored. Footprints and transports keep their original IDs and intervals.
internal fun ActivityDay.replaceGroups(
    pieces: List<List<String>>, removed: List<String> = emptyList(),
    name: String = "", type: String? = null, edited: Boolean = false
): String {
    val data = JSONObject(edits)
    val old = data.optJSONArray("groups") ?: JSONArray()
    val blocked = data.optJSONArray("ungrouped")?.ids()?.toMutableSet() ?: mutableSetOf()
    val groups = JSONArray()
    val ids = pieces.flatten().toSet()
    val affected = ids + removed
    for (i in 0 until old.length()) {
        val group = old.getJSONObject(i)
        val members = group.members()
        if (members.none { it in affected }) groups.put(group)
        else if (removed.isNotEmpty()) blocked.addAll(members)
        else if (edited && group.optBoolean("edited") && members.containsAll(ids)) {
            // Keep edited membership when a temporarily missing source returns.
            group.put("name", name).put("type", type)
            return data.toString()
        }
    }
    blocked.addAll(removed)
    blocked.removeAll(ids)
    pieces.forEach {
        groups.put(JSONObject().put("ids", JSONArray(it)).put("name", name)
            .put("type", type).put("edited", edited))
    }
    return data.put("groups", groups).put("ungrouped", JSONArray(blocked)).toString()
}

private class Segment(val item: TimelineItem, places: Map<String, PlaceEntity>, types: Map<String, ActivityTypeEntity>) {
    val stop = (item as? TimelineItem.FootprintItem)?.footprint
    val leg = (item as? TimelineItem.TransportItem)?.transport
    val place = stop?.placeID?.let(places::get)?.takeIf { !it.isIgnored && it.placeID.isNotBlank() }
    val type = stop?.activityTypeValue?.trim()?.let(types::get)
    var start = item.startTime.time / 1000.0
    var end = item.endTime.time / 1000.0
    val duration get() = end - start
    private val points = leg?.let { RouteCodec.decode(it.pointsJson) }.orEmpty()
    private val observed = points.filter { it.isValid && !it.isSyntheticPadding && !it.isStableStayBoundary }
    private val location = stop?.let { RouteCoordinate(item.latitude, item.longitude).takeIf { it.isValid }
        ?: place?.let { RouteCoordinate(it.latitude, it.longitude) } }
    val departure = points.firstOrNull()?.takeIf { it.isStableStayBoundary }
    val arrival = points.lastOrNull()?.takeIf { it.isStableStayBoundary }
    val observedEnd = observed.lastOrNull()?.timestamp?.div(1000.0)
    var invalid = duration <= 0 || (leg != null && observed.size < 2 && leg.manualTypeRaw == null)
    var anchor = false

    fun meets(next: Segment, limit: Double = AppConfig.GAP_FILL_RECONNECT_DISTANCE): Boolean {
        val a = location ?: arrival?.takeIf { next.stop != null } ?: observed.lastOrNull() ?: return false
        val b = next.location ?: next.departure?.takeIf { stop != null } ?: next.observed.firstOrNull() ?: return false
        return GeoMath.distance(a.lat, a.lon, b.lat, b.lon) <= limit
    }
}

private fun outing(name: String?): String {
    val generic = tr("出行")
    val stem = if (AppLanguage.identifier.startsWith("zh")) name?.removePrefix("外出") else name
    if (stem.isNullOrBlank() || generic.equals(stem, true)) return generic
    val parts = tr("%@出行", "\u0001").split('\u0001')
    return if (parts.size == 2 && stem.startsWith(parts.first(), true) && stem.endsWith(parts.last(), true))
        stem else tr("%@出行", stem)
}

private fun groupOf(rows: List<Segment>, manual: JSONObject?, types: Map<String, ActivityTypeEntity>, between: Boolean): ActivityGroup {
    val chinese = AppLanguage.identifier.startsWith("zh")
    val affixes = tr("%@活动", "\u0001").split('\u0001')
    val ranks = rows.filter { it.type != null }.groupBy { it.type!!.displayName.lowercase() }
        .values.sortedByDescending { stops ->
            var until = Double.NEGATIVE_INFINITY
            stops.sumOf {
                val seconds = (it.end - maxOf(it.start, until)).coerceAtLeast(0.0)
                until = maxOf(until, it.end)
                seconds
            }
        }
    val legs = rows.mapNotNull { it.leg }
    val mode = legs.map { it.manualTypeRaw ?: it.typeRaw }.distinct().singleOrNull()
    val savedName = manual?.optString("name").orEmpty()
    val savedType = manual?.optString("type")?.ifBlank { null }
    val editedType = savedType?.let(types::get)
    val title = when {
        savedName.isNotEmpty() -> savedName
        editedType != null -> outing(editedType.displayName)
        ranks.isNotEmpty() -> outing(ranks.joinToString(if (chinese) "" else " & ") {
            var label = it.first().type!!.displayName
            if (affixes.size == 2) {
                val (prefix, suffix) = affixes
                while (label.length > prefix.length + suffix.length && prefix.length + suffix.length > 0 &&
                    label.startsWith(prefix, true) && label.endsWith(suffix, true)) {
                    label = label.drop(prefix.length).dropLast(suffix.length).trim()
                }
            }
            label
        })
        rows.any { it.stop != null } -> tr("出行")
        between -> tr("地点间出行")
        mode == TransportType.SLOW.raw -> outing(tr("步行"))
        mode == TransportType.BICYCLE.raw -> outing(tr("骑行"))
        else -> tr("出行")
    }
    val start = rows.first().start
    val end = rows.maxOf { it.end }
    val startDate = Date((start * 1000).roundToLong())
    val duration = formattedTimelineDuration((end - start).toLong())
    val distance = legs.takeIf { it.isNotEmpty() && it.all { leg -> leg.distance.isFinite() && leg.distance > 0 } }
        ?.sumOf { it.distance }?.let(::formattedTimelineDistance)
    return ActivityGroup(rows.map { it.item }, title, editedType ?: ranks.firstOrNull()?.first()?.type,
        listOfNotNull(duration, distance).joinToString(" · "),
        timelineTimeRangeText(startDate, Date((end * 1000).roundToLong()), startDate),
        rows.flatMap { it.stop?.let(::footprintPhotos).orEmpty() }.distinct(),
        rows.mapNotNull { row -> row.type?.let { row.item.id to it } }.toMap(), savedName, savedType)
}

internal val activityOrder = compareBy<TimelineItem>({ it.startTime }, { it.id })

// Same continuity, confirmed return and manual boundary rules as LifeEventEngine.
internal fun activityDay(
    source: List<TimelineItem>, places: List<PlaceEntity>, activities: List<ActivityTypeEntity>,
    edits: String
): ActivityDay {
    val items = source.sortedWith(activityOrder)
    val byPlace = places.associateBy { it.placeID }
    val types = activities.associateBy { it.name } + activities.associateBy { it.id }
    val rows = items.map { Segment(it, byPlace, types) }
    val settings = JSONObject(edits)
    val groups = settings.optJSONArray("groups") ?: JSONArray()
    val blocked = settings.optJSONArray("ungrouped")?.ids().orEmpty().toSet()
    val manual = mutableMapOf<String, ActivityGroup>()
    val indices = items.mapIndexed { i, item -> item.id to i }.toMap()
    for (i in 0 until groups.length()) {
        val group = groups.getJSONObject(i)
        val ids = group.members()
        val positions = ids.mapNotNull(indices::get)
        if (positions.isEmpty()) continue
        if (!group.optBoolean("edited") && (positions.size != ids.size ||
                positions != (positions.first()..positions.last()).toList())) continue
        val value = groupOf(positions.sorted().map(rows::get), group, types, false)
        value.members.forEach { manual[it.id] = value }
    }
    val result = manual.toMutableMap()
    val tolerance = AppConfig.TRANSPORT_ADJACENCY_TOLERANCE
    val handoff = AppConfig.TRANSPORT_MAX_GAP_THRESHOLD
    rows.zipWithNext().forEach { (a, b) ->
        val overlap = a.end - b.start
        if (a.invalid || b.invalid || (a.stop == null) == (b.stop == null) || overlap <= 0 || !a.meets(b)) return@forEach
        val end = a.observedEnd
        if (a.arrival != null && overlap <= handoff && end != null && end > a.start && end <= b.start) {
            a.end = end
        } else if (overlap <= tolerance) {
            if (a.leg != null && b.start > a.start) a.end = b.start
            if (b.leg != null && a.end < b.end) b.start = a.end
        }
    }
    var furthest: Segment? = null
    for (row in rows) {
        if (row.duration <= 0) continue
        val prior = furthest
        if (prior != null && row.start < prior.end) {
            prior.invalid = true
            row.invalid = true
        }
        if (prior == null || row.end > prior.end) furthest = row
    }
    var leg = 0
    val visits = mutableMapOf<String, Pair<Int, Int>>()
    val returns = mutableListOf<Pair<Int, Int>>()
    rows.forEachIndexed { i, row ->
        if (row.invalid || row.item.id in manual || row.item.id in blocked) {
            visits.clear()
        } else {
            if (row.leg != null) leg++
            row.place?.let {
                val previous = visits.put(it.placeID, i to leg)
                if (previous != null && previous.second < leg) returns.add(previous.first to i)
            }
        }
    }
    // Keep the outer outing for nested returns. Resolve crossing returns by stay duration.
    val outer = mutableListOf<Pair<Int, Int>>()
    for ((from, to) in returns.sortedBy { it.first }) {
        val prior = outer.lastOrNull()
        if (prior != null && from < prior.second) {
            if (to <= prior.second || maxOf(rows[from].duration, rows[to].duration) <=
                maxOf(rows[prior.first].duration, rows[prior.second].duration)) continue
            outer.removeAt(outer.lastIndex)
        }
        outer.add(from to to)
    }
    for ((from, to) in outer) {
        rows[from].anchor = true
        rows[to].anchor = true
    }
    val members = mutableListOf<Segment>()
    var origin: Segment? = null
    var tentativeStart: Int? = null
    fun close(destination: Segment?) {
        val same = origin != null && destination != null && origin?.place?.placeID == destination.place?.placeID
        val closed = origin != null && destination != null && (tentativeStart == null || same)
        // Only the suffix after a weak link depends on a confirmed return.
        if (!same) tentativeStart?.let { members.subList(it, members.size).clear() }
        val first = members.indexOfFirst { it.leg != null }
        if (first >= 0) {
            val part = if (same) members else members.subList(first, members.indexOfLast { it.leg != null } + 1)
            val primary = part.any { it.stop != null && (it.type != null ||
                (it.duration >= AppConfig.STAY_DURATION_THRESHOLD && (!it.stop.placeID.isNullOrBlank() ||
                    !it.stop.address.isNullOrBlank() && it.stop.address !in MainViewModel.UNRESOLVED_ADDRESSES))) }
            if (part.size > 1 && (closed || primary)) {
                val group = groupOf(part, null, types, closed && !same)
                group.members.forEach { result[it.id] = group }
            }
        }
        members.clear()
        tentativeStart = null
    }
    var previous: Segment? = null
    for (row in rows) {
        val a = previous
        if (row.item.id in manual || row.item.id in blocked || row.invalid) {
            close(null)
            previous = null
            origin = null
            continue
        }
        if (a != null && row.start - a.end > tolerance) {
            val gap = row.start - a.end
            val reachable = gap * AppConfig.WALKING_IMPOSSIBLE_SPEED / 3.6
            val radius = AppConfig.GAP_FILLING_MAX_DISTANCE
            val linked = a.meets(row)
            val adjacent = (a.anchor && row.leg != null || row.anchor && a.leg != null) && linked
            val stable = (a.stop != null && row.departure != null || a.arrival != null && row.stop != null) && linked
            when {
                adjacent || gap <= handoff && stable -> Unit
                a.stop != null && row.stop != null && gap <= AppConfig.SHORT_GAP_THRESHOLD &&
                    a.meets(row, minOf(radius, reachable)) -> Unit
                gap <= AppConfig.TRANSPORT_MERGE_GAP_TOLERANCE && linked -> Unit
                origin != null && members.isNotEmpty() && gap <= AppConfig.TRANSPORT_MERGE_GAP_TOLERANCE &&
                    (a.stop != null || row.stop != null) &&
                    a.meets(row, minOf(radius * 2, reachable)) -> tentativeStart = tentativeStart ?: members.size
                else -> { close(null); origin = null }
            }
        }
        if (row.anchor) {
            close(row)
            origin = row
        } else members.add(row)
        previous = row
    }
    close(null)
    return ActivityDay(items, result, edits, activities, true, places)
}
