package com.ct106.placelog.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ct106.placelog.AppLanguage
import com.ct106.placelog.tr
import com.ct106.placelog.viewmodel.MainViewModel
import com.ct106.placelog.ui.screens.main.TimelinePage
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyTimelineScreen(
    date: Date,
    onBack: () -> Unit,
    onNavigateToDetail: (String) -> Unit,
    onNavigateToMap: (Date) -> Unit,
    onNavigateToRawPoints: (Date) -> Unit,
    viewModel: MainViewModel = viewModel()
) {
    val activityTypes by viewModel.activityTypes.collectAsState()
    val allPlaces by viewModel.allPlaces.collectAsState()
    
    val isDark = isSystemInDarkTheme()
    val bgColor = if (isDark) Color.Black else Color(0xFFF2F2F7)
    
    val dateTitle = AppLanguage.dateFormat("yMMMd").format(date)
    var showRebuildConfirm by remember { mutableStateOf(false) }

    if (showRebuildConfirm) {
        AlertDialog(
            onDismissRequest = { showRebuildConfirm = false },
            title = { Text(tr("重新生成本日数据")) },
            text = { Text(tr("确定要重新生成这一天的足迹和交通吗？这会覆盖已有的候选数据。")) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.rebuildTimeline(date)
                    showRebuildConfirm = false
                }) { Text(tr("确定"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showRebuildConfirm = false }) { Text(tr("取消")) }
            }
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(dateTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"))
                    }
                },
                actions = {
                    var showMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = tr("更多"))
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(tr("查看所有轨迹点")) },
                                onClick = {
                                    showMenu = false
                                    onNavigateToRawPoints(date)
                                },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, null) }
                            )
                            DropdownMenuItem(
                                text = { Text(tr("重新生成本日数据")) },
                                onClick = {
                                    showMenu = false
                                    showRebuildConfirm = true
                                },
                                leadingIcon = { Icon(Icons.Default.Refresh, null) }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { padding ->
        Box(modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        bgColor,
                        com.ct106.placelog.ui.theme.DfkAccent.copy(alpha = 0.1f)
                    )
                )
            )
            .padding(padding)
        ) {
            TimelinePage(
                date = date,
                viewModel = viewModel,
                activityTypes = activityTypes,
                allPlaces = allPlaces,
                onItemClick = onNavigateToDetail
            )
        }
    }
}
