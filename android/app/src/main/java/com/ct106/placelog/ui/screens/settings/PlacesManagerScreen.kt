@file:Suppress("DEPRECATION")

package com.ct106.placelog.ui.screens.settings

import com.ct106.placelog.ui.screens.map.clearPlacelogOverlays
import com.ct106.placelog.ui.screens.map.createPlacelogMapView
import androidx.compose.foundation.background
import com.ct106.placelog.AppConfig
import com.ct106.placelog.AppLanguage
import com.ct106.placelog.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ct106.placelog.data.db.entity.PlaceEntity
import com.ct106.placelog.service.GeocodeService
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesManagerScreen(
    onBack: () -> Unit,
    openAddOnLaunch: Boolean = false,
    viewModel: PlacesViewModel = viewModel()
) {
    val homes by viewModel.homes.collectAsState()
    val otherPlaces by viewModel.otherImportantPlaces.collectAsState()
    var placeToDelete by remember { mutableStateOf<PlaceEntity?>(null) }
    var editingPlace by remember { mutableStateOf<PlaceEntity?>(null) }
    var editingNewHome by remember { mutableStateOf(false) }
    var showingAddDialog by remember { mutableStateOf(openAddOnLaunch) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("重要地点"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("返回"))
                    }
                },
                actions = {
                    IconButton(onClick = { showingAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = tr("添加"))
                    }
                }
            )
        }
    ) { padding ->
        // iOS PlacesManagerView：家始终排在最前；尚未设置时显示“家 · 未设置”占位行。
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    tr("个性化设置“重要地点”能让系统更好地理解您的生活重心（如家、办公室），助您更高效、有序地管理和筛选每日足迹。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                    modifier = Modifier.padding(16.dp)
                )
            }
            if (homes.isEmpty()) {
                item {
                    HomePlaceholderRow(onClick = { editingNewHome = true })
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            } else {
                items(homes, key = { it.placeID }) { home ->
                    PlaceRow(home, onClick = { editingPlace = home }, onDelete = null)
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            items(otherPlaces, key = { it.placeID }) { place ->
                PlaceRow(
                    place,
                    onClick = { editingPlace = place },
                    onDelete = { placeToDelete = place }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    if (showingAddDialog) {
        PlaceEditorDialog(
            place = null,
            onDismiss = { showingAddDialog = false },
            onSave = { name, address, lat, lon, radius ->
                viewModel.savePlace(null, name, address, lat, lon, radius)
                showingAddDialog = false
            }
        )
    }

    if (editingNewHome) {
        HomePlaceEditorDialog(onDismiss = { editingNewHome = false }, viewModel = viewModel)
    }

    if (editingPlace != null) {
        PlaceEditorDialog(
            place = editingPlace,
            onDismiss = { editingPlace = null },
            onSave = { name, address, lat, lon, radius ->
                viewModel.savePlace(editingPlace!!.placeID, name, address, lat, lon, radius)
                editingPlace = null
            }
        )
    }

    if (placeToDelete != null) {
        AlertDialog(
            onDismissRequest = { placeToDelete = null },
            title = { Text(tr("确认删除")) },
            text = { Text(tr("确定要删除“%@”吗？此操作不可撤销。", AppLanguage.placeLabel(placeToDelete!!.name))) },
            confirmButton = {
                Button(onClick = {
                    viewModel.deletePlace(placeToDelete!!)
                    placeToDelete = null
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text(tr("删除"))
                }
            },
            dismissButton = {
                TextButton(onClick = { placeToDelete = null }) {
                    Text(tr("取消"))
                }
            }
        )
    }
}

@Composable
fun PlaceRow(place: PlaceEntity, onClick: () -> Unit, onDelete: (() -> Unit)?) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(AppLanguage.placeLabel(place.name), fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text("${place.address ?: tr("未知地址")} (${place.radius.toInt()}m)", maxLines = 1, fontSize = 12.sp) },
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = importantPlaceIcon(place.name),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        trailingContent = onDelete?.let { delete ->
            {
                IconButton(onClick = delete) {
                    Icon(Icons.Default.Delete, contentDescription = tr("删除"), tint = MaterialTheme.colorScheme.error.copy(alpha = 0.3f), modifier = Modifier.size(20.dp))
                }
            }
        }
    )
}

/** 对应 iOS `importantIcon(for:)`；同时识别各语言下保存的预置名称。 */
private fun importantPlaceIcon(name: String) = when {
    name in AppLanguage.homePlaceNames -> Icons.Default.Home
    name == "工作" || AppLanguage.placeLabel(name) == tr("公司") -> Icons.Default.Business
    AppLanguage.placeLabel(name) == tr("学校") -> Icons.Default.School
    else -> Icons.Default.Place
}

/** iOS `placeRow(nil)`：尚未设置家时的占位行，点按后在当前位置新建家。 */
@Composable
private fun HomePlaceholderRow(onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(tr("家"), fontWeight = FontWeight.SemiBold) },
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("未设置"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
            }
        }
    )
}

/** iOS `EditPlaceSheet(newHomeAt:)`：名称锁定为“家”，以当前位置和默认半径新建。供重要地点页与首次引导提示共用。 */
@Composable
fun HomePlaceEditorDialog(onDismiss: () -> Unit, viewModel: PlacesViewModel = viewModel()) {
    PlaceEditorDialog(
        place = null,
        locksHomeName = true,
        onDismiss = onDismiss,
        onSave = { _, address, lat, lon, radius ->
            viewModel.savePlace(null, "家", address, lat, lon, radius)
            onDismiss()
        },
        viewModel = viewModel
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaceEditorDialog(
    place: PlaceEntity?,
    /** iOS `locksHomeName`：编辑或新建“家”时名称固定，不显示名称输入框。 */
    locksHomeName: Boolean = place?.isHome == true,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Double, Float) -> Unit,
    viewModel: PlacesViewModel = viewModel()
) {
    var name by remember { mutableStateOf(place?.name ?: if (locksHomeName) "家" else "") }
    var address by remember { mutableStateOf(place?.address ?: "") }
    val currentLocation by viewModel.currentLocation.collectAsState()
    var lat by remember { mutableDoubleStateOf(place?.latitude ?: currentLocation?.first ?: 39.90923) }
    var lon by remember { mutableDoubleStateOf(place?.longitude ?: currentLocation?.second ?: 116.397428) }
    var radius by remember { mutableFloatStateOf(place?.radius ?: AppConfig.NEW_IMPORTANT_PLACE_RADIUS) }
    var searchQuery by remember { mutableStateOf("") }

    // 如果是新地点且定位成功，自动定位到当前位置
    LaunchedEffect(currentLocation) {
        if (place == null && currentLocation != null && lat == 39.90923 && lon == 116.397428) {
            currentLocation?.let {
                lat = it.first
                lon = it.second
            }
        }
    }

    val isDark = androidx.compose.foundation.isSystemInDarkTheme()
    val primaryColor = MaterialTheme.colorScheme.primary.toArgb()
    val coroutineScope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss, 
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text(if (place == null) tr("添加重要地点") else tr("编辑地点"), fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = tr("取消")) }
                    },
                    actions = {
                        TextButton(
                            onClick = { onSave(name, address, lat, lon, radius) },
                            enabled = name.isNotBlank()
                        ) {
                            Text(tr("完成"), fontWeight = FontWeight.Bold)
                        }
                    }
                )

                // 1. 地图区域：固定不滚动，放置在顶层 Column 中，彻底解决手势冲突
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp) // 再次增加高度，方便操作
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            factory = { ctx ->
                                createPlacelogMapView(ctx).apply {
                                    onResume()
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        ) { view ->
                            val amap = view.map
                            amap.mapType = if (isDark) com.tencent.tencentmap.mapsdk.maps.TencentMap.MAP_TYPE_DARK else com.tencent.tencentmap.mapsdk.maps.TencentMap.MAP_TYPE_NORMAL
                            amap.uiSettings.isZoomControlsEnabled = false
                            
                            val center = com.tencent.tencentmap.mapsdk.maps.model.LatLng(lat, lon)
                            
                            // 仅当经纬度发生显著变化（非平移产生）时才从代码侧移动相机（如初始化）
                            val currentTarget = amap.cameraPosition.target
                            if (Math.abs(currentTarget.latitude - lat) > 0.000001 || Math.abs(currentTarget.longitude - lon) > 0.000001) {
                                amap.moveCamera(com.tencent.tencentmap.mapsdk.maps.CameraUpdateFactory.newLatLngZoom(center, 15f))
                            }
                            
                            amap.clearPlacelogOverlays()
                            // 移除 Marker，因为现在以中心十字准星为准
                            amap.addCircle(
                                com.tencent.tencentmap.mapsdk.maps.model.CircleOptions()
                                    .center(amap.cameraPosition.target) // 圆心始终随地图中心移动
                                    .radius(radius.toDouble())
                                    .fillColor(primaryColor and 0x22FFFFFF)
                                    .strokeColor(primaryColor)
                                    .strokeWidth(2f)
                            )
                            
                            // 平移地图即定坐标
                            view.setCameraListener(object : com.tencent.tencentmap.mapsdk.maps.TencentMap.OnCameraChangeListener {
                                override fun onCameraChange(pos: com.tencent.tencentmap.mapsdk.maps.model.CameraPosition) = Unit
                                override fun onCameraChangeFinished(pos: com.tencent.tencentmap.mapsdk.maps.model.CameraPosition) {
                                    lat = pos.target.latitude
                                    lon = pos.target.longitude
                                    coroutineScope.launch {
                                        GeocodeService.shared.reverseGeocode(lat, lon)?.let { address = it }
                                    }
                                }
                            })
                        }
                        
                        // 中心指示标
                        Icon(
                            Icons.Default.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.align(Alignment.Center).size(24.dp).alpha(0.5f),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        
                        // 搜索栏
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                                .align(Alignment.TopCenter),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(8.dp),
                            shadowElevation = 4.dp
                        ) {
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(tr("搜索地点"), fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    disabledContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Search
                                ),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                    onSearch = {
                                        if (searchQuery.isNotBlank()) {
                                            coroutineScope.launch {
                                                GeocodeService.shared.searchNearby(searchQuery, lat, lon).firstOrNull()?.let { poi ->
                                                    lat = poi.latitude
                                                    lon = poi.longitude
                                                    address = poi.address
                                                    if (name.isBlank()) name = poi.name
                                                }
                                            }
                                        }
                                    }
                                )
                            )
                        }
                    }
                }

                // 2. 表单区域：放置在带滚动的 Column 中
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        if (locksHomeName) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("地点名称"), style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.weight(1f))
                                Text(tr("家"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text(tr("地点名称")) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                        }

                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(tr("详细地址 (可选)")) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(tr("感知半径"), style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.weight(1f))
                                Text(tr("%@ 米", radius.toInt()), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(
                                value = radius,
                                onValueChange = { radius = it },
                                valueRange = 20f..500f,
                                steps = 23
                            )
                            Text(
                                tr("进入该范围内时自动识别为此地点"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray
                            )
                        }
                        
                        Text(
                            tr("坐标: %@, %@", String.format("%.6f", lat), String.format("%.6f", lon)),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray,
                            modifier = Modifier.alpha(0.5f)
                        )
                        
                        Spacer(Modifier.height(40.dp))
                    }
                }
            }
        }
    }
}
