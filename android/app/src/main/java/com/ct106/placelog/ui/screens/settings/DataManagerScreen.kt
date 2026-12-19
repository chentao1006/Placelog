package com.ct106.placelog.ui.screens.settings

import androidx.compose.foundation.background
import com.ct106.placelog.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ct106.placelog.ui.components.*
import com.ct106.placelog.AppConfig
import com.ct106.placelog.RawDeletionPeriod

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataManagerScreen(
    onBack: () -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToRawPoints: () -> Unit,
    viewModel: DataManagerViewModel = viewModel()
) {
    val todayPoints by viewModel.todayPointsCount.collectAsState()
    val importResult by viewModel.importResult.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val rebuildProgress by viewModel.rebuildProgress.collectAsState()
    
    var showDeleteAlert by remember { mutableStateOf(false) }
    var showRebuildAlert by remember { mutableStateOf(false) }
    var rawDeletionPeriod by remember { mutableStateOf<RawDeletionPeriod?>(null) }

    // 文件选择器
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { viewModel.importData(it) }
    }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportData(it) }
    }
    val rawLogsExportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let { viewModel.exportRawLogs(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("数据操作"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"))
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
            ) {
                SettingsHeader(tr("备份与恢复"))
                SettingsNavigationItem(
                    title = tr("导出备份"),
                    icon = Icons.Default.FileUpload,
                    onClick = { exportLauncher.launch("placelog-backup-${java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())}.json") }
                )
                SettingsNavigationItem(
                    title = tr("导入数据"),
                    icon = Icons.Default.FileDownload,
                    onClick = { importLauncher.launch("application/json") }
                )

                SettingsHeader(tr("原始轨迹"))
                ListItem(
                    headlineContent = { Text(tr("今日记录点数")) },
                    trailingContent = { Text(tr("%@ 个", todayPoints), color = Color.Gray) },
                    leadingContent = { Icon(Icons.Default.MyLocation, contentDescription = null, tint = Color(0xFF34C759)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                SettingsNavigationItem(
                    title = tr("查看今日原始轨迹"),
                    icon = Icons.Default.Description,
                    onClick = onNavigateToRawPoints
                )
                SettingsNavigationItem(
                    title = tr("导出全部原始轨迹"),
                    icon = Icons.Default.FileUpload,
                    onClick = { rawLogsExportLauncher.launch("placelog-raw-locations-${java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())}.csv") }
                )
                SettingsNavigationItem(
                    title = tr("清理历史原始轨迹"),
                    icon = Icons.Default.DeleteOutline,
                    onClick = { rawDeletionPeriod = AppConfig.RAW_DELETION_PERIODS.firstOrNull() }
                )

                SettingsHeader(tr("回收站"))
                SettingsNavigationItem(
                    title = tr("足迹回收站"),
                    icon = Icons.Default.DeleteSweep,
                    onClick = onNavigateToRecycleBin
                )

                SettingsHeader(tr("数据维护"))
                SettingsNavigationItem(
                    title = tr("重建所有时间轴"),
                    icon = Icons.Default.Restore,
                    onClick = { showRebuildAlert = true }
                )

                SettingsHeader(tr("危险操作"))
                ListItem(
                    modifier = androidx.compose.ui.Modifier.clickable { showDeleteAlert = true },
                    headlineContent = { Text(tr("清空本地数据"), color = Color.Red, fontWeight = FontWeight.Bold) },
                    supportingContent = { Text(tr("彻底清空所有产生的足迹和自定义地点。")) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                
                Spacer(modifier = Modifier.height(32.dp))
            }

            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f)),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        rebuildProgress?.let { (current, total) ->
                            Spacer(Modifier.height(16.dp))
                            Text(tr("正在重建时间轴：%@ / %@", current, total), color = Color.White)
                            TextButton(onClick = viewModel::cancelRebuildAllTimelines) {
                                Text(tr("取消重建"), color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    if (importResult != null) {
        AlertDialog(
            onDismissRequest = { viewModel.clearImportResult() },
            title = { Text(tr("导入结果")) },
            text = { Text(importResult!!) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearImportResult() }) {
                    Text(tr("确定"))
                }
            }
        )
    }

    if (showDeleteAlert) {
        AlertDialog(
            onDismissRequest = { showDeleteAlert = false },
            title = { Text(tr("确认删除")) },
            text = { Text(tr("这将删除所有本地的足迹数据，操作不可逆！")) },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearAllData()
                    showDeleteAlert = false
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text(tr("删除"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAlert = false }) {
                    Text(tr("取消"))
                }
            }
        )
    }

    if (showRebuildAlert) {
        AlertDialog(
            onDismissRequest = { showRebuildAlert = false },
            title = { Text(tr("重建所有时间轴")) },
            text = { Text(tr("将根据全部原始轨迹重新生成足迹和自动交通记录。手动修改与已确认记录会保留，此过程可能需要较长时间。")) },
            confirmButton = {
                Button(onClick = {
                    showRebuildAlert = false
                    viewModel.rebuildAllTimelines()
                }) { Text(tr("开始重建")) }
            },
            dismissButton = { TextButton(onClick = { showRebuildAlert = false }) { Text(tr("取消")) } }
        )
    }

    rawDeletionPeriod?.let { selected ->
        AlertDialog(
            onDismissRequest = { rawDeletionPeriod = null },
            title = { Text(tr("清理历史原始轨迹")) },
            text = {
                Column {
                    Text(tr("只会删除原始定位文件，不会删除已经生成的足迹和行程。"))
                    Spacer(Modifier.height(12.dp))
                    AppConfig.RAW_DELETION_PERIODS.forEach { period ->
                        ListItem(
                            modifier = Modifier.clickable { rawDeletionPeriod = period },
                            headlineContent = { Text(period.label) },
                            trailingContent = {
                                RadioButton(selected = period == selected, onClick = { rawDeletionPeriod = period })
                            }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteHistoricalRawLogs(selected)
                    rawDeletionPeriod = null
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text(tr("删除")) }
            },
            dismissButton = { TextButton(onClick = { rawDeletionPeriod = null }) { Text(tr("取消")) } }
        )
    }
}
