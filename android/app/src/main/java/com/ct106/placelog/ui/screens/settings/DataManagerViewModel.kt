package com.ct106.placelog.ui.screens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ct106.placelog.PlacelogApp
import com.ct106.placelog.RawDeletionPeriod
import com.ct106.placelog.tr
import com.ct106.placelog.data.location.RawLocationStore
import com.ct106.placelog.service.PersistentTimelineBuilder
import com.aptabase.Aptabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

class DataManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val db = PlacelogApp.instance.database
    private val rawStore = RawLocationStore.getInstance(application)
    
    private val backupService = com.ct106.placelog.service.BackupService(application, db)
    
    private val _todayPointsCount = MutableStateFlow(0)
    val todayPointsCount: StateFlow<Int> = _todayPointsCount

    private val _importResult = MutableStateFlow<String?>(null)
    val importResult: StateFlow<String?> = _importResult

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing

    private val _rebuildProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val rebuildProgress: StateFlow<Pair<Int, Int>?> = _rebuildProgress
    private var rebuildJob: kotlinx.coroutines.Job? = null

    init {
        refreshTodayPoints()
    }

    fun refreshTodayPoints() {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                rawStore.getTotalPointsCount(Date())
            }
            _todayPointsCount.value = count
        }
    }

    fun importData(uri: android.net.Uri) {
        Aptabase.instance.trackEvent("data_import_started")
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val json = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { 
                        it.bufferedReader().readText()
                    } ?: ""
                }
                val report = backupService.restoreBackup(json)
                Aptabase.instance.trackEvent("data_import_completed")
                _importResult.value = tr("导入完成") + "\n" +
                    tr("• 足迹: 新增 %@, 跳过 %@", report.newFootprints, report.skippedFootprints) +
                    tr("\n• 交通: 新增 %@, 跳过 %@", report.newTransports, report.skippedTransports) +
                    tr("\n• 重要地点: 新增 %@, 跳过 %@", report.newPlacesUser, report.skippedPlacesUser) +
                    tr("\n• 其他地点: 新增 %@, 跳过 %@", report.newPlacesSystem, report.skippedPlacesSystem) +
                    tr("\n• 活动类型: 新增 %@", report.newActivityTypes)
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) { Aptabase.instance.trackEvent("data_import_failed") }
                _importResult.value = tr("导入失败：%@", e.message.orEmpty())
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun exportData(uri: android.net.Uri) {
        Aptabase.instance.trackEvent("data_export_started")
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val backup = backupService.generateBackup()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(backup) }
                        ?: error(tr("无法打开导出文件"))
                }
                Aptabase.instance.trackEvent("data_export_prepared")
                _importResult.value = tr("备份已导出。")
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) { Aptabase.instance.trackEvent("data_export_failed") }
                _importResult.value = tr("导出失败：%@", e.message.orEmpty())
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun exportRawLogs(uri: android.net.Uri) {
        Aptabase.instance.trackEvent("raw_logs_export_started")
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                withContext(Dispatchers.IO) {
                    val csv = rawStore.exportAllCsv()
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                        ?: error(tr("无法打开导出文件"))
                }
                Aptabase.instance.trackEvent("raw_logs_export_prepared")
                _importResult.value = tr("原始轨迹日志已导出。")
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) { Aptabase.instance.trackEvent("raw_logs_export_failed") }
                _importResult.value = tr("导出失败：%@", e.message.orEmpty())
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun deleteHistoricalRawLogs(period: RawDeletionPeriod) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val deleted = withContext(Dispatchers.IO) {
                    rawStore.deleteBefore(period.cutoffMillis())
                }
                _importResult.value = if (deleted == 0) {
                    tr("没有 %@ 的原始轨迹可删除。", period.label)
                } else {
                    tr("已删除 %@ 天 %@ 的原始轨迹。", deleted, period.label)
                }
            } catch (error: Exception) {
                _importResult.value = tr("删除原始轨迹失败：%@", error.message ?: tr("未知错误"))
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun clearImportResult() {
        _importResult.value = null
    }

    fun rebuildAllTimelines() {
        if (rebuildJob?.isActive == true) return
        Aptabase.instance.trackEvent("timeline_rebuilt")
        rebuildJob = viewModelScope.launch {
            val dates = withContext(Dispatchers.IO) { rawStore.getAvailableDates().sorted() }
            if (dates.isEmpty()) {
                _importResult.value = tr("没有可用于重建的原始轨迹。")
                return@launch
            }
            _isProcessing.value = true
            try {
                val builder = PersistentTimelineBuilder(getApplication())
                dates.forEachIndexed { index, date ->
                    _rebuildProgress.value = (index + 1) to dates.size
                    builder.rebuildDay(date)
                }
                _importResult.value = tr("已根据 %@ 天原始轨迹重建时间线；手动修改与已确认记录已保留。", dates.size)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _importResult.value = tr("重建失败：%@", error.message ?: tr("未知错误"))
            } finally {
                _rebuildProgress.value = null
                _isProcessing.value = false
            }
        }
    }

    fun cancelRebuildAllTimelines() {
        rebuildJob?.cancel()
        rebuildJob = null
        _rebuildProgress.value = null
        _isProcessing.value = false
    }

    fun clearAllData() {
        Aptabase.instance.trackEvent("data_clear_requested")
        viewModelScope.launch {
            _isProcessing.value = true
            withContext(Dispatchers.IO) {
                db.footprintDao().deleteAll()
                db.placeDao().deleteAll()
                db.futureTripDao().deleteAll() // purge rows left by the retired future-trip feature
                db.transportRecordDao().deleteAll()
                db.transportManualSelectionDao().deleteAll()
                db.dailyInsightDao().deleteAll()
                db.activityTypeDao().deleteAll()
                rawStore.clearAll()
            }
            Aptabase.instance.trackEvent("data_cleared")
            _isProcessing.value = false
        }
    }
}
