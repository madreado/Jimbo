package dev.jimmnext.android

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import dev.jimmnext.domain.MediaKind
import dev.jimmnext.domain.MediaUploadPayload
import java.io.ByteArrayOutputStream
import java.io.File

internal data class RecordedVoice(
    val bytes: ByteArray,
    val fileName: String,
    val waveform: List<Int>,
    val durationSec: Int,
)

internal class AndroidVoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outFile: File? = null
    private var startMs: Long = 0L
    private val ampSamples = mutableListOf<Int>()
    var isRecording: Boolean = false
        private set

    fun start(): Boolean = runCatching {
        stopAndDiscard()
        val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioEncodingBitRate(64_000)
        mr.setAudioSamplingRate(44_100)
        mr.setMaxDuration(10 * 60 * 1000)
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        outFile = file
        startMs = System.currentTimeMillis()
        ampSamples.clear()
        isRecording = true
        true
    }.getOrElse {
        stopAndDiscard()
        false
    }

    /** Возвращает нормализованную громкость 0..100 и сохраняет сэмпл для waveform. */
    fun pollAmplitude(): Int {
        val mr = recorder ?: return 0
        val raw = runCatching { mr.maxAmplitude }.getOrDefault(0)
        val norm = ((raw / 240f).toInt()).coerceIn(4, 100)
        if (ampSamples.size < 4096) ampSamples.add(norm)
        return norm
    }

    fun stopAndBuild(): RecordedVoice? {
        val mr = recorder ?: return null
        val file = outFile ?: return null
        recorder = null
        outFile = null
        isRecording = false
        return runCatching {
            mr.stop()
            mr.release()
            val bytes = file.readBytes()
            val wf = downsampleWaveform(ampSamples, target = 48)
            val dur = (((System.currentTimeMillis() - startMs) / 1000L).toInt()).coerceAtLeast(1)
            file.delete()
            if (bytes.isEmpty()) null else RecordedVoice(bytes, "voice_${System.currentTimeMillis()}.m4a", wf, dur)
        }.getOrElse {
            runCatching { mr.release() }
            runCatching { file.delete() }
            null
        }
    }

    fun stopAndDiscard() {
        val mr = recorder
        val file = outFile
        recorder = null
        outFile = null
        isRecording = false
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.release() }
        }
        file?.let { runCatching { it.delete() } }
        ampSamples.clear()
    }

    private fun downsampleWaveform(samples: List<Int>, target: Int): List<Int> {
        if (samples.isEmpty()) return List(24) { 25 }
        if (samples.size <= target) return samples
        return List(target) { i ->
            val start = (i * samples.size) / target
            val end = (((i + 1) * samples.size) / target).coerceAtLeast(start + 1).coerceAtMost(samples.size)
            samples.subList(start, end).average().toInt().coerceIn(4, 100)
        }
    }
}

internal class AndroidVoicePlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private var currentMediaId: String? = null
    private var currentFile: File? = null

    fun play(mediaId: String, bytes: ByteArray, onFinished: () -> Unit) {
        stop()
        runCatching {
            val dir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val file = File(dir, "$mediaId.m4a")
            file.writeBytes(bytes)
            currentFile = file
            currentMediaId = mediaId
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onFinished()
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onFinished()
                    true
                }
                prepare()
                start()
            }
        }.onFailure {
            stop()
            onFinished()
        }
    }

    fun positionMs(): Int = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
    fun durationMs(): Int = runCatching { player?.duration ?: 0 }.getOrDefault(0)

    fun seekTo(mediaId: String, fraction: Float) {
        if (currentMediaId != mediaId) return
        val mp = player ?: return
        runCatching {
            val dur = mp.duration
            if (dur > 0) {
                mp.seekTo((fraction.coerceIn(0f, 1f) * dur).toInt())
            }
        }
    }

    fun stop() {
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
        currentMediaId = null
    }
}

internal object AndroidMediaIo {
    private const val MAX_BYTES = 10 * 1024 * 1024

    fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()

    fun readPayload(context: Context, uri: Uri, kind: MediaKind): Result<MediaUploadPayload> = runCatching {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri).orEmpty()
        val name = queryDisplayName(context, uri) ?: defaultFileName(kind)
        val contentType = when (kind) {
            MediaKind.PHOTO -> rawMime.ifBlank { "image/jpeg" }
            MediaKind.VOICE -> rawMime.ifBlank { "audio/mp4" }
            MediaKind.VIDEO_NOTE -> rawMime.ifBlank { "video/mp4" }
        }
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16_384)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_BYTES) error("Файл превышает лимит 10 МБ (ограничение jimm.online)")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: error("Не удалось прочитать выбранный файл")
        require(bytes.isNotEmpty()) { "Файл пустой" }
        MediaUploadPayload(kind = kind, fileName = name, contentType = contentType, bytes = bytes)
    }

    fun openMediaExternal(context: Context, mediaId: String, bytes: ByteArray, fallbackUrl: String, kind: MediaKind) {
        val opened = runCatching {
            val dir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val ext = when (kind) {
                MediaKind.PHOTO -> "webp"
                MediaKind.VOICE -> "m4a"
                MediaKind.VIDEO_NOTE -> "mp4"
            }
            val mime = when (kind) {
                MediaKind.PHOTO -> "image/*"
                MediaKind.VOICE -> "audio/mp4"
                MediaKind.VIDEO_NOTE -> "video/mp4"
            }
            val file = File(dir, "$mediaId.$ext")
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!opened) openUrl(context, fallbackUrl)
    }

    fun openUrl(context: Context, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()

    private fun defaultFileName(kind: MediaKind): String = when (kind) {
        MediaKind.PHOTO -> "photo_${System.currentTimeMillis()}.jpg"
        MediaKind.VOICE -> "voice_${System.currentTimeMillis()}.m4a"
        MediaKind.VIDEO_NOTE -> "video_${System.currentTimeMillis()}.mp4"
    }
}
