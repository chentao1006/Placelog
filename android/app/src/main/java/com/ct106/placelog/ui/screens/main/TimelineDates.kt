package com.ct106.placelog.ui.screens.main

import com.ct106.placelog.AppLanguage
import com.ct106.placelog.tr
import java.util.Calendar
import java.util.Date

internal fun normalizeTimelineDate(date: Date): Date = Calendar.getInstance().apply {
    time = date
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.time

internal fun isSameDay(d1: Date, d2: Date): Boolean {
    val c1 = Calendar.getInstance().apply { time = d1 }
    val c2 = Calendar.getInstance().apply { time = d2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) && c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

private fun dayOffset(offset: Int): Date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }.time

private fun isRelativeDay(date: Date): Boolean =
    (-2..1).any { isSameDay(date, dayOffset(it)) }

/** iOS timelineDateTitle(for:). */
internal fun timelineDateTitle(date: Date): String {
    return when {
        isSameDay(date, Date()) -> tr("今天")
        isSameDay(date, dayOffset(-1)) -> tr("昨天")
        isSameDay(date, dayOffset(1)) -> tr("明天")
        isSameDay(date, dayOffset(-2)) -> tr("前天")
        else -> {
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val displayYear = Calendar.getInstance().apply { time = date }.get(Calendar.YEAR)
            if (currentYear == displayYear) AppLanguage.dateFormat("MMMd").format(date)
            else AppLanguage.dateFormat("yMMMd").format(date)
        }
    }
}

internal fun weekdayText(date: Date): String = AppLanguage.dateFormat("EEEE").format(date)

/** iOS timelineDateSecondaryTitle(for:): relative days add the date, others the weekday. */
internal fun timelineDateSecondaryTitle(date: Date): String {
    if (!isRelativeDay(date)) return weekdayText(date)
    val sameYear = Calendar.getInstance().get(Calendar.YEAR) == Calendar.getInstance().apply { time = date }.get(Calendar.YEAR)
    val dateText = AppLanguage.dateFormat(if (sameYear) "MMMd" else "yMMMd").format(date)
    return "$dateText ${weekdayText(date)}"
}

/** iOS formattedTimelineDuration. */
internal fun formattedTimelineDuration(seconds: Long): String {
    val totalMinutes = maxOf(1L, seconds / 60)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) tr("%@ 小时 %@ 分钟", hours, minutes) else tr("%@ 分钟", minutes)
}

/** iOS formattedTimelineDistance. */
internal fun formattedTimelineDistance(meters: Double): String =
    if (meters >= 1_000) tr("%.1f 公里", meters / 1_000) else tr("%@ 米", Math.round(meters))
