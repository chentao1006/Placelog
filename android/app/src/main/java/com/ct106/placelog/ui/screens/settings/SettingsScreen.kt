package com.ct106.placelog.ui.screens.settings

import android.app.TimePickerDialog
import com.ct106.placelog.tr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

import com.ct106.placelog.ui.components.*
import com.ct106.placelog.AppLanguage
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    /** Null when Settings is a root tab (iOS MainTabView → 设置). */
    onBack: (() -> Unit)? = null,
    onNavigate: (String) -> Unit,
    viewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val isTrackingEnabled by viewModel.isTrackingEnabled.collectAsState()
    val locationAccuracyMode by viewModel.locationAccuracyMode.collectAsState()
    val isAiEnabled by viewModel.isAiEnabled.collectAsState()
    val isDailyNotificationEnabled by viewModel.isDailyNotificationEnabled.collectAsState()
    val notificationHour by viewModel.notificationHour.collectAsState()
    val notificationMinute by viewModel.notificationMinute.collectAsState()
    val isHighlightNotificationEnabled by viewModel.isHighlightNotificationEnabled.collectAsState()
    val isPastMemoriesNotificationEnabled by viewModel.isPastMemoriesNotificationEnabled.collectAsState()
    val isLiveNotificationEnabled by viewModel.isLiveNotificationEnabled.collectAsState()
    
    val importantPlacesCount by viewModel.importantPlacesCount.collectAsState()
    val savedPlacesCount by viewModel.savedPlacesCount.collectAsState()
    val ignoredPlacesCount by viewModel.ignoredPlacesCount.collectAsState()
    val activitiesCount by viewModel.activitiesCount.collectAsState()
    val aiServiceType by viewModel.aiServiceType.collectAsState()
    
    val updateInfo by viewModel.updateInfo.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    
    val packageInfo = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (e: Exception) {
            null
        }
    }
    val versionName = packageInfo?.versionName ?: "1.0.0"
    val versionCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        packageInfo?.longVersionCode ?: 0L
    } else {
        @Suppress("DEPRECATION")
        packageInfo?.versionCode?.toLong() ?: 0L
    }
    var showNotificationSettingsAlert by remember { mutableStateOf(false) }
    var pendingNotificationEnableAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showAccuracyModeDialog by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingNotificationEnableAction
        pendingNotificationEnableAction = null
        if (granted) action?.invoke() else showNotificationSettingsAlert = true
    }
    val checkNotificationPermission = { onGranted: () -> Unit ->
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    context, android.Manifest.permission.POST_NOTIFICATIONS
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                onGranted()
            } else {
                pendingNotificationEnableAction = onGranted
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            onGranted()
        }
    }

    // iOS parity: if the system has notifications turned off, switch the in-app toggles off.
    // Use the hosting activity's lifecycle (see MainScreen: LocalLifecycleOwner may be absent under NavHost).
    val hostActivity = remember(context) { context.findHostActivity() }
    DisposableEffect(hostActivity) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val enabled = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
                if (!enabled) viewModel.disableNotificationTogglesForSystemDenial()
            }
        }
        hostActivity?.lifecycle?.addObserver(observer)
        if (hostActivity == null &&
            !androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
        ) {
            viewModel.disableNotificationTogglesForSystemDenial()
        }
        onDispose { hostActivity?.lifecycle?.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("设置"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"))
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            // ── 隐私与记录 ──────────────────────────────────────────
            item { SettingsHeader(tr("隐私与记录")) }
            item {
                SettingsToggleItem(
                    title = tr("开启定位记录"),
                    subtitle = tr("应用将自动记录您的行踪并在时间轴展示"),
                    checked = isTrackingEnabled,
                    onCheckedChange = { viewModel.setTrackingEnabled(it) }
                )
            }
            item {
                val currentMode = com.ct106.placelog.data.model.LocationAccuracyMode.fromId(locationAccuracyMode)
                ListItem(
                    modifier = Modifier.clickable { showAccuracyModeDialog = true },
                    headlineContent = { Text(tr("定位精度"), fontWeight = FontWeight.Medium) },
                    supportingContent = { Text(currentMode.description, fontSize = 12.sp) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(currentMode.title, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=0.3f),
                                modifier = Modifier.padding(start = 4.dp).size(20.dp)
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
            item {
                SettingsToggleItem(
                    title = tr("实时通知"),
                    subtitle = tr("在通知栏和锁屏显示当前足迹与交通"),
                    checked = isLiveNotificationEnabled,
                    onCheckedChange = { isEnabled ->
                        if (isEnabled) {
                            checkNotificationPermission {
                                viewModel.setLiveNotificationEnabled(true)
                            }
                        } else {
                            viewModel.setLiveNotificationEnabled(false)
                        }
                    }
                )
            }
            // ── 地点管理 ──────────────────────────────────────────────
            item { SettingsHeader(tr("地点管理")) }
            item {
                SettingsNavigationItem(
                    title = tr("重要地点"),
                    icon = Icons.Default.Place,
                    iconColor = Color(0xFFFF9500),
                    badge = importantPlacesCount.toString(),
                    onClick = { onNavigate("settings/places") }
                )
            }
            item {
                SettingsNavigationItem(
                    title = tr("已保存地点"),
                    icon = Icons.Default.History,
                    iconColor = Color(0xFF007AFF),
                    badge = savedPlacesCount.toString(),
                    onClick = { onNavigate("settings/saved_places") }
                )
            }
            item {
                SettingsNavigationItem(
                    title = tr("已忽略地点"),
                    icon = Icons.Default.LocationOff,
                    iconColor = Color.Gray,
                    badge = ignoredPlacesCount.toString(),
                    onClick = { onNavigate("settings/ignored_places") }
                )
            }
            item {
                SettingsNavigationItem(
                    title = tr("活动类型"),
                    icon = Icons.AutoMirrored.Filled.Label,
                    iconColor = Color(0xFF34C759),
                    badge = activitiesCount.toString(),
                    onClick = { onNavigate("settings/activities") }
                )
            }

            item {
                Box(
                    Modifier.clearAndSetSemantics {
                        contentDescription = "${tr("语言")}, ${AppLanguage.displayName}"
                        role = Role.Button
                        onClick(label = tr("在系统设置中更改 App 语言")) {
                            openAppLanguageSettings(context)
                            true
                        }
                    }
                ) {
                    SettingsNavigationItem(
                        title = tr("语言"),
                        icon = Icons.Default.Language,
                        badge = AppLanguage.displayName,
                        onClick = { openAppLanguageSettings(context) }
                    )
                }
            }

            // ── 推送通知 ──────────────────────────────────────────────
            item { SettingsHeader(tr("推送通知")) }
            item {
                SettingsToggleItem(
                    title = tr("每日足迹汇总"),
                    subtitle = tr("每日晚间为您推送当天的生活总结"),
                    checked = isDailyNotificationEnabled,
                    onCheckedChange = { isEnabled ->
                        if (isEnabled) {
                            checkNotificationPermission {
                                viewModel.setDailyNotificationEnabled(true)
                            }
                        } else {
                            viewModel.setDailyNotificationEnabled(false)
                        }
                    }
                )
            }
            if (isDailyNotificationEnabled) {
                item {
                    SettingsNavigationItem(
                        title = tr("通知时间"),
                        badge = String.format("%02d:%02d", notificationHour, notificationMinute),
                        onClick = {
                            TimePickerDialog(context, { _, hour, minute ->
                                viewModel.setNotificationTime(hour, minute)
                            }, notificationHour, notificationMinute, true).show()
                        }
                    )
                }
            }
            item {
                SettingsToggleItem(
                    title = tr("新地点足迹提醒"),
                    subtitle = tr("在新地点生成足迹时提醒选择活动类型"),
                    checked = isHighlightNotificationEnabled,
                    onCheckedChange = { isEnabled ->
                        if (isEnabled) {
                            checkNotificationPermission {
                                viewModel.setHighlightNotificationEnabled(true)
                            }
                        } else {
                            viewModel.setHighlightNotificationEnabled(false)
                        }
                    }
                )
            }
            item {
                SettingsToggleItem(
                    title = tr("往年今日提醒"),
                    subtitle = tr("重温多年前的今天你曾到访的地方"),
                    checked = isPastMemoriesNotificationEnabled,
                    onCheckedChange = { isEnabled ->
                        if (isEnabled) {
                            checkNotificationPermission {
                                viewModel.setPastMemoriesNotificationEnabled(true)
                            }
                        } else {
                            viewModel.setPastMemoriesNotificationEnabled(false)
                        }
                    }
                )
            }
            // ── 系统配置 ──────────────────────────────────────────────
            item { SettingsHeader(tr("系统配置")) }
            item {
                SettingsToggleItem(
                    title = tr("AI 智能辅助"),
                    subtitle = tr("使用 AI 辅助分析足迹并生成备注"),
                    checked = isAiEnabled,
                    onCheckedChange = { viewModel.setAiEnabled(it) }
                )
            }
            if (isAiEnabled) {
                item {
                    SettingsNavigationItem(
                        title = tr("AI 服务配置"),
                        badge = if (aiServiceType == "custom") tr("自定义") else tr("公共服务"),
                        onClick = { onNavigate("settings/ai") }
                    )
                }
            }
            item { SettingsFooter(tr("智能分析服务将根据您的地点历史自动建议标题。")) }
            item {
                SettingsNavigationItem(
                    title = tr("检查更新"),
                    badge = if (isCheckingUpdate) tr("正在检查...") else "v$versionName",
                    onClick = { if (!isCheckingUpdate) viewModel.checkUpdate() }
                )
            }

            // ── 数据管理 ──────────────────────────────────────────────
            item { SettingsHeader(tr("数据管理")) }
            item {
                SettingsNavigationItem(
                    title = tr("数据备份与清理"),
                    onClick = { onNavigate("settings/data") }
                )
            }

            // ── 关于 ──────────────────────────────────────────────────
            item { SettingsHeader(tr("关于")) }
            item {
                SettingsNavigationItem(
                    title = tr("作者主页"),
                    badge = "ct106.com",
                    onClick = { openUrl(context, "https://ct106.com") }
                )
            }
            item {
                SettingsNavigationItem(
                    title = tr("反馈建议"),
                    badge = "GitHub Issues",
                    onClick = { openUrl(context, "https://github.com/chentao1006/Placelog/issues") }
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { openStoreListing(context) },
                    headlineContent = {
                        Text(tr("给个好评"), fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = tr("Placelog") + " for Android",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=0.6f)
                    )
                    Text(
                        text = "Version $versionName (Build $versionCode)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=0.4f)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // ── 更新提示对话框 ──────────────────────────────────────────────
    if (updateInfo != null) {
        val info = updateInfo!!
        val isNew = viewModel.isNewVersionAvailable(info.versionCode)
        
        AlertDialog(
            onDismissRequest = { viewModel.clearUpdateInfo() },
            title = { Text(if (isNew) tr("发现新版本 %@", info.versionName) else tr("当前已是最新版本")) },
            text = {
                Column {
                    if (isNew) {
                        Text(info.releaseNotes)
                    } else {
                        Text(tr("您的应用已是最新。"))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = tr("当前版本: %@ (Build %@)\n最新版本: %@ (Build %@)", versionName, versionCode, info.versionName, info.versionCode),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (isNew) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        onClick = {
                            viewModel.startUpdate(info.downloadUrl, info.versionCode)
                            viewModel.clearUpdateInfo()
                        }
                    ) {
                        Text(tr("立即更新"))
                    }
                } else {
                    TextButton(onClick = { viewModel.clearUpdateInfo() }) {
                        Text(tr("好"))
                    }
                }
            },
            dismissButton = {
                if (isNew) {
                    TextButton(onClick = { viewModel.clearUpdateInfo() }) {
                        Text(tr("稍后"))
                    }
                }
            }
        )
    }

    if (showNotificationSettingsAlert) {
        AlertDialog(
            onDismissRequest = { showNotificationSettingsAlert = false },
            title = { Text(tr("需要通知权限")) },
            text = { Text(tr("您已在系统中关闭了应用的通知权限，为及时收到足迹汇总提醒，请前往系统设置中开启。")) },
            confirmButton = {
                Button(onClick = {
                    showNotificationSettingsAlert = false
                    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        val genericIntent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = android.net.Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(genericIntent)
                    }
                }) {
                    Text(tr("前往设置"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationSettingsAlert = false }) {
                    Text(tr("取消"))
                }
            }
        )
    }

    if (showAccuracyModeDialog) {
        AlertDialog(
            onDismissRequest = { showAccuracyModeDialog = false },
            title = { Text(tr("定位精度")) },
            text = {
                Column {
                    com.ct106.placelog.data.model.LocationAccuracyMode.values().forEach { mode ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setLocationAccuracyMode(mode.id)
                                    showAccuracyModeDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = mode.id == locationAccuracyMode,
                                onClick = {
                                    viewModel.setLocationAccuracyMode(mode.id)
                                    showAccuracyModeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(mode.title, style = MaterialTheme.typography.bodyLarge)
                                Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccuracyModeDialog = false }) {
                    Text(tr("取消"))
                }
            }
        )
    }
}

@Composable
private fun SettingsFooter(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}

private fun openUrl(context: android.content.Context, url: String) {
    try {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, tr("无法打开链接"), android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** 对应 iOS 设置中的「语言」入口：Android 13+ 打开本应用的语言设置，更早版本打开系统语言设置。 */
private fun openAppLanguageSettings(context: android.content.Context) {
    val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        android.content.Intent(
            android.provider.Settings.ACTION_APP_LOCALE_SETTINGS,
            android.net.Uri.fromParts("package", context.packageName, null)
        )
    } else {
        android.content.Intent(android.provider.Settings.ACTION_LOCALE_SETTINGS)
    }
    try {
        context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        try {
            context.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_LOCALE_SETTINGS)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}

/** 给个好评：优先打开应用商店详情页，失败时回退到 Google Play 网页。 */
private fun openStoreListing(context: android.content.Context) {
    val pkg = context.packageName
    try {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$pkg"))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        openUrl(context, "https://play.google.com/store/apps/details?id=$pkg")
    }
}

private tailrec fun android.content.Context.findHostActivity(): androidx.activity.ComponentActivity? = when (this) {
    is androidx.activity.ComponentActivity -> this
    is android.content.ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
