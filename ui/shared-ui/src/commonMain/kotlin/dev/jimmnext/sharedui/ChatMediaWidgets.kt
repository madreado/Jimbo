package dev.jimmnext.sharedui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AvatarColors
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmColors
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.domain.MediaKind
import dev.jimmnext.domain.MediaMeta
import dev.jimmnext.domain.MediaRef
import kotlinx.coroutines.launch

/**
 * Платформенные хуки медиа (фото, аудиосообщения, видео-кружочки).
 * Сохраняют `commonMain` полностью свободным от `android.*` и `java.*`.
 */
data class MediaUiCallbacks(
    val decodeImage: (ByteArray) -> ImageBitmap? = { null },
    val onPickPhoto: () -> Unit = {},
    val onPickAudio: () -> Unit = {},
    val onPickVideo: () -> Unit = {},
    val onRecordVideoNote: () -> Unit = {},
    val onStartVoiceRecord: () -> Unit = {},
    val onStopVoiceRecord: (send: Boolean) -> Unit = {},
    val voiceRecordingActive: Boolean = false,
    val voiceRecordingElapsedSec: Int = 0,
    val voiceRecordingAmp: Int = 0,
    val onPlayVoice: (mediaId: String, bytes: ByteArray) -> Unit = { _, _ -> },
    val onStopVoicePlayback: () -> Unit = {},
    val onSeekVoice: (mediaId: String, fraction: Float) -> Unit = { _, _ -> },
    val playingVoiceMediaId: String? = null,
    val playingVoiceProgress: Float = 0f,
    val playingVoicePositionSec: Int = 0,
    val playingVoiceDurationSec: Int = 0,
    val onOpenImage: (mediaId: String, bytes: ByteArray, url: String) -> Unit = { _, _, _ -> },
    val onOpenVideo: (mediaId: String, bytes: ByteArray, url: String) -> Unit = { _, _, _ -> },
    val onOpenUrl: (String) -> Unit = {},
)

val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "🔥", "😮", "😢")

private object MediaUiMemoryCache {
    val metaById = mutableMapOf<String, MediaMeta>()
    val previewById = mutableMapOf<String, ByteArray>()
}

@Composable
internal fun JimmMediaBubbleCard(
    ref: MediaRef,
    store: MessengerStore,
    callbacks: MediaUiCallbacks,
    isCompact: Boolean,
    palette: JimmColors,
) {
    val scope = rememberCoroutineScope()
    var meta by remember(ref.id) { mutableStateOf(MediaUiMemoryCache.metaById[ref.id]) }
    var previewBytes by remember(ref.id) { mutableStateOf(MediaUiMemoryCache.previewById[ref.id]) }
    var loadingAction by remember(ref.id) { mutableStateOf(false) }
    var errorText by remember(ref.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(ref.id) {
        if (meta == null) {
            store.fetchMediaMeta(ref).onSuccess { m ->
                MediaUiMemoryCache.metaById[ref.id] = m
                meta = m
            }.onFailure { err ->
                errorText = err.message
            }
        }
        if (previewBytes == null && ref.kind != MediaKind.VOICE && (meta?.hasPreview == true || meta == null)) {
            store.fetchMediaPreviewBytes(ref).onSuccess { b ->
                MediaUiMemoryCache.previewById[ref.id] = b
                previewBytes = b
            }
        }
    }

    val previewBitmap = remember(previewBytes) { previewBytes?.let(callbacks.decodeImage) }
    val durationLabel = meta?.durationSec?.let { formatMediaDuration(it.toInt()) }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!ref.senderPrefix.isNullOrBlank()) {
            Text(ref.senderPrefix!!, color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        when (ref.kind) {
            MediaKind.PHOTO -> {
                Box(
                    modifier = Modifier
                        .widthIn(min = 160.dp, max = if (isCompact) 240.dp else 300.dp)
                        .heightIn(min = 120.dp, max = 260.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.background.copy(alpha = 0.55f))
                        .clickable {
                            if (loadingAction) return@clickable
                            loadingAction = true
                            scope.launch {
                                store.fetchMediaFileBytes(ref)
                                    .onSuccess { bytes -> callbacks.onOpenImage(ref.id, bytes, ref.url) }
                                    .onFailure { callbacks.onOpenUrl(ref.url) }
                                loadingAction = false
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "Фото",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(JimmIcons.Camera, contentDescription = null, tint = palette.accent, modifier = Modifier.size(26.dp))
                            Text(
                                if (meta?.status == "processing") "Обработка фото…" else "Открыть фото",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    if (loadingAction) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                        }
                    }
                }
            }

            MediaKind.VOICE -> {
                val isPlaying = callbacks.playingVoiceMediaId == ref.id
                val progress = if (isPlaying) callbacks.playingVoiceProgress.coerceIn(0f, 1f) else 0f
                val totalSec = if (isPlaying && callbacks.playingVoiceDurationSec > 0) {
                    callbacks.playingVoiceDurationSec
                } else {
                    meta?.durationSec?.toInt() ?: 0
                }
                val bars = remember(meta?.waveform) {
                    val raw = meta?.waveform.orEmpty()
                    if (raw.isNotEmpty()) raw.take(28) else List(24) { i -> 22 + ((i * 19 + 11) % 68) }
                }
                var scrubWidthPx by remember { mutableStateOf(1f) }
                Row(
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = if (isCompact) 268.dp else 320.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.background.copy(alpha = 0.42f))
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable {
                                if (isPlaying) {
                                    callbacks.onStopVoicePlayback()
                                } else if (!loadingAction) {
                                    loadingAction = true
                                    scope.launch {
                                        store.fetchMediaFileBytes(ref)
                                            .onSuccess { bytes -> callbacks.onPlayVoice(ref.id, bytes) }
                                            .onFailure { callbacks.onOpenUrl(ref.url) }
                                        loadingAction = false
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            loadingAction -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF04210F))
                            isPlaying -> Icon(JimmIcons.Pause, contentDescription = "Пауза", tint = Color(0xFF04210F), modifier = Modifier.size(17.dp))
                            else -> Icon(JimmIcons.Play, contentDescription = "Слушать", tint = Color(0xFF04210F), modifier = Modifier.size(17.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { scrubWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                                .pointerInput(ref.id, isPlaying) {
                                    detectTapGestures { offset ->
                                        if (isPlaying) {
                                            callbacks.onSeekVoice(ref.id, (offset.x / scrubWidthPx).coerceIn(0f, 1f))
                                        }
                                    }
                                }
                                .pointerInput(ref.id, isPlaying) {
                                    detectHorizontalDragGestures { change, _ ->
                                        if (isPlaying) {
                                            change.consume()
                                            callbacks.onSeekVoice(ref.id, (change.position.x / scrubWidthPx).coerceIn(0f, 1f))
                                        }
                                    }
                                },
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.height(22.dp),
                            ) {
                                bars.forEachIndexed { idx, lvl ->
                                    val barPos = if (bars.size <= 1) 0f else idx.toFloat() / bars.lastIndex
                                    val played = isPlaying && barPos <= progress
                                    val h = (4 + (lvl.coerceIn(0, 100) * 18) / 100).dp
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(h)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (played) palette.accent else palette.textSecondary.copy(alpha = 0.42f)),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.textSecondary.copy(alpha = 0.25f)),
                            ) {
                                if (isPlaying) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress.coerceAtLeast(0.02f))
                                            .height(2.5.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(palette.accent),
                                    )
                                }
                            }
                        }
                        Text(
                            buildString {
                                if (isPlaying && totalSec > 0) {
                                    append("${formatMediaDuration(callbacks.playingVoicePositionSec)} / ${formatMediaDuration(totalSec)}")
                                } else {
                                    append("Голосовое")
                                    if (totalSec > 0) append(" · ${formatMediaDuration(totalSec)}")
                                    else durationLabel?.let { append(" · $it") }
                                }
                                if (meta?.status == "processing") append(" · обработка…")
                            },
                            color = if (isPlaying) palette.accent else palette.textSecondary,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            MediaKind.VIDEO_NOTE -> {
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 172.dp else 196.dp)
                        .clip(CircleShape)
                        .background(palette.background.copy(alpha = 0.65f))
                        .border(2.dp, palette.accent.copy(alpha = 0.75f), CircleShape)
                        .clickable {
                            if (loadingAction) return@clickable
                            loadingAction = true
                            scope.launch {
                                store.fetchMediaFileBytes(ref)
                                    .onSuccess { bytes -> callbacks.onOpenVideo(ref.id, bytes, ref.url) }
                                    .onFailure { callbacks.onOpenUrl(ref.url) }
                                loadingAction = false
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "Видео-кружочек",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (loadingAction) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(JimmIcons.Play, contentDescription = "Смотреть кружочек", tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                    }
                    durationLabel?.let { dur ->
                        Text(
                            dur,
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        if (errorText != null || meta?.status == "processing") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (meta?.status == "processing") "Сервер обрабатывает…" else "Открыть в браузере",
                    color = palette.accent,
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { callbacks.onOpenUrl(ref.url) },
                )
            }
        }
    }
}

@Composable
internal fun ForwardMessageDialog(
    contacts: List<ContactUi>,
    selfUin: String,
    previewText: String,
    onPickTarget: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalJimmColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(contacts, query, selfUin) {
        val q = query.trim().lowercase()
        contacts
            .filter { q.isEmpty() || it.displayName.lowercase().contains(q) || it.id.contains(q) }
            .sortedBy { if (it.id == selfUin) 0 else 1 }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переслать сообщение", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    previewText.lines().firstOrNull().orEmpty().take(90),
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск чата или UIN") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                    items(filtered, key = { it.id }) { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPickTarget(c.id) }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            JimmAvatar(
                                initials = if (c.id == selfUin) "ИЗ" else c.displayName,
                                avatarColors = if (c.id == selfUin) AvatarColors(palette.accent, Color(0xFF0EA5E9)) else avatarGradientFor(c.id),
                                statusColor = statusColorFor(c.statusCode, palette),
                                size = 34.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.displayName, color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (c.id == selfUin) "Сохранить себе" else c.id, color = palette.textSecondary, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
internal fun AttachMediaDialog(
    isMediaAvailable: Boolean,
    onPickPhoto: () -> Unit,
    onPickAudio: () -> Unit,
    onRecordVideoNote: () -> Unit,
    onPickVideo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalJimmColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Прикрепить медиа", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isMediaAvailable) {
                    Text(
                        "Медиа-API доступен при живом подключении к icq.jimm.online (OSCAR). Для других серверов передача файлов будет через OFT2.",
                        color = palette.statusAway,
                        fontSize = 12.sp,
                    )
                }
                AttachOptionRow(
                    icon = JimmIcons.Camera,
                    tint = palette.accent,
                    title = "Фото",
                    subtitle = "JPEG, PNG или WebP · до 10 МБ",
                    enabled = isMediaAvailable,
                    onClick = { onDismiss(); onPickPhoto() },
                )
                AttachOptionRow(
                    icon = JimmIcons.Mic,
                    tint = Color(0xFF38BDF8),
                    title = "Аудиосообщение (из файла)",
                    subtitle = "M4A/AAC, MP3 или MP4 · до 10 мин",
                    enabled = isMediaAvailable,
                    onClick = { onDismiss(); onPickAudio() },
                )
                AttachOptionRow(
                    icon = JimmIcons.VideoCamera,
                    tint = Color(0xFFF59E0B),
                    title = "Снять видео-кружочек",
                    subtitle = "Камера · сервер обрежет в квадрат ≤ 60с",
                    enabled = isMediaAvailable,
                    onClick = { onDismiss(); onRecordVideoNote() },
                )
                AttachOptionRow(
                    icon = JimmIcons.VideoCamera,
                    tint = Color(0xFFA78BFA),
                    title = "Выбрать видео (кружочек)",
                    subtitle = "MP4 или MOV · до 10 МБ / 60с",
                    enabled = isMediaAvailable,
                    onClick = { onDismiss(); onPickVideo() },
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Файлы на jimm.online хранятся до 30 дней без E2E. Обычные документы (PDF/ZIP) API сервера пока не принимает — ждём OFT2.",
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        },
    )
}

@Composable
private fun AttachOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalJimmColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.background)
            .border(0.6.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = if (enabled) 0.16f else 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (enabled) tint else palette.textSecondary, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = if (enabled) palette.textPrimary else palette.textSecondary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = palette.textSecondary, fontSize = 11.sp)
        }
    }
}

internal fun formatMediaDuration(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val m = safe / 60
    val s = safe % 60
    return "$m:${s.toString().padStart(2, '0')}"
}

@Composable
internal fun LocalMediaUploadCard(
    local: LocalMediaUi,
    callbacks: MediaUiCallbacks,
    isCompact: Boolean,
    palette: JimmColors,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    val isUploading = local.status == LocalMediaUploadStatus.UPLOADING
    val previewBitmap = remember(local.previewBytes) { local.previewBytes?.let(callbacks.decodeImage) }
    val sizeKb = (local.sizeBytes / 1024).coerceAtLeast(1)
    val sizeLabel = if (sizeKb >= 1024) "${sizeKb / 1024}.${(sizeKb % 1024) / 102} МБ" else "$sizeKb КБ"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (local.kind) {
            MediaKind.PHOTO -> {
                Box(
                    modifier = Modifier
                        .widthIn(min = 170.dp, max = if (isCompact) 240.dp else 290.dp)
                        .heightIn(min = 120.dp, max = 230.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.background.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = local.fileName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 230.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable(onClick = if (isUploading) onCancel else onRetry),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(44.dp), strokeWidth = 2.5.dp, color = palette.accent)
                            Icon(JimmIcons.Close, contentDescription = "Отменить отправку", tint = Color.White, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(JimmIcons.Send, contentDescription = "Повторить", tint = palette.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            MediaKind.VOICE -> {
                val bars = remember(local.waveform) {
                    if (local.waveform.isNotEmpty()) local.waveform.take(26) else List(22) { i -> 22 + ((i * 17 + 9) % 60) }
                }
                Row(
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = if (isCompact) 268.dp else 310.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.background.copy(alpha = 0.45f))
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isUploading) palette.accent.copy(alpha = 0.25f) else palette.statusDnd.copy(alpha = 0.2f))
                            .clickable(onClick = if (isUploading) onCancel else onRetry),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 2.dp, color = palette.accent)
                            Icon(JimmIcons.Close, contentDescription = "Отменить", tint = palette.textPrimary, modifier = Modifier.size(14.dp))
                        } else {
                            Icon(JimmIcons.Send, contentDescription = "Повторить", tint = palette.statusDnd, modifier = Modifier.size(15.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(18.dp)) {
                            bars.forEach { lvl ->
                                Box(
                                    Modifier.weight(1f).height((4 + (lvl.coerceIn(0, 100) * 14) / 100).dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(palette.textSecondary.copy(alpha = 0.5f)),
                                )
                            }
                        }
                        Text(
                            buildString {
                                append("Голосовое")
                                if (local.durationSec > 0) append(" · ${formatMediaDuration(local.durationSec)}")
                                append(" · $sizeLabel")
                            },
                            color = palette.textSecondary,
                            fontSize = 10.5.sp,
                        )
                    }
                }
            }
            MediaKind.VIDEO_NOTE -> {
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 156.dp else 176.dp)
                        .clip(CircleShape)
                        .background(palette.background.copy(alpha = 0.6f))
                        .border(2.dp, if (isUploading) palette.accent.copy(alpha = 0.6f) else palette.statusDnd, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable(onClick = if (isUploading) onCancel else onRetry),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isUploading) {
                                CircularProgressIndicator(modifier = Modifier.size(42.dp), strokeWidth = 2.5.dp, color = palette.accent)
                                Icon(JimmIcons.Close, contentDescription = "Отменить", tint = Color.White, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(JimmIcons.Send, contentDescription = "Повторить", tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            "Кружочек · $sizeLabel",
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isUploading) {
                Text("Отправка… · $sizeLabel", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text(
                    "Отменить",
                    color = palette.statusDnd,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onCancel),
                )
            } else {
                Text(
                    local.errorText?.take(48) ?: "Ошибка отправки",
                    color = palette.statusDnd,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text("Повторить", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onRetry))
                Text("Удалить", color = palette.textSecondary, fontSize = 11.sp, modifier = Modifier.clickable(onClick = onDelete))
            }
        }
    }
}
