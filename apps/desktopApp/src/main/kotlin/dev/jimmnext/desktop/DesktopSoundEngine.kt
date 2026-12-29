package dev.jimmnext.desktop

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.FloatControl
import kotlin.math.log10

/**
 * Проигрыватель настоящих студийных WAV-звуков для Desktop:
 * - встроенная библиотека из 12 CC0 WAV (Kenney + akx/Notifications) + нарезки Lyria;
 * - любой пользовательский .wav файл с диска (например, локальный uhoh.wav или трек из Lyria).
 */
object DesktopSoundEngine {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "jimmnext-wav").apply { isDaemon = true }
    }

    data class SoundPreset(
        val id: String,
        val label: String,
        val resourcePath: String,
        val isRecommended: Boolean = false,
    )

    val library: List<SoundPreset> = listOf(
        SoundPreset("mat_simple_1", "Material · Простой 1 (0.8с)", "/sounds/mat_notification_simple-01.wav", isRecommended = true),
        SoundPreset("mat_simple_2", "Material · Простой 2 (1.6с)", "/sounds/mat_notification_simple-02.wav", isRecommended = true),
        SoundPreset("mat_deco_1", "Material · Колокольчик 1", "/sounds/mat_notification_decorative-01.wav", isRecommended = true),
        SoundPreset("mat_deco_2", "Material · Колокольчик 2", "/sounds/mat_notification_decorative-02.wav", isRecommended = true),
        SoundPreset("mat_high", "Material · Яркий сигнал", "/sounds/mat_notification_high-intensity.wav", isRecommended = true),
        SoundPreset("mat_alert", "Material · Короткий акцент", "/sounds/mat_alert_simple.wav", isRecommended = true),
        SoundPreset("mat_tap", "Material · Лёгкий тап (отправка)", "/sounds/mat_ui_tap-variant-01.wav", isRecommended = true),
        SoundPreset("mat_nav_min", "Material · Мягкий тик (отправка)", "/sounds/mat_navigation_forward-selection-minimal.wav", isRecommended = true),
        SoundPreset("mat_confirm_up", "Material · Подтверждение вверх", "/sounds/mat_state-change_confirm-up.wav", isRecommended = true),
        SoundPreset("mat_confirm_down", "Material · Подтверждение вниз", "/sounds/mat_state-change_confirm-down.wav", isRecommended = true),
        SoundPreset("mat_hero_1", "Material · Аккорд онлайн 1", "/sounds/mat_hero_simple-celebration-01.wav", isRecommended = true),
        SoundPreset("mat_hero_2", "Material · Аккорд онлайн 2", "/sounds/mat_hero_simple-celebration-02.wav", isRecommended = true),
        SoundPreset("mat_ambient", "Material · Эмбиент (длинный)", "/sounds/mat_notification_ambient.wav", isRecommended = true),
        SoundPreset("jimm_oou_soft", "Архив · Синтез О-оу (мягкий)", "/sounds/jimm_oou_soft.wav"),
        SoundPreset("jimm_oou_bright", "Архив · Синтез О-оу (звонкий)", "/sounds/jimm_oou_bright.wav"),
        SoundPreset("jimm_telegram_pop", "Архив · Синтез Капля", "/sounds/jimm_telegram_pop.wav"),
        SoundPreset("jimm_warm_marimba", "Архив · Синтез Маримба", "/sounds/jimm_warm_marimba.wav"),
        SoundPreset("jimm_crystal", "Архив · Синтез Хрусталь", "/sounds/jimm_crystal.wav"),
        SoundPreset("jimm_send_tick", "Архив · Синтез Щелчок", "/sounds/jimm_send_tick.wav"),
        SoundPreset("jimm_send_ping", "Архив · Синтез Пинг", "/sounds/jimm_send_ping.wav"),
        SoundPreset("jimm_online_chime", "Архив · Синтез Аккорд", "/sounds/jimm_online_chime.wav"),
        SoundPreset("kenney_drop", "Архив · Kenney Drop", "/sounds/kenney_drop_002.wav"),
        SoundPreset("kenney_pluck", "Архив · Kenney Pluck", "/sounds/kenney_pluck_002.wav"),
        SoundPreset("kenney_glass", "Архив · Kenney Glass", "/sounds/kenney_glass_001.wav"),
        SoundPreset("kenney_bong", "Архив · Kenney Bong", "/sounds/kenney_bong_001.wav"),
        SoundPreset("kenney_confirm1", "Архив · Kenney Confirm 1", "/sounds/kenney_confirmation_001.wav"),
        SoundPreset("kenney_confirm2", "Архив · Kenney Confirm 2", "/sounds/kenney_confirmation_002.wav"),
        SoundPreset("akx_calm", "Архив · akx Calm", "/sounds/akx_Calm.wav"),
        SoundPreset("akx_chord2", "Архив · akx Chord 2", "/sounds/akx_Chord2.wav"),
        SoundPreset("akx_alarmed", "Архив · akx Alarmed", "/sounds/akx_Alarmed.wav"),
        SoundPreset("akx_beeper", "Архив · akx Beeper", "/sounds/akx_Beeper.wav"),
        SoundPreset("lyria_soft_1", "Архив · Lyria Soft 1", "/sounds/lyria_soft_ascent_1.wav"),
        SoundPreset("lyria_upward_1", "Архив · Lyria Upward 1", "/sounds/lyria_the_upward_tilt_1.wav"),
    )

    fun playPresetOrFile(presetId: String, customFilePath: String?, volume: Float) {
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        executor.submit {
            runCatching {
                val stream = openWavStream(presetId, customFilePath) ?: return@submit
                stream.use { rawIn ->
                    val base = rawIn.format
                    val decodedFormat = AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        base.sampleRate,
                        16,
                        base.channels,
                        base.channels * 2,
                        base.sampleRate,
                        false,
                    )
                    val pcmStream = if (base.encoding == AudioFormat.Encoding.PCM_SIGNED && base.sampleSizeInBits == 16) {
                        rawIn
                    } else {
                        AudioSystem.getAudioInputStream(decodedFormat, rawIn)
                    }
                    pcmStream.use { playPcmStream(it, vol) }
                }
            }
        }
    }

    private fun openWavStream(presetId: String, customFilePath: String?): AudioInputStream? {
        if (!customFilePath.isNullOrBlank()) {
            val file = File(customFilePath)
            if (file.isFile) {
                return AudioSystem.getAudioInputStream(BufferedInputStream(file.inputStream()))
            }
        }
        val preset = library.firstOrNull { it.id == presetId } ?: library.first()
        val bytes = javaClass.getResourceAsStream(preset.resourcePath)?.use { it.readBytes() } ?: return null
        return AudioSystem.getAudioInputStream(BufferedInputStream(ByteArrayInputStream(bytes)))
    }

    private fun playPcmStream(stream: AudioInputStream, volume: Float) {
        val format = stream.format
        AudioSystem.getSourceDataLine(format).use { line ->
            line.open(format)
            if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val gain = line.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                val db = (20.0 * log10(volume.toDouble().coerceAtLeast(0.001))).toFloat()
                gain.value = db.coerceIn(gain.minimum, gain.maximum)
            }
            line.start()
            val buf = ByteArray(4096)
            var read = stream.read(buf)
            while (read != -1) {
                line.write(buf, 0, read)
                read = stream.read(buf)
            }
            line.drain()
        }
    }
}
