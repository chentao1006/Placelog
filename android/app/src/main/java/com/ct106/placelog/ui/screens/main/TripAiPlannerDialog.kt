package com.ct106.placelog.ui.screens.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ct106.placelog.data.db.entity.HomeCityEntity
import com.ct106.placelog.tr
import kotlinx.coroutines.*

private class PlannerRow(val message: TripAiMessage, val preview: TripAiPreview?, val undoable: Boolean)
private class PendingRemoval(val row: PlannerRow, val count: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripAiPlannerDialog(
    tripID: String,
    title: String,
    home: HomeCityEntity?,
    draft: TripAiDraft,
    undo: TripAiUndo?,
    onChange: (TripAiDraft, TripAiUndo?) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<TripAiMessage>>(emptyList()) }
    var ready by remember { mutableStateOf(false) }
    var storageError by remember { mutableStateOf<String?>(null) }
    var clearing by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingRemoval?>(null) }
    var request by remember { mutableStateOf<Job?>(null) }
    var answer by remember { mutableStateOf("") }
    var composingPlan by remember { mutableStateOf(false) }
    var input by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var inputInitialized by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberLazyListState()
    var applyingID by remember { mutableStateOf<String?>(null) }
    val notices = remember { mutableStateMapOf<String, String>() }
    val busy = request != null
    val idle = !busy && applyingID == null

    LaunchedEffect(tripID) {
        try {
            messages = TripChatStore.load(tripID)
            if (!inputInitialized && messages.isEmpty()) {
                val initial = tr("帮我优化这个行程")
                input = TextFieldValue(initial, TextRange(0, initial.length))
            }
            inputInitialized = true
            ready = true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { storageError = tr("请稍后重试。") }
    }

    val rows by produceState(emptyList<PlannerRow>(), messages, draft, undo, home) {
        value = withContext(Dispatchers.Default) {
            val current = draft.ordered()
            messages.map { message ->
                PlannerRow(message, message.preview(current, home), undo?.id == message.id && undo.after == current)
            }
        }
    }
    LaunchedEffect(rows.size, busy) {
        if (rows.isNotEmpty()) scroll.scrollToItem(if (busy) rows.size else rows.lastIndex)
    }

    fun replaceHistory(next: List<TripAiMessage>) {
        messages = next
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                TripChatStore.save(tripID, next)
                storageError = null
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { storageError = tr("保存失败，请重试") }
        }
    }

    fun stop() {
        val active = request ?: return
        request = null
        active.cancel()
        replaceHistory(messages + TripAiMessage(false, answer, stopped = true))
    }

    fun send(text: String, retry: Boolean = false) {
        if (!ready || request != null || applyingID != null || text.isBlank()) return
        val history = if (retry) messages.dropLast(2) else messages
        val question = text.trim()
        val sent = history + TripAiMessage(true, question)
        if (!retry) input = TextFieldValue()
        answer = ""
        composingPlan = false
        replaceHistory(sent)
        request = scope.launch {
            val result = try {
                askTripPlanner(title, home, draft, history, question) { content, planning ->
                    if (isActive) {
                        answer = content
                        composingPlan = planning
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { TripAiMessage(false, answer, failed = true) }
            ensureActive()
            replaceHistory(sent + result)
            request = null
        }
    }

    fun apply(row: PlannerRow) {
        val message = row.message
        val preview = row.preview ?: return
        if (request != null || applyingID != null || !preview.applicable || preview.changes.isEmpty()) return
        applyingID = message.id
        notices.remove(message.id)
        scope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val after = message.applyTripPlan(draft, home, preview)
                    if (after == preview.base) return@withContext null
                    val updated = message.copy(after = after, appliedFrom = preview.base)
                    val history = messages.map { if (it.id == message.id) updated else it }
                    after to history
                }
                ensureActive()
                if (result == null) notices[message.id] = tr("当前行程无需调整。")
                else {
                    onChange(result.first, TripAiUndo(message.id, draft, result.first))
                    replaceHistory(result.second)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (missing: MissingPlace) {
                notices[message.id] = tr("未能恢复「%@」，本次未应用任何调整。", missing.place)
            } catch (_: Exception) {
                notices[message.id] = tr("请稍后重试。")
            } finally {
                applyingID = null
            }
        }
    }

    Dialog(
        onDismissRequest = { stop(); onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val focus = LocalFocusManager.current
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            topBar = {
                TopAppBar(
                    title = { Text(tr("智能优化行程"), style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = {
                        IconButton(onClick = { stop(); onDismiss() }) { Icon(Icons.Default.Close, tr("完成")) }
                    },
                    actions = {
                        IconButton(enabled = ready && idle && messages.isNotEmpty(), onClick = { clearing = true }) {
                            Icon(Icons.Default.DeleteOutline, tr("清空对话记录"))
                        }
                    }
                )
            },
            bottomBar = {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    storageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = input, onValueChange = { input = it }, enabled = ready,
                            modifier = Modifier.weight(1f), maxLines = 5, shape = RoundedCornerShape(22.dp),
                            placeholder = { Text(tr("输入你的偏好或要求")) }
                        )
                        FilledIconButton(
                            enabled = busy || (ready && idle && input.text.isNotBlank()),
                            onClick = {
                                if (busy) stop() else {
                                    focus.clearFocus()
                                    scope.launch {
                                        withFrameNanos { }
                                        if (input.composition == null) send(input.text)
                                    }
                                }
                            }
                        ) {
                            if (busy) Icon(Icons.Default.Stop, tr("停止生成"))
                            else Icon(Icons.Default.ArrowUpward, tr("发送"))
                        }
                    }
                    Text(tr("AI 建议仅供参考，出发前请再核实开放时间与交通信息。"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
        ) { padding ->
            LazyColumn(
                Modifier.fillMaxSize().padding(padding), state = scroll,
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (ready && messages.isEmpty()) {
                    item {
                        Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(tr("想怎么优化这趟行程？"), style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(tr("说说你的偏好和要求，比如节奏、兴趣、预算或同行的人。AI 会结合当前安排给出建议，并能一键应用到行程。"))
                        Spacer(Modifier.height(10.dp))
                        Text(tr("继续后会将行程标题、每天的城市和地点发送至你在设置中选择的 AI 服务。请勿在地点名称或备注中包含敏感信息。"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item {
                        Column {
                            listOf(tr("节奏放慢一点，别太累"), tr("推荐几个值得去的地方"),
                                tr("调整顺序，少走回头路"), tr("交通方式怎么安排更省时")).forEach { prompt ->
                                SuggestionChip(onClick = { focus.clearFocus(); send(prompt) }, label = { Text(prompt) })
                            }
                        }
                    }
                }
                items(rows, key = { it.message.id }) { row ->
                    val message = row.message
                    if (message.user) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.widthIn(max = 320.dp)) {
                                Text(message.text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (message.text.isNotEmpty()) SelectionContainer { Text(message.text) }
                            if (message.stopped) Text(tr("已停止生成"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (message.failed) Text(tr("暂时无法生成可应用的建议，请检查 AI 设置后重试。"),
                                color = MaterialTheme.colorScheme.error)
                            message.missingPlace?.let {
                                Text(tr("没有在地图上找到「%@」，行程没有变化。可以换个说法再问问。", it))
                            }
                            row.preview?.let { preview ->
                                TripPlanCard(preview, enabled = idle, canUndo = row.undoable,
                                    applying = applyingID == message.id, notice = notices[message.id],
                                    onUndo = { undo?.let { onChange(it.before, null) } },
                                    onApply = {
                                        if (preview.removals > 0) pending = PendingRemoval(row, preview.removals)
                                        else apply(row)
                                    })
                            }
                            if (idle && (message.failed || message.stopped || message.missingPlace != null) && messages.lastOrNull() === message) {
                                messages.getOrNull(messages.lastIndex - 1)?.takeIf { it.user }?.let { last ->
                                    TextButton(onClick = { send(last.text, retry = true) }) { Text(tr("重试")) }
                                }
                            }
                        }
                    }
                }
                if (busy) item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (answer.isNotEmpty()) Text(answer)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (composingPlan) Text(tr("正在整理行程调整…"))
                        else if (answer.isEmpty()) Text(tr("正在思考…"))
                    }
                }
            }
        }
        if (clearing) AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text(tr("清空这个行程的对话记录？")) },
            text = { Text(tr("只删除当前行程的对话，其他行程的对话不受影响。删除后无法恢复，已经应用到行程的调整会保留。")) },
            confirmButton = { TextButton(onClick = { clearing = false; replaceHistory(emptyList()) }) {
                Text(tr("清空对话记录"), color = MaterialTheme.colorScheme.error)
            } },
            dismissButton = { TextButton(onClick = { clearing = false }) { Text(tr("取消")) } }
        )
        pending?.let { deletion ->
            AlertDialog(onDismissRequest = { pending = null },
                title = { Text(tr("应用这些调整？")) },
                text = { Text(tr("这会从行程安排中删除 %@ 个地点。", deletion.count.toString())) },
                confirmButton = { TextButton(onClick = { pending = null; apply(deletion.row) }) { Text(tr("应用建议")) } },
                dismissButton = { TextButton(onClick = { pending = null }) { Text(tr("取消")) } })
        }
    }
}

@Composable
private fun TripPlanCard(
    preview: TripAiPreview, enabled: Boolean, canUndo: Boolean, applying: Boolean, notice: String?,
    onUndo: () -> Unit, onApply: () -> Unit
) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                Text(if (preview.applied) tr("已应用的调整") else tr("建议的调整"),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (preview.changes.isNotEmpty()) Text(tr("%@ 项", preview.changes.size.toString()),
                    style = MaterialTheme.typography.labelMedium)
            }
            preview.changes.forEach { change ->
                val icon = when (change.kind) {
                    TripAiKind.ADD -> Icons.Default.AddCircle
                    TripAiKind.REMOVE -> Icons.Default.RemoveCircle
                    TripAiKind.MOVE -> Icons.Default.ArrowForward
                    TripAiKind.REORDER -> Icons.Default.SwapVert
                    TripAiKind.TRANSPORT -> Icons.Default.DirectionsCar
                    TripAiKind.TIME -> Icons.Default.AccessTime
                    TripAiKind.NOTES -> Icons.Default.ChatBubbleOutline
                }
                val tint = when (change.kind) {
                    TripAiKind.ADD -> Color(0xFF22A447)
                    TripAiKind.REMOVE -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(icon, null, Modifier.size(20.dp), tint = tint)
                    Text(change.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            preview.warnings.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
            notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when {
                applying -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(tr("正在应用到行程安排…"))
                }
                preview.changes.isEmpty() -> if (preview.warnings.isEmpty()) {
                    Text(tr("当前行程已经是这样安排的，无需调整。"))
                }
                preview.applied -> {
                    Text(tr("已应用到行程安排"), color = MaterialTheme.colorScheme.primary)
                    if (canUndo) OutlinedButton(onClick = onUndo, enabled = enabled) { Text(tr("撤销")) }
                }
                preview.applicable -> Button(onClick = onApply, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(if (preview.reapply) tr("重新应用") else tr("应用建议"))
                }
                else -> Text(tr("行程已更改，请根据最新安排重新生成建议。"), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
