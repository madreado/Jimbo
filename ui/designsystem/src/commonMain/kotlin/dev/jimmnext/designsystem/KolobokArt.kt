package dev.jimmnext.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Платформенный рендерер настоящих анимированных WebP/GIF Колобков (Skia Codec на Desktop/iOS, ImageDecoder на Android).
 * Если возвращает true — отрисован настоящий анимированный WebP/GIF; иначе fallback / встроенный 120fps Canvas-рендер.
 */
typealias PlatformKolobokRenderer = @Composable (kind: KolobokKind, size: Dp, animate: Boolean) -> Boolean

val LocalKolobokRenderer = staticCompositionLocalOf<PlatformKolobokRenderer?> { null }

enum class KolobokKind {
    // Легендарные энергичные экшн-Колобки в духе QIP / Jimm (120fps squash-and-stretch Canvas)
    WALL, FACEPALM, CRAZY, DANCE, HI, HELP, YES, NO,
    // Классический каталог 36 анимированных Колобков
    SMILE, WINK, LAUGH, COOL, SURPRISED, THUMBS_UP,
    COFFEE, LOVE, CRY, ANGRY, TONGUE, ANGEL,
    THINK, PARTY, FIRE, HEART, ROFL, SLEEP,
    KISS, BLUSH, NERD, SHUSH, MIND_BLOWN, PLEADING,
    SMIRK, SWEAT_SMILE, HUGGING, SALUTE, CLAP, PRAY,
    OK_HAND, MUSCLE, SPARKLES, ROCKET, BEER, GHOST,
}

val ACTION_KOLOBOK_KINDS: Set<KolobokKind> = setOf(
    KolobokKind.WALL,
    KolobokKind.FACEPALM,
    KolobokKind.CRAZY,
    KolobokKind.DANCE,
    KolobokKind.HI,
    KolobokKind.HELP,
    KolobokKind.YES,
    KolobokKind.NO,
)

@Immutable
data class KolobokSpec(
    val kind: KolobokKind,
    val code: String,
    val title: String,
    val isClassicAction: Boolean = false,
)

object KolobokCatalog {
    val all: List<KolobokSpec> = listOf(
        // Хиты QIP/Jimm сразу в начале списка!
        KolobokSpec(KolobokKind.WALL, "*WALL*", "Об стену!", isClassicAction = true),
        KolobokSpec(KolobokKind.FACEPALM, "*FACEPALM*", "Рукалицо", isClassicAction = true),
        KolobokSpec(KolobokKind.CRAZY, "*CRAZY*", "Крейзи!", isClassicAction = true),
        KolobokSpec(KolobokKind.DANCE, "*DANCE*", "Танцую", isClassicAction = true),
        KolobokSpec(KolobokKind.HI, "*HI*", "Привет!", isClassicAction = true),
        KolobokSpec(KolobokKind.HELP, "*HELP*", "Хелп!", isClassicAction = true),
        KolobokSpec(KolobokKind.YES, "*YES*", "Да!", isClassicAction = true),
        KolobokSpec(KolobokKind.NO, "*NO*", "Нет!", isClassicAction = true),
        // Остальные 36 Колобков
        KolobokSpec(KolobokKind.SMILE, ":-)", "Улыбка"),
        KolobokSpec(KolobokKind.WINK, ";-)", "Подмигиваю"),
        KolobokSpec(KolobokKind.LAUGH, ":-D", "Смех"),
        KolobokSpec(KolobokKind.ROFL, "*ROFL*", "Ржу"),
        KolobokSpec(KolobokKind.COOL, "B-)", "Крутой"),
        KolobokSpec(KolobokKind.SURPRISED, "O_o", "О-оу!"),
        KolobokSpec(KolobokKind.LOVE, "*IN LOVE*", "Влюблён"),
        KolobokSpec(KolobokKind.KISS, ":-*", "Поцелуй"),
        KolobokSpec(KolobokKind.TONGUE, ":-P", "Язык"),
        KolobokSpec(KolobokKind.BLUSH, ":-$", "Смущён"),
        KolobokSpec(KolobokKind.SMIRK, ":]", "Хитрый"),
        KolobokSpec(KolobokKind.SWEAT_SMILE, "^^'", "Уф!"),
        KolobokSpec(KolobokKind.THINK, "*THINK*", "Думаю"),
        KolobokSpec(KolobokKind.SHUSH, ":-X", "Тсс!"),
        KolobokSpec(KolobokKind.NERD, "8-)", "Ботаник"),
        KolobokSpec(KolobokKind.ANGEL, "O:-)", "Ангел"),
        KolobokSpec(KolobokKind.HUGGING, "*HUG*", "Обнимаю"),
        KolobokSpec(KolobokKind.SALUTE, "*SALUTE*", "Так точно"),
        KolobokSpec(KolobokKind.PLEADING, ":-[", "Ну пожалста"),
        KolobokSpec(KolobokKind.CRY, ":'(", "Грущу"),
        KolobokSpec(KolobokKind.ANGRY, ">:-(", "Злой"),
        KolobokSpec(KolobokKind.MIND_BLOWN, "*BOOM*", "Шок!"),
        KolobokSpec(KolobokKind.SLEEP, "*SLEEP*", "Сплю"),
        KolobokSpec(KolobokKind.PARTY, "*YAHOO*", "Ура!"),
        KolobokSpec(KolobokKind.THUMBS_UP, "*THUMBS UP*", "Класс!"),
        KolobokSpec(KolobokKind.OK_HAND, "*OK*", "Окей"),
        KolobokSpec(KolobokKind.CLAP, "*BRAVO*", "Браво!"),
        KolobokSpec(KolobokKind.PRAY, "*PLEASE*", "Спасибо"),
        KolobokSpec(KolobokKind.MUSCLE, "*POWER*", "Сила"),
        KolobokSpec(KolobokKind.HEART, "<3", "Сердце"),
        KolobokSpec(KolobokKind.FIRE, "*FIRE*", "Огонь"),
        KolobokSpec(KolobokKind.SPARKLES, "*MAGIC*", "Магия"),
        KolobokSpec(KolobokKind.ROCKET, "*ROCKET*", "Ракета"),
        KolobokSpec(KolobokKind.COFFEE, "*DRINK*", "Кофе"),
        KolobokSpec(KolobokKind.BEER, "*BEER*", "Пиво"),
        KolobokSpec(KolobokKind.GHOST, "*GHOST*", "Призрак"),
    )

    private val byCode: Map<String, KolobokSpec> = buildMap {
        all.forEach { put(it.code.lowercase(), it) }
        // Популярные алиасы QIP / Jimm
        val wall = all.first { it.kind == KolobokKind.WALL }
        put(":wall:", wall); put("*wall", wall); put("апстену", wall)
        put(":facepalm:", all.first { it.kind == KolobokKind.FACEPALM })
        put(":crazy:", all.first { it.kind == KolobokKind.CRAZY })
        put(":dance:", all.first { it.kind == KolobokKind.DANCE })
        put(":hi:", all.first { it.kind == KolobokKind.HI })
        put(":help:", all.first { it.kind == KolobokKind.HELP })
        put(":yes:", all.first { it.kind == KolobokKind.YES })
        put(":no:", all.first { it.kind == KolobokKind.NO })
    }

    fun findByExactText(text: String): KolobokSpec? = byCode[text.trim().lowercase()]
}

/**
 * Гибридный рендерер Колобков:
 * - Легендарные экшн-Колобки (`*WALL*`, `*FACEPALM*`, `*CRAZY*`, `*DANCE*`, `*HI*`, `*HELP*`, `*YES*`, `*NO*`)
 *   рисуются мгновенным 60/120fps squash-and-stretch Canvas с физикой, стеной, пылью и звёздочками;
 * - Остальные 36 используют платформенный анимированный WebP/GIF (либо snappy Canvas fallback).
 */
@Composable
fun AnimatedKolobok(
    kind: KolobokKind,
    size: Dp = 32.dp,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val metrics = LocalJimmMetrics.current
    val runAnim = animate && metrics.animateKoloboks && !metrics.reducedMotion
    val customRenderer = LocalKolobokRenderer.current
    if (customRenderer != null && customRenderer(kind, size, runAnim)) {
        return
    }

    val durationMs = when (kind) {
        KolobokKind.WALL -> 680
        KolobokKind.HELP, KolobokKind.NO -> 480
        KolobokKind.ROFL, KolobokKind.PARTY, KolobokKind.CRAZY, KolobokKind.DANCE -> 620
        KolobokKind.HI, KolobokKind.YES -> 650
        KolobokKind.FACEPALM -> 1250
        else -> 1100
    }

    val phase = if (runAnim) {
        val transition = rememberInfiniteTransition(label = "kolobok_$kind")
        val v by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        v
    } else 0.18f

    if (kind in ACTION_KOLOBOK_KINDS) {
        ActionKolobokCanvas(kind = kind, phase = phase, size = size, modifier = modifier)
        return
    }

    ClassicFallbackKolobokCanvas(kind = kind, phase = phase, runAnim = runAnim, size = size, modifier = modifier)
}

@Composable
private fun ActionKolobokCanvas(
    kind: KolobokKind,
    phase: Float,
    size: Dp,
    modifier: Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (w * 0.048f).coerceAtLeast(1.3f)
        val ink = Color(0xFF1E293B)

        when (kind) {
            KolobokKind.WALL -> {
                // Кирпичная стена справа
                val wallX = w * 0.72f
                val wallW = w * 0.25f
                val impactStrength = when {
                    phase in 0.42f..0.56f -> sin((phase - 0.42f) / 0.14f * PI).toFloat()
                    else -> 0f
                }
                val wallShakeX = if (impactStrength > 0f) impactStrength * w * 0.055f else 0f

                translate(left = wallShakeX) {
                    drawRoundRect(
                        color = Color(0xFFB45339),
                        topLeft = Offset(wallX, h * 0.06f),
                        size = Size(wallW, h * 0.88f),
                        cornerRadius = CornerRadius(w * 0.04f),
                    )
                    // Раствор кирпичной кладки
                    val mortar = Color(0xFFE7D3C1)
                    val rows = 5
                    for (row in 1 until rows) {
                        val y = h * (0.06f + row * (0.88f / rows))
                        drawLine(mortar, Offset(wallX, y), Offset(wallX + wallW, y), strokeW * 0.55f)
                        val vOff = if (row % 2 == 0) wallW * 0.5f else wallW * 0.28f
                        drawLine(mortar, Offset(wallX + vOff, y - h * (0.88f / rows)), Offset(wallX + vOff, y), strokeW * 0.55f)
                    }
                    drawRoundRect(
                        color = Color(0xFF7C2D12),
                        topLeft = Offset(wallX, h * 0.06f),
                        size = Size(wallW, h * 0.88f),
                        cornerRadius = CornerRadius(w * 0.04f),
                        style = Stroke(strokeW * 0.65f),
                    )
                }

                // Траектория удара головой о стену: замах назад -> рывок -> СПЛЮЩИВАНИЕ -> отскок!
                val headR = w * 0.28f
                val hitX = wallX - headR * 0.78f
                val restX = w * 0.30f
                val (cx, sx, sy, rot) = when {
                    phase < 0.34f -> {
                        val k = phase / 0.34f
                        val ease = k * k
                        Quad4(restX - ease * w * 0.14f, 1f + ease * 0.06f, 1f - ease * 0.05f, -ease * 18f)
                    }
                    phase < 0.45f -> {
                        val k = (phase - 0.34f) / 0.11f
                        Quad4(restX - w * 0.14f + k * (hitX - (restX - w * 0.14f)), 1.14f, 0.88f, k * 24f)
                    }
                    phase < 0.56f -> {
                        val k = sin((phase - 0.45f) / 0.11f * PI).toFloat()
                        Quad4(hitX + wallShakeX * 0.5f, 1f - k * 0.24f, 1f + k * 0.24f, 22f * (1f - k * 0.3f))
                    }
                    else -> {
                        val k = (phase - 0.56f) / 0.44f
                        val bounce = sin(k * PI * 2.0).toFloat() * (1f - k) * w * 0.04f
                        val x = hitX + (restX - hitX) * (1f - (1f - k) * (1f - k)) + bounce
                        Quad4(x, 1f, 1f, 22f * (1f - k) - sin(k * PI * 3.0).toFloat() * (1f - k) * 9f)
                    }
                }
                val cy = h * 0.58f - abs(sin(phase * PI)).toFloat() * h * 0.06f

                // Искры, пыль и звёздочки в момент удара!
                if (phase in 0.43f..0.78f) {
                    val p = (phase - 0.43f) / 0.35f
                    val alpha = (1f - p).coerceIn(0f, 1f)
                    val burstX = wallX - w * 0.02f
                    val burstY = cy - headR * 0.25f
                    // Вспышка удара
                    drawCircle(Color(0xFFFEF08A).copy(alpha = alpha * 0.9f), headR * (0.28f + p * 0.55f), Offset(burstX, burstY))
                    // Разлетающиеся жёлтые звёздочки
                    for (i in 0 until 4) {
                        val ang = (PI * (0.72 + i * 0.25)).toFloat()
                        val dist = w * (0.08f + p * 0.26f)
                        val starPos = Offset(burstX + cos(ang) * dist, burstY + sin(ang) * dist - p * h * 0.14f)
                        drawCircle(Color(0xFFFACC15).copy(alpha = alpha), w * 0.042f, starPos)
                    }
                    // Пыль снизу
                    drawCircle(Color.White.copy(alpha = alpha * 0.65f), w * (0.05f + p * 0.06f), Offset(burstX - p * w * 0.12f, h * 0.80f))
                }

                // Колобок (с жёстким squash-and-stretch)
                translate(left = cx, top = cy) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        drawKolobokBody(headR, Offset.Zero, strokeW, angryTint = impactStrength > 0.2f)
                        // Злые/шальные глаза
                        val eyeY = -headR * 0.18f + rot * 0.01f
                        if (phase in 0.43f..0.64f) {
                            // Крестики в глазах при ударе X X
                            drawCrossEye(Offset(headR * 0.14f, eyeY), headR * 0.17f, ink, strokeW)
                            drawCrossEye(Offset(headR * 0.50f, eyeY - headR * 0.05f), headR * 0.14f, ink, strokeW)
                        } else {
                            drawCircle(ink, headR * 0.12f, Offset(headR * 0.18f, eyeY))
                            drawCircle(ink, headR * 0.12f, Offset(headR * 0.52f, eyeY))
                            drawLine(ink, Offset(headR * 0.02f, eyeY - headR * 0.28f), Offset(headR * 0.34f, eyeY - headR * 0.12f), strokeW, StrokeCap.Round)
                            drawLine(ink, Offset(headR * 0.38f, eyeY - headR * 0.12f), Offset(headR * 0.68f, eyeY - headR * 0.28f), strokeW, StrokeCap.Round)
                        }
                        // Кричащий рот при ударе / скривившийся в замахе
                        if (phase in 0.38f..0.66f) {
                            drawOval(Color(0xFF991B1B), Offset(headR * 0.16f, headR * 0.14f), Size(headR * 0.36f, headR * 0.28f))
                        } else {
                            val p = Path().apply {
                                moveTo(headR * 0.06f, headR * 0.38f)
                                quadraticTo(headR * 0.35f, headR * 0.12f, headR * 0.60f, headR * 0.36f)
                            }
                            drawPath(p, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                        }
                    }
                }
            }

            KolobokKind.FACEPALM -> {
                val r = w * 0.36f
                val slap = when {
                    phase < 0.28f -> phase / 0.28f
                    phase < 0.68f -> 1f
                    else -> 1f - (phase - 0.68f) / 0.32f
                }
                val headTiltY = if (phase in 0.28f..0.52f) sin((phase - 0.28f) / 0.24f * PI).toFloat() * h * 0.055f else 0f
                val cx = w * 0.50f
                val cy = h * 0.53f + headTiltY

                drawKolobokBody(r, Offset(cx, cy), strokeW)
                // Закрытые уставшие глаза
                drawLine(ink, Offset(cx - r * 0.46f, cy - r * 0.14f), Offset(cx - r * 0.16f, cy - r * 0.10f), strokeW, StrokeCap.Round)
                drawLine(ink, Offset(cx + r * 0.16f, cy - r * 0.10f), Offset(cx + r * 0.46f, cy - r * 0.14f), strokeW, StrokeCap.Round)
                // Печальный прямой рот
                drawLine(ink, Offset(cx - r * 0.24f, cy + r * 0.36f), Offset(cx + r * 0.24f, cy + r * 0.32f), strokeW, StrokeCap.Round)
                // Ладонь прилетает прямо в лоб!
                val handX = cx - r * 0.05f + (1f - slap) * w * 0.34f
                val handY = cy - r * 0.26f + (1f - slap) * h * 0.34f
                drawCircle(Color(0xFFFDE047), r * 0.38f, Offset(handX, handY))
                drawCircle(Color(0xFF92400E), r * 0.38f, Offset(handX, handY), style = Stroke(strokeW * 0.7f))
                // Линия шлепка
                if (phase in 0.27f..0.44f) {
                    val a = (1f - (phase - 0.27f) / 0.17f).coerceIn(0f, 1f)
                    drawLine(Color(0xFFFEF08A).copy(alpha = a), Offset(cx - r * 0.55f, cy - r * 0.62f), Offset(cx - r * 0.78f, cy - r * 0.85f), strokeW)
                    drawLine(Color(0xFFFEF08A).copy(alpha = a), Offset(cx + r * 0.52f, cy - r * 0.64f), Offset(cx + r * 0.74f, cy - r * 0.88f), strokeW)
                }
            }

            KolobokKind.CRAZY -> {
                val r = w * 0.36f
                val wave = sin(phase * 2.0 * PI).toFloat()
                val wave2 = cos(phase * 4.0 * PI).toFloat()
                val cx = w * 0.50f + wave * w * 0.06f
                val cy = h * 0.52f + abs(wave2) * -h * 0.06f
                translate(left = cx, top = cy) {
                    drawKolobokBody(r, Offset.Zero, strokeW)
                    // Разноразмерные бегающие глаза!
                    drawCircle(Color.White, r * 0.26f, Offset(-r * 0.34f, -r * 0.18f))
                    drawCircle(ink, r * 0.26f, Offset(-r * 0.34f, -r * 0.18f), style = Stroke(strokeW * 0.55f))
                    drawCircle(ink, r * 0.10f, Offset(-r * 0.34f + cos(phase * 2.0 * PI).toFloat() * r * 0.11f, -r * 0.18f + sin(phase * 2.0 * PI).toFloat() * r * 0.11f))

                    drawCircle(Color.White, r * 0.19f, Offset(r * 0.36f, -r * 0.26f))
                    drawCircle(ink, r * 0.19f, Offset(r * 0.36f, -r * 0.26f), style = Stroke(strokeW * 0.55f))
                    drawCircle(ink, r * 0.08f, Offset(r * 0.36f + cos(-phase * 4.0 * PI).toFloat() * r * 0.08f, -r * 0.26f + sin(-phase * 4.0 * PI).toFloat() * r * 0.08f))

                    // Кривой смешной рот с болтающимся языком
                    val p = Path().apply {
                        moveTo(-r * 0.44f, r * 0.24f)
                        quadraticTo(0f, r * 0.68f, r * 0.44f, r * 0.18f)
                    }
                    drawPath(p, Color(0xFF991B1B), style = Stroke(strokeW * 1.4f, cap = StrokeCap.Round))
                    drawRoundRect(
                        Color(0xFFFB7185),
                        Offset(r * 0.08f + wave * r * 0.12f, r * 0.26f),
                        Size(r * 0.28f, r * 0.40f),
                        CornerRadius(r * 0.14f),
                    )
                }
            }

            KolobokKind.DANCE -> {
                val r = w * 0.33f
                val sway = sin(phase * 2.0 * PI).toFloat()
                val bounce = abs(cos(phase * 2.0 * PI)).toFloat()
                val cx = w * 0.50f + sway * w * 0.10f
                val cy = h * 0.56f - bounce * h * 0.12f
                // Танцующие руки!
                drawLine(Color(0xFFCA8A04), Offset(cx - r * 0.85f, cy), Offset(cx - r * 1.32f, cy - sway * r * 0.62f - r * 0.15f), strokeW * 1.6f, StrokeCap.Round)
                drawLine(Color(0xFFCA8A04), Offset(cx + r * 0.85f, cy), Offset(cx + r * 1.32f, cy + sway * r * 0.62f - r * 0.15f), strokeW * 1.6f, StrokeCap.Round)
                drawKolobokBody(r, Offset(cx, cy), strokeW)
                // Счастливые дужки-глаза и улыбка
                drawLine(ink, Offset(cx - r * 0.42f, cy - r * 0.16f), Offset(cx - r * 0.16f, cy - r * 0.24f), strokeW, StrokeCap.Round)
                drawLine(ink, Offset(cx + r * 0.16f, cy - r * 0.24f), Offset(cx + r * 0.42f, cy - r * 0.16f), strokeW, StrokeCap.Round)
                val smile = Path().apply {
                    moveTo(cx - r * 0.40f, cy + r * 0.14f)
                    quadraticTo(cx, cy + r * 0.60f, cx + r * 0.40f, cy + r * 0.14f)
                    close()
                }
                drawPath(smile, Color(0xFFB91C1C))
                // Нота сверху!
                val noteY = h * 0.18f - bounce * h * 0.08f
                drawCircle(Color(0xFF22C55E), w * 0.055f, Offset(w * 0.80f, noteY + h * 0.08f))
                drawLine(Color(0xFF22C55E), Offset(w * 0.845f, noteY + h * 0.08f), Offset(w * 0.845f, noteY - h * 0.08f), strokeW * 0.85f)
                drawLine(Color(0xFF22C55E), Offset(w * 0.845f, noteY - h * 0.08f), Offset(w * 0.94f, noteY - h * 0.04f), strokeW * 0.85f)
            }

            KolobokKind.HI -> {
                val r = w * 0.34f
                val wave = sin(phase * 4.0 * PI).toFloat()
                val bounce = abs(sin(phase * 2.0 * PI)).toFloat()
                val cx = w * 0.44f
                val cy = h * 0.56f - bounce * h * 0.08f
                drawKolobokBody(r, Offset(cx, cy), strokeW)
                drawCircle(ink, r * 0.12f, Offset(cx - r * 0.30f, cy - r * 0.14f))
                drawCircle(ink, r * 0.12f, Offset(cx + r * 0.30f, cy - r * 0.14f))
                val smile = Path().apply {
                    moveTo(cx - r * 0.36f, cy + r * 0.16f)
                    quadraticTo(cx, cy + r * 0.52f, cx + r * 0.36f, cy + r * 0.16f)
                }
                drawPath(smile, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                // Машущая ручка!
                val handX = cx + r * 1.12f + wave * w * 0.10f
                val handY = cy - r * 0.48f - abs(wave) * h * 0.06f
                drawLine(Color(0xFFCA8A04), Offset(cx + r * 0.78f, cy + r * 0.12f), Offset(handX, handY), strokeW * 1.6f, StrokeCap.Round)
                drawCircle(Color(0xFFFDE047), r * 0.25f, Offset(handX, handY))
                drawCircle(Color(0xFF92400E), r * 0.25f, Offset(handX, handY), style = Stroke(strokeW * 0.6f))
            }

            KolobokKind.HELP -> {
                val r = w * 0.33f
                val shake = sin(phase * 6.0 * PI).toFloat() * w * 0.045f
                val cx = w * 0.50f + shake
                val cy = h * 0.56f
                // Две панически машущие руки
                val armY = cy - r * 0.90f + sin(phase * 4.0 * PI).toFloat() * r * 0.22f
                drawLine(Color(0xFFCA8A04), Offset(cx - r * 0.75f, cy), Offset(cx - r * 1.12f, armY), strokeW * 1.5f, StrokeCap.Round)
                drawLine(Color(0xFFCA8A04), Offset(cx + r * 0.75f, cy), Offset(cx + r * 1.12f, armY), strokeW * 1.5f, StrokeCap.Round)
                drawKolobokBody(r, Offset(cx, cy), strokeW)
                drawCircle(Color.White, r * 0.24f, Offset(cx - r * 0.32f, cy - r * 0.18f))
                drawCircle(Color.White, r * 0.24f, Offset(cx + r * 0.32f, cy - r * 0.18f))
                drawCircle(ink, r * 0.10f, Offset(cx - r * 0.32f, cy - r * 0.18f))
                drawCircle(ink, r * 0.10f, Offset(cx + r * 0.32f, cy - r * 0.18f))
                drawOval(Color(0xFF991B1B), Offset(cx - r * 0.26f, cy + r * 0.14f), Size(r * 0.52f, r * 0.42f))
                // Мигающий красный восклицательный знак сверху
                val pulse = 0.65f + 0.35f * abs(sin(phase * 2.0 * PI)).toFloat()
                drawLine(Color(0xFFEF4444).copy(alpha = pulse), Offset(cx, h * 0.06f), Offset(cx, h * 0.19f), strokeW * 1.45f, StrokeCap.Round)
                drawCircle(Color(0xFFEF4444).copy(alpha = pulse), strokeW * 0.85f, Offset(cx, h * 0.25f))
            }

            KolobokKind.YES -> {
                val r = w * 0.36f
                val nod = sin(phase * 4.0 * PI).toFloat()
                val cx = w * 0.50f
                val cy = h * 0.52f + nod * h * 0.09f
                val sy = 1f - abs(nod) * 0.08f
                translate(left = cx, top = cy) {
                    scale(scaleX = 1f + abs(nod) * 0.06f, scaleY = sy, pivot = Offset.Zero) {
                        drawKolobokBody(r, Offset.Zero, strokeW)
                        drawCircle(ink, r * 0.12f, Offset(-r * 0.30f, -r * 0.14f + nod * r * 0.14f))
                        drawCircle(ink, r * 0.12f, Offset(r * 0.30f, -r * 0.14f + nod * r * 0.14f))
                        val smile = Path().apply {
                            moveTo(-r * 0.36f, r * 0.18f)
                            quadraticTo(0f, r * 0.54f, r * 0.36f, r * 0.18f)
                        }
                        drawPath(smile, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
                    }
                }
                // Зелёная галочка сверху
                val ck = Path().apply {
                    moveTo(w * 0.72f, h * 0.22f)
                    lineTo(w * 0.80f, h * 0.30f)
                    lineTo(w * 0.94f, h * 0.14f)
                }
                drawPath(ck, Color(0xFF22C55E), style = Stroke(strokeW * 1.3f, cap = StrokeCap.Round))
            }

            KolobokKind.NO -> {
                val r = w * 0.36f
                val shake = sin(phase * 4.0 * PI).toFloat()
                val cx = w * 0.50f + shake * w * 0.09f
                val cy = h * 0.53f
                drawKolobokBody(r, Offset(cx, cy), strokeW)
                drawCircle(ink, r * 0.12f, Offset(cx - r * 0.30f + shake * r * 0.18f, cy - r * 0.14f))
                drawCircle(ink, r * 0.12f, Offset(cx + r * 0.30f + shake * r * 0.18f, cy - r * 0.14f))
                drawLine(ink, Offset(cx - r * 0.44f, cy - r * 0.34f), Offset(cx - r * 0.12f, cy - r * 0.24f), strokeW, StrokeCap.Round)
                drawLine(ink, Offset(cx + r * 0.44f, cy - r * 0.34f), Offset(cx + r * 0.12f, cy - r * 0.24f), strokeW, StrokeCap.Round)
                val frown = Path().apply {
                    moveTo(cx - r * 0.32f, cy + r * 0.38f)
                    quadraticTo(cx, cy + r * 0.10f, cx + r * 0.32f, cy + r * 0.38f)
                }
                drawPath(frown, ink, style = Stroke(strokeW, cap = StrokeCap.Round))
            }

            else -> Unit
        }
    }
}

private data class Quad4(val x: Float, val sx: Float, val sy: Float, val rot: Float)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawKolobokBody(
    r: Float,
    center: Offset,
    strokeW: Float,
    angryTint: Boolean = false,
) {
    val colors = if (angryTint) {
        listOf(Color(0xFFFEE2E2), Color(0xFFFB923C), Color(0xFFDC2626))
    } else {
        listOf(Color(0xFFFEF9C3), Color(0xFFFACC15), Color(0xFFCA8A04))
    }
    drawCircle(
        brush = Brush.radialGradient(colors, center = Offset(center.x - r * 0.28f, center.y - r * 0.30f), radius = r * 1.4f),
        radius = r,
        center = center,
    )
    drawCircle(color = Color(0x66713F12), radius = r, center = center, style = Stroke(width = strokeW * 0.65f))
    drawCircle(color = Color(0x77FFFFFF), radius = r * 0.23f, center = Offset(center.x - r * 0.32f, center.y - r * 0.34f))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCrossEye(
    center: Offset,
    half: Float,
    color: Color,
    strokeW: Float,
) {
    drawLine(color, Offset(center.x - half, center.y - half), Offset(center.x + half, center.y + half), strokeW * 1.05f, StrokeCap.Round)
    drawLine(color, Offset(center.x + half, center.y - half), Offset(center.x - half, center.y + half), strokeW * 1.05f, StrokeCap.Round)
}

@Composable
private fun ClassicFallbackKolobokCanvas(
    kind: KolobokKind,
    phase: Float,
    runAnim: Boolean,
    size: Dp,
    modifier: Modifier,
) {
    val wave = sin(phase * 2.0 * PI).toFloat()
    val bounceY = when (kind) {
        KolobokKind.LAUGH, KolobokKind.PARTY, KolobokKind.THUMBS_UP -> -abs(wave) * 4.5f
        KolobokKind.ROFL -> -abs(wave) * 3.8f
        KolobokKind.SLEEP -> wave * 1.6f
        else -> wave * 1.5f
    }
    val tiltDeg = when (kind) {
        KolobokKind.ROFL -> wave * 22f
        KolobokKind.ANGRY -> wave * 9f
        KolobokKind.WINK, KolobokKind.TONGUE, KolobokKind.COOL -> wave * 7f
        else -> wave * 3.5f
    }
    val pulseScale = when (kind) {
        KolobokKind.LOVE, KolobokKind.HEART, KolobokKind.FIRE -> 1f + wave * 0.10f
        else -> 1f
    }
    val blink = runAnim && (phase in 0.86f..0.93f)

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = bounceY
                rotationZ = tiltDeg
                scaleX = pulseScale
                scaleY = pulseScale
            },
    ) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.44f
        val cx = w * 0.5f
        val cy = h * 0.52f
        val strokeW = (w * 0.06f).coerceAtLeast(1.4f)

        if (kind == KolobokKind.HEART) {
            val path = Path().apply {
                moveTo(cx, cy + r * 0.82f)
                cubicTo(cx - r * 1.25f, cy + r * 0.1f, cx - r * 0.95f, cy - r * 0.95f, cx, cy - r * 0.25f)
                cubicTo(cx + r * 0.95f, cy - r * 0.95f, cx + r * 1.25f, cy + r * 0.1f, cx, cy + r * 0.82f)
                close()
            }
            drawPath(path, Brush.radialGradient(listOf(Color(0xFFFF6B8A), Color(0xFFDC2626)), Offset(cx - r * 0.2f, cy - r * 0.2f), r * 1.3f))
            return@Canvas
        }
        if (kind == KolobokKind.FIRE) {
            val outer = Path().apply {
                moveTo(cx, cy - r * 1.05f)
                cubicTo(cx + r * 0.85f, cy - r * 0.2f, cx + r * 0.95f, cy + r * 0.85f, cx, cy + r * 0.95f)
                cubicTo(cx - r * 0.95f, cy + r * 0.85f, cx - r * 0.85f, cy - r * 0.2f, cx, cy - r * 1.05f)
                close()
            }
            drawPath(outer, Brush.verticalGradient(listOf(Color(0xFFFACC15), Color(0xFFEA580C))))
            drawCircle(Color(0xFFFEF08A), radius = r * 0.36f, center = Offset(cx, cy + r * 0.35f))
            return@Canvas
        }

        drawKolobokBody(r, Offset(cx, cy), strokeW, angryTint = kind == KolobokKind.ANGRY)

        if (kind == KolobokKind.ANGEL) {
            drawOval(
                color = Color(0xFF38BDF8),
                topLeft = Offset(cx - r * 0.62f, cy - r * 1.24f),
                size = Size(r * 1.24f, r * 0.30f),
                style = Stroke(width = strokeW),
            )
        }

        val ink = Color(0xFF1E293B)
        val eyeY = cy - r * 0.16f
        val leftX = cx - r * 0.32f
        val rightX = cx + r * 0.32f
        val eyeR = r * 0.12f

        when (kind) {
            KolobokKind.COOL -> {
                drawRoundRect(ink, Offset(cx - r * 0.72f, eyeY - r * 0.18f), Size(r * 0.64f, r * 0.36f), CornerRadius(r * 0.14f))
                drawRoundRect(ink, Offset(cx + r * 0.08f, eyeY - r * 0.18f), Size(r * 0.64f, r * 0.36f), CornerRadius(r * 0.14f))
                drawLine(ink, Offset(cx - r * 0.08f, eyeY - r * 0.04f), Offset(cx + r * 0.08f, eyeY - r * 0.04f), strokeW)
            }
            KolobokKind.LOVE -> {
                drawCircle(Color(0xFFEF4444), eyeR * 1.35f, Offset(leftX, eyeY))
                drawCircle(Color(0xFFEF4444), eyeR * 1.35f, Offset(rightX, eyeY))
            }
            KolobokKind.SLEEP -> {
                drawLine(ink, Offset(leftX - eyeR, eyeY), Offset(leftX + eyeR, eyeY), strokeW, StrokeCap.Round)
                drawLine(ink, Offset(rightX - eyeR, eyeY), Offset(rightX + eyeR, eyeY), strokeW, StrokeCap.Round)
            }
            KolobokKind.WINK -> {
                drawCircle(ink, eyeR, Offset(leftX, eyeY))
                drawLine(ink, Offset(rightX - eyeR * 1.2f, eyeY), Offset(rightX + eyeR * 1.2f, eyeY), strokeW, StrokeCap.Round)
            }
            KolobokKind.SURPRISED -> {
                drawCircle(Color.White, eyeR * 1.8f, Offset(leftX, eyeY))
                drawCircle(ink, eyeR * 0.85f, Offset(leftX, eyeY))
                drawCircle(Color.White, eyeR * 1.35f, Offset(rightX, eyeY))
                drawCircle(ink, eyeR * 0.7f, Offset(rightX, eyeY))
            }
            else -> {
                if (blink) {
                    drawLine(ink, Offset(leftX - eyeR, eyeY), Offset(leftX + eyeR, eyeY), strokeW, StrokeCap.Round)
                    drawLine(ink, Offset(rightX - eyeR, eyeY), Offset(rightX + eyeR, eyeY), strokeW, StrokeCap.Round)
                } else {
                    drawCircle(ink, eyeR, Offset(leftX, eyeY))
                    drawCircle(ink, eyeR, Offset(rightX, eyeY))
                }
            }
        }

        val mouthY = cy + r * 0.24f
        when (kind) {
            KolobokKind.LAUGH, KolobokKind.ROFL, KolobokKind.PARTY -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.44f, mouthY - r * 0.04f)
                    quadraticTo(cx, mouthY + r * 0.56f, cx + r * 0.44f, mouthY - r * 0.04f)
                    close()
                }
                drawPath(p, Color(0xFFB91C1C))
            }
            KolobokKind.SURPRISED, KolobokKind.SLEEP -> drawCircle(ink, r * 0.18f, Offset(cx, mouthY + r * 0.1f))
            KolobokKind.CRY, KolobokKind.ANGRY -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.34f, mouthY + r * 0.24f)
                    quadraticTo(cx, mouthY - r * 0.14f, cx + r * 0.34f, mouthY + r * 0.24f)
                }
                drawPath(p, ink, style = Stroke(width = strokeW, cap = StrokeCap.Round))
            }
            KolobokKind.TONGUE -> {
                drawLine(ink, Offset(cx - r * 0.32f, mouthY), Offset(cx + r * 0.32f, mouthY), strokeW, StrokeCap.Round)
                drawRoundRect(Color(0xFFFB7185), Offset(cx - r * 0.15f, mouthY), Size(r * 0.30f, r * 0.36f), CornerRadius(r * 0.15f))
            }
            else -> {
                val p = Path().apply {
                    moveTo(cx - r * 0.38f, mouthY)
                    quadraticTo(cx, mouthY + r * 0.38f, cx + r * 0.38f, mouthY)
                }
                drawPath(p, ink, style = Stroke(width = strokeW, cap = StrokeCap.Round))
            }
        }
    }
}
