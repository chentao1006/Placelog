package com.ct106.placelog.ui.share

import com.aptabase.Aptabase
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.ct106.placelog.tr
import kotlinx.coroutines.launch

/** Shared native export sheet for every route source; encoding stays in [RouteVideoExporter]. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun RouteVideoExportSheet(route: List<GeoPoint>, title: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var aspect by remember { mutableStateOf(RouteVideoAspect.PORTRAIT) }
    var theme by remember { mutableStateOf(RouteVideoTheme.DARK) }
    var cameraMode by remember { mutableStateOf(RouteVideoCameraMode.OVERVIEW) }
    var exporting by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = { if (!exporting) onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("导出路线视频"), style = MaterialTheme.typography.titleLarge)
            Text(tr("路线将在设备本地生成，可直接分享到其它应用。"), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr("画幅"), style = MaterialTheme.typography.labelLarge)
            RouteVideoAspect.entries.forEach { option ->
                FilterChip(selected = aspect == option, onClick = { aspect = option }, label = { Text(option.label) })
            }
            Text(tr("地图主题"), style = MaterialTheme.typography.labelLarge)
            RouteVideoTheme.entries.forEach { option ->
                FilterChip(selected = theme == option, onClick = { theme = option }, label = { Text(option.label) })
            }
            Text(tr("镜头"), style = MaterialTheme.typography.labelLarge)
            RouteVideoCameraMode.entries.forEach { option ->
                FilterChip(selected = cameraMode == option, onClick = { cameraMode = option }, label = { Text(option.label) })
            }
            Button(
                onClick = {
                    Aptabase.instance.trackEvent("route_video_export_started")
                    exporting = true
                    scope.launch {
                        val video = RouteVideoExporter.export(
                            context.applicationContext,
                            route,
                            title,
                            RouteVideoExportOptions(aspect, theme, cameraMode)
                        )
                        exporting = false
                        if (video == null) {
                            Aptabase.instance.trackEvent("route_video_export_failed")
                            Toast.makeText(context, tr("路线视频生成失败，请稍后重试"), Toast.LENGTH_SHORT).show()
                        } else {
                            Aptabase.instance.trackEvent("route_video_export_completed")
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", video)
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }, tr("分享视频")))
                            onDismiss()
                        }
                    }
                },
                enabled = !exporting,
                modifier = Modifier.fillMaxWidth()
            ) { if (exporting) CircularProgressIndicator() else Text(tr("生成视频")) }
            Spacer(Modifier.height(12.dp))
        }
    }
}
