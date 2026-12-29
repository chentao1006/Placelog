package com.ct106.placelog

import android.content.Context
import android.net.ConnectivityManager
import com.aptabase.Aptabase
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Duration
import java.time.ZonedDateTime

internal object DailyForegroundReportGate {
    fun dayKey(now: ZonedDateTime): String = now.toLocalDate().toString()

    fun nextCheckDelay(now: ZonedDateTime): Long {
        val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        return Duration.between(now, midnight).toMillis().coerceIn(100, 60_000)
    }
}

internal object DailyForegroundAnalytics {
    suspend fun run(context: Context) {
        val prefs = context.getSharedPreferences("analytics", Context.MODE_PRIVATE)
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val key = if (BuildConfig.DEBUG) "lastForegroundDay.debug" else "lastForegroundDay.release"
        while (currentCoroutineContext().isActive) {
            val now = ZonedDateTime.now()
            val day = DailyForegroundReportGate.dayKey(now)
            if (prefs.getString(key, null) != day && connectivity.activeNetwork != null) {
                Aptabase.instance.trackEvent("daily_heartbeat")
                // This SDK offers no delivery callback. Wait for a network before
                // sending, and do not fabricate duplicate events on resume.
                prefs.edit().putString(key, day).apply()
            }
            delay(DailyForegroundReportGate.nextCheckDelay(now))
        }
    }
}
