package com.ct106.placelog

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.ct106.placelog.data.db.AppDatabase
import com.ct106.placelog.data.prefs.AppPreferences
import com.ct106.placelog.service.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.aptabase.Aptabase
import com.aptabase.InitOptions

class PlacelogApp : Application() {

    companion object {
        lateinit var instance: PlacelogApp
            private set
    }

    // 延迟初始化数据库（避免在 Application.onCreate 卡主线程）
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferences: AppPreferences by lazy { AppPreferences(this) }

    /** Process-lifetime scope for startup work that must stay off the main thread. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        
        // Initialize Aptabase Analytics
        Aptabase.instance.initialize(this, AppConfig.APTABASE_APP_KEY, InitOptions(AppConfig.APTABASE_HOST))
        Aptabase.instance.trackEvent("app_started")
        
        com.tencent.tencentmap.mapsdk.maps.TencentMapInitializer.setAgreePrivacy(true)
        com.tencent.map.geolocation.TencentLocationManager.setUserAgreePrivacy(true)
        
        createNotificationChannels()

        // 主屏小组件：仅在已放置小组件时保持 15 分钟周期刷新
        com.ct106.placelog.widget.FootprintWidgetUpdater.ensureScheduled(this)
        
        // 调度每日任务
        appScope.launch {
            val hour = preferences.notificationHour.first()
            val minute = preferences.notificationMinute.first()
            if (preferences.isDailyNotificationEnabled.first()) {
                com.ct106.placelog.service.DailySummaryWorker.schedule(this@PlacelogApp, hour, minute)
            }
            if (preferences.isPastMemoriesNotificationEnabled.first()) {
                com.ct106.placelog.service.PastMemoriesWorker.schedule(this@PlacelogApp)
            }
            // Retired future-trip reminders: WorkManager tags every request with its
            // worker's class name, so this clears anything older versions enqueued.
            androidx.work.WorkManager.getInstance(this@PlacelogApp)
                .cancelAllWorkByTag("com.ct106.placelog.service.FutureTripReminderWorker")
        }

        // Parse the bundled trip city catalog once in the background so the
        // first trip city search never reads and decodes it on the main thread.
        appScope.launch(Dispatchers.Default) { AppConfig.TRIP_MAJOR_CITIES }
    }

    private fun createNotificationChannels() {
        val notificationManager = getSystemService(NotificationManager::class.java)

        // 位置追踪常驻通知频道
        notificationManager.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_TRACKING,
                tr("位置记录"),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = tr("正在后台记录您的足迹")
                setShowBadge(false)
            }
        )

        // 每日足迹摘要推送频道
        notificationManager.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_DAILY_SUMMARY,
                tr("每日足迹汇总"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = tr("每天晚上推送今日足迹回顾")
            }
        )

        // 往年今日沿用旧频道 ID，保留用户已有的系统通知设置。
        notificationManager.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_PAST_MEMORIES,
                tr("往年今日提醒"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = tr("重温多年前的今天曾停留过的地方")
            }
        )

        notificationManager.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_NEW_PLACE,
                tr("新地点足迹提醒"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = tr("在新地点生成足迹时提醒您选择活动类型")
            }
        )

    }
}
