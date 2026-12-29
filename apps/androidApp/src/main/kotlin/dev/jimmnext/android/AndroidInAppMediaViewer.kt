package dev.jimmnext.android

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.domain.MediaKind
import kotlinx.coroutines.delay
import java.io.File

internal data class InAppMediaItem(
    val mediaId: String,
    val kind: MediaKind,
    val bytes: ByteArray,
    val fallbackUrl: String,
)

/**
 * Ультралёгкий встроенный плеер фото и видео-кружочков прямо внутри Jimbo (0 внешних зависимостей).
 */
@Composable
internal fun AndroidInAppMediaViewer(
    item: InAppMediaItem,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f)),
    ) {
        if (item.kind == MediaKind.PHOTO) {
            val bitmap = remember(item.bytes) { AndroidMediaIo.decodeImageBitmap(item.bytes) }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Фото",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp).clickable(onClick = onDismiss),
                )
            } else {
                Text("Не удалось отобразить фото", color = Color.White, modifier = Modifier.align(Alignment.Center))
            }
        } else {
            val tempFile = remember(item.mediaId) {
                val dir = File(context.cacheDir, "shared_media").apply { mkdirs() }
                File(dir, "${item.mediaId}.mp4").apply {
                    if (!exists() || length() != item.bytes.size.toLong()) writeBytes(item.bytes)
                }
            }
            var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
            var mediaPlayerRef by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
            var isPlaying by remember { mutableStateOf(true) }
            var isMuted by remember { mutableStateOf(false) }
            var durationMs by remember { mutableIntStateOf(0) }
            var positionMs by remember { mutableIntStateOf(0) }
            var sliderValue by remember { mutableFloatStateOf(0f) }
            var dragging by remember { mutableStateOf(false) }

            DisposableEffect(Unit) {
                onDispose {
                    runCatching { videoViewRef?.stopPlayback() }
                    mediaPlayerRef = null
                    videoViewRef = null
                }
            }

            LaunchedEffect(isPlaying, durationMs) {
                while (true) {
                    val vv = videoViewRef
                    if (vv != null && durationMs > 0 && !dragging) {
                        val pos = runCatching { vv.currentPosition }.getOrDefault(0).coerceIn(0, durationMs)
                        positionMs = pos
                        sliderValue = pos.toFloat() / durationMs.toFloat()
                    }
                    delay(120L)
                }
            }

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(292.dp)
                        .clip(if (item.kind == MediaKind.VIDEO_NOTE) CircleShape else RoundedCornerShape(18.dp))
                        .background(Color(0xFF111827))
                        .border(2.5.dp, Color(0xFF22C55E), if (item.kind == MediaKind.VIDEO_NOTE) CircleShape else RoundedCornerShape(18.dp))
                        .clickable {
                            val vv = videoViewRef ?: return@clickable
                            if (vv.isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                vv.start()
                                isPlaying = true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(Uri.fromFile(tempFile))
                                setOnPreparedListener { mp ->
                                    mediaPlayerRef = mp
                                    mp.isLooping = true
                                    durationMs = mp.duration.coerceAtLeast(0)
                                    val vol = if (isMuted) 0f else 1f
                                    mp.setVolume(vol, vol)
                                    start()
                                    isPlaying = true
                                }
                                setOnErrorListener { _, _, _ ->
                                    onOpenExternal()
                                    true
                                }
                                videoViewRef = this
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (!isPlaying) {
                        Box(
                            modifier = Modifier.size(60.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(JimmIcons.Play, contentDescription = "Продолжить", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Slider(
                        value = sliderValue.coerceIn(0f, 1f),
                        onValueChange = { v ->
                            dragging = true
                            sliderValue = v
                        },
                        onValueChangeFinished = {
                            dragging = false
                            if (durationMs > 0) {
                                val target = (sliderValue * durationMs).toInt()
                                runCatching { videoViewRef?.seekTo(target) }
                                positionMs = target
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF22C55E),
                            activeTrackColor = Color(0xFF22C55E),
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${fmtSec(positionMs / 1000)} / ${fmtSec(durationMs / 1000)}",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                if (isMuted) "🔇 Звук выкл" else "🔊 Звук вкл",
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        isMuted = !isMuted
                                        val vol = if (isMuted) 0f else 1f
                                        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // Верхняя панель управления
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(JimmIcons.Close, contentDescription = "Закрыть", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Text(
                "Открыть снаружи",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClick = onOpenExternal)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

private fun fmtSec(sec: Int): String {
    val s = sec.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
