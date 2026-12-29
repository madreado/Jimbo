package dev.jimmnext.android

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.jimmnext.designsystem.KolobokKind
import dev.jimmnext.sharedui.SoundPresetUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object AndroidSoundEngine {
    data class SoundPreset(
        val id: String,
        val label: String,
        val assetPath: String,
        val isRecommended: Boolean = false,
    )

    val library: List<SoundPreset> = listOf(
        // Студийные звуки Google Material Design (CC-BY 4.0) + системный звук телефона
        SoundPreset("system_default", "Системный звук телефона", "", isRecommended = true),
        SoundPreset("mat_simple_1", "Material · Простой 1 (0.8с)", "sounds/mat_notification_simple-01.wav", isRecommended = true),
        SoundPreset("mat_simple_2", "Material · Простой 2 (1.6с)", "sounds/mat_notification_simple-02.wav", isRecommended = true),
        SoundPreset("mat_deco_1", "Material · Колокольчик 1", "sounds/mat_notification_decorative-01.wav", isRecommended = true),
        SoundPreset("mat_deco_2", "Material · Колокольчик 2", "sounds/mat_notification_decorative-02.wav", isRecommended = true),
        SoundPreset("mat_high", "Material · Яркий сигнал", "sounds/mat_notification_high-intensity.wav", isRecommended = true),
        SoundPreset("mat_alert", "Material · Короткий акцент", "sounds/mat_alert_simple.wav", isRecommended = true),
        SoundPreset("mat_tap", "Material · Лёгкий тап (отправка)", "sounds/mat_ui_tap-variant-01.wav", isRecommended = true),
        SoundPreset("mat_nav_min", "Material · Мягкий тик (отправка)", "sounds/mat_navigation_forward-selection-minimal.wav", isRecommended = true),
        SoundPreset("mat_confirm_up", "Material · Подтверждение вверх", "sounds/mat_state-change_confirm-up.wav", isRecommended = true),
        SoundPreset("mat_confirm_down", "Material · Подтверждение вниз", "sounds/mat_state-change_confirm-down.wav", isRecommended = true),
        SoundPreset("mat_hero_1", "Material · Аккорд онлайн 1", "sounds/mat_hero_simple-celebration-01.wav", isRecommended = true),
        SoundPreset("mat_hero_2", "Material · Аккорд онлайн 2", "sounds/mat_hero_simple-celebration-02.wav", isRecommended = true),
        SoundPreset("mat_ambient", "Material · Эмбиент (длинный)", "sounds/mat_notification_ambient.wav", isRecommended = true),
        // Архивные пресеты
        SoundPreset("jimm_oou_soft", "Архив · Синтез О-оу (мягкий)", "sounds/jimm_oou_soft.wav"),
        SoundPreset("jimm_oou_bright", "Архив · Синтез О-оу (звонкий)", "sounds/jimm_oou_bright.wav"),
        SoundPreset("jimm_telegram_pop", "Архив · Синтез Капля", "sounds/jimm_telegram_pop.wav"),
        SoundPreset("jimm_warm_marimba", "Архив · Синтез Маримба", "sounds/jimm_warm_marimba.wav"),
        SoundPreset("jimm_crystal", "Архив · Синтез Хрусталь", "sounds/jimm_crystal.wav"),
        SoundPreset("jimm_send_tick", "Архив · Синтез Щелчок", "sounds/jimm_send_tick.wav"),
        SoundPreset("jimm_send_ping", "Архив · Синтез Пинг", "sounds/jimm_send_ping.wav"),
        SoundPreset("jimm_online_chime", "Архив · Синтез Аккорд", "sounds/jimm_online_chime.wav"),
        SoundPreset("kenney_drop", "Архив · Kenney Drop", "sounds/kenney_drop_002.wav"),
        SoundPreset("kenney_pluck", "Архив · Kenney Pluck", "sounds/kenney_pluck_002.wav"),
        SoundPreset("kenney_glass", "Архив · Kenney Glass", "sounds/kenney_glass_001.wav"),
        SoundPreset("kenney_bong", "Архив · Kenney Bong", "sounds/kenney_bong_001.wav"),
        SoundPreset("kenney_confirm1", "Архив · Kenney Confirm 1", "sounds/kenney_confirmation_001.wav"),
        SoundPreset("kenney_confirm2", "Архив · Kenney Confirm 2", "sounds/kenney_confirmation_002.wav"),
        SoundPreset("akx_calm", "Архив · akx Calm", "sounds/akx_Calm.wav"),
        SoundPreset("akx_chord2", "Архив · akx Chord 2", "sounds/akx_Chord2.wav"),
        SoundPreset("akx_alarmed", "Архив · akx Alarmed", "sounds/akx_Alarmed.wav"),
        SoundPreset("akx_beeper", "Архив · akx Beeper", "sounds/akx_Beeper.wav"),
        SoundPreset("lyria_soft_1", "Архив · Lyria Soft 1", "sounds/lyria_soft_ascent_1.wav"),
        SoundPreset("lyria_upward_1", "Архив · Lyria Upward 1", "sounds/lyria_the_upward_tilt_1.wav"),
    )

    private var soundPool: SoundPool? = null
    private val sampleIds = ConcurrentHashMap<String, Int>()
    private val loadedSamples = ConcurrentHashMap.newKeySet<Int>()
    @Volatile
    private var lastStreamId: Int = 0
    @Volatile
    private var activeCustomPlayer: MediaPlayer? = null

    fun uiList(): List<SoundPresetUi> = library.map {
        SoundPresetUi(id = it.id, label = it.label, isRecommended = it.isRecommended)
    }

    fun init(context: Context) {
        if (soundPool != null) return
        synchronized(this) {
            if (soundPool != null) return
            val appCtx = context.applicationContext
            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        // USAGE_MEDIA даёт чистый ровный вывод на динамике смартфона без резкой компрессии звонков/уведомлений
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) loadedSamples += sampleId
            }
            soundPool = pool
            // Предзагружаем все рекомендуемые студийные звуки сразу для нулевой задержки
            library.filter { it.isRecommended }.forEach { preset ->
                preloadPreset(appCtx, pool, preset)
            }
        }
    }

    private fun preloadPreset(context: Context, pool: SoundPool, preset: SoundPreset): Int? = runCatching {
        if (preset.assetPath.isBlank()) return null
        sampleIds[preset.id]?.let { return it }
        context.assets.openFd(preset.assetPath).use { afd ->
            val id = pool.load(afd, 1)
            sampleIds[preset.id] = id
            id
        }
    }.getOrNull()

    fun play(context: Context, presetId: String, customPath: String?, volume: Float) {
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        val appCtx = context.applicationContext
        init(appCtx)

        stopCustomPlayer()

        if (!customPath.isNullOrBlank() && (File(customPath).isFile || customPath.startsWith("content://"))) {
            playCustomAsync(appCtx, customPath, vol)
            return
        }

        if (presetId == "system_default") {
            val sysUri = runCatching {
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            }.getOrNull()
            if (sysUri != null) {
                playCustomAsync(appCtx, sysUri.toString(), vol)
                return
            }
        }

        val pool = soundPool ?: return
        val preset = library.firstOrNull { it.id == presetId && it.assetPath.isNotBlank() }
            ?: library.firstOrNull { it.assetPath.isNotBlank() } ?: return
        val cachedId = sampleIds[preset.id]
        if (cachedId != null && cachedId in loadedSamples) {
            if (lastStreamId != 0) pool.stop(lastStreamId)
            lastStreamId = pool.play(cachedId, vol, vol, 1, 0, 1.0f)
        } else {
            // Если выбран архивный звук, грузим его асинхронно и играем по готовности (никогда не блокируем UI-поток!)
            val id = cachedId ?: preloadPreset(appCtx, pool, preset) ?: return
            pool.setOnLoadCompleteListener { sp, loadedId, status ->
                if (status == 0) {
                    loadedSamples += loadedId
                    if (loadedId == id) {
                        if (lastStreamId != 0) sp.stop(lastStreamId)
                        lastStreamId = sp.play(loadedId, vol, vol, 1, 0, 1.0f)
                    }
                }
            }
        }
    }

    private fun stopCustomPlayer() {
        val prev = activeCustomPlayer
        activeCustomPlayer = null
        if (prev != null) {
            runCatching {
                if (prev.isPlaying) prev.stop()
                prev.release()
            }
        }
    }

    private fun playCustomAsync(context: Context, customPath: String, vol: Float) {
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            if (customPath.startsWith("content://")) {
                mp.setDataSource(context, Uri.parse(customPath))
            } else {
                mp.setDataSource(customPath)
            }
            mp.setVolume(vol, vol)
            mp.setOnPreparedListener { player ->
                if (activeCustomPlayer === player) {
                    runCatching { player.start() }
                } else {
                    player.release()
                }
            }
            mp.setOnCompletionListener { player ->
                if (activeCustomPlayer === player) activeCustomPlayer = null
                player.release()
            }
            mp.setOnErrorListener { player, _, _ ->
                if (activeCustomPlayer === player) activeCustomPlayer = null
                player.release()
                true
            }
            activeCustomPlayer = mp
            mp.prepareAsync()
        }
    }
}

/**
 * Неблокирующий декодер анимированных WebP Колобков (API 28+ ImageDecoder с downscale на Dispatchers.IO).
 * Уменьшает RAM в ~15-25 раз, не фризит пикер смайлов и гарантирует плавный бесконечный цикл анимации.
 */
@Composable
fun AndroidAnimatedKolobok(
    kind: KolobokKind,
    size: Dp,
    animate: Boolean,
): Boolean {
    // Легендарные экшн-Колобки (*WALL*, *FACEPALM*, *CRAZY*, *DANCE*, *HI*, *HELP*, *YES*, *NO*)
    // рендерятся мгновенным 60/120fps Canvas-движком в commonMain (squash-and-stretch + стена/пыль/звёзды).
    if (kind in dev.jimmnext.designsystem.ACTION_KOLOBOK_KINDS) return false

    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = remember(size, density) {
        with(density) { size.roundToPx() }.coerceIn(48, 160)
    }
    val assetPath = remember(kind) { "koloboks/${kind.name.lowercase()}.webp" }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val drawable by produceState<Drawable?>(initialValue = null, assetPath, targetPx) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val src = ImageDecoder.createSource(context.assets, assetPath)
                    ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
                        val maxSide = maxOf(info.size.width, info.size.height)
                        if (maxSide > targetPx) {
                            val scale = targetPx.toFloat() / maxSide.toFloat()
                            val tw = (info.size.width * scale).toInt().coerceAtLeast(1)
                            val th = (info.size.height * scale).toInt().coerceAtLeast(1)
                            decoder.setTargetSize(tw, th)
                        }
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }.also { d ->
                        if (d is AnimatedImageDrawable) {
                            d.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        }
                    }
                }.getOrNull()
            }
        }

        val currentDrawable = drawable
        if (currentDrawable == null) {
            // Пока идёт быстрый фоновый декод — резервируем место без скачков верстки
            Box(modifier = Modifier.size(size))
            return true
        }

        DisposableEffect(currentDrawable, animate) {
            if (currentDrawable is AnimatedImageDrawable) {
                if (animate) currentDrawable.start() else currentDrawable.stop()
            }
            onDispose {
                if (currentDrawable is AnimatedImageDrawable) {
                    currentDrawable.stop()
                }
            }
        }

        AndroidView(
            factory = { ctx ->
                ImageView(ctx).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageDrawable(currentDrawable)
                    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(v: View) {
                            val d = (v as ImageView).drawable
                            if (animate && d is AnimatedImageDrawable && !d.isRunning) d.start()
                        }

                        override fun onViewDetachedFromWindow(v: View) {
                            val d = (v as ImageView).drawable
                            if (d is AnimatedImageDrawable && d.isRunning) d.stop()
                        }
                    })
                    if (animate && currentDrawable is AnimatedImageDrawable) currentDrawable.start()
                }
            },
            update = { view ->
                if (view.drawable !== currentDrawable) {
                    view.setImageDrawable(currentDrawable)
                }
                if (currentDrawable is AnimatedImageDrawable) {
                    if (animate && !currentDrawable.isRunning) currentDrawable.start()
                    if (!animate && currentDrawable.isRunning) currentDrawable.stop()
                }
            },
            modifier = Modifier.size(size),
        )
        return true
    } else {
        val bmp by produceState<ImageBitmap?>(initialValue = null, assetPath) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(assetPath).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }.getOrNull()
            }
        }
        val image = bmp
        if (image == null) {
            Box(modifier = Modifier.size(size))
            return true
        }
        Image(bitmap = image, contentDescription = kind.name, modifier = Modifier.size(size))
        return true
    }
}

fun loadAndroidAvatarBitmap(context: Context, path: String): ImageBitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    if (path.startsWith("content://")) {
        context.contentResolver.openInputStream(Uri.parse(path))?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        val sample = computeInSampleSize(opts.outWidth, opts.outHeight, 512)
        val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(Uri.parse(path))?.use {
            BitmapFactory.decodeStream(it, null, decOpts)?.asImageBitmap()
        }
    } else {
        BitmapFactory.decodeFile(path, opts)
        val sample = computeInSampleSize(opts.outWidth, opts.outHeight, 512)
        val decOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeFile(path, decOpts)?.asImageBitmap()
    }
}.getOrNull()

private fun computeInSampleSize(w: Int, h: Int, maxDim: Int): Int {
    var sample = 1
    var cw = w
    var ch = h
    while (cw > maxDim * 2 || ch > maxDim * 2) {
        cw /= 2
        ch /= 2
        sample *= 2
    }
    return sample
}
