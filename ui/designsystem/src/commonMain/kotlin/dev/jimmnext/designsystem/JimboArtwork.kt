package dev.jimmnext.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Настроения / позы живого маскота Jimbo (1A · Chat Buddy).
 * Используются на экране входа, блокировке, в настройках, стикерах и мини-эмодзи.
 */
@Immutable
enum class JimboMood {
    IDLE,
    WAVE,
    HAPPY,
    PARTY,
    COVER_EYES,
    SQUINT,
    SHY,
    SAD,
    DIZZY,
    THINK,
    LOVE,
    SLEEP,
    COOL,
    FIRE,
    COFFEE,
    WALL,
    FACEPALM,
    THUMBS_UP,
}

/**
 * Официальная плоская иконка бренда Jimbo (1D · Flat Classic) на чистом KMP Canvas.
 * Побитово совпадает с Android Adaptive Icon и Desktop-иконкой, без растровых потерь.
 */
@Composable
fun JimboIcon1D(
    size: Dp = 64.dp,
    showBackground: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 512f
        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            if (showBackground) {
                drawRoundRect(
                    color = Color(0xFF0B141A),
                    topLeft = Offset.Zero,
                    size = Size(512f, 512f),
                    cornerRadius = CornerRadius(116f, 116f),
                )
            }
            val leftLeaf = Path().apply {
                moveTo(256f, 148f)
                cubicTo(252f, 104f, 214f, 70f, 174f, 84f)
                cubicTo(180f, 124f, 216f, 146f, 256f, 148f)
                close()
            }
            val rightLeaf = Path().apply {
                moveTo(256f, 148f)
                cubicTo(264f, 102f, 304f, 68f, 344f, 88f)
                cubicTo(332f, 126f, 294f, 146f, 256f, 148f)
                close()
            }
            drawPath(leftLeaf, Color(0xFFFBBF24))
            drawPath(rightLeaf, Color(0xFFFB923C))

            val bubble = Path().apply {
                moveTo(98f, 256f)
                cubicTo(98f, 172f, 162f, 142f, 256f, 142f)
                cubicTo(350f, 142f, 414f, 172f, 414f, 266f)
                cubicTo(414f, 360f, 348f, 400f, 256f, 400f)
                cubicTo(216f, 400f, 184f, 392f, 158f, 378f)
                lineTo(98f, 416f)
                lineTo(120f, 344f)
                cubicTo(105f, 318f, 98f, 288f, 98f, 256f)
                close()
            }
            clipPath(bubble) {
                drawRect(Color(0xFF22C55E), Offset(70f, 120f), Size(380f, 330f))
                val shadow = Path().apply {
                    moveTo(120f, 364f)
                    cubicTo(180f, 398f, 296f, 404f, 420f, 264f)
                    lineTo(440f, 430f)
                    lineTo(80f, 430f)
                    close()
                }
                drawPath(shadow, Color(0xFF16A34A))
                drawOval(Color(0xFF4ADE80), Offset(112f, 156f), Size(168f, 52f))
            }
            drawOval(Color.White, Offset(170f, 225f), Size(68f, 78f))
            drawOval(Color.White, Offset(274f, 225f), Size(68f, 78f))
            drawCircle(Color(0xFF0B141A), 18f, Offset(212f, 264f))
            drawCircle(Color(0xFF0B141A), 18f, Offset(316f, 264f))
            drawCircle(Color.White, 6f, Offset(219f, 254f))
            drawCircle(Color.White, 6f, Offset(323f, 254f))
            val smile = Path().apply {
                moveTo(214f, 330f)
                quadraticTo(256f, 370f, 298f, 330f)
            }
            drawPath(smile, Color(0xFF0B141A), style = Stroke(width = 18f, cap = StrokeCap.Round))
        }
    }
}

/**
 * Живой дружелюбный маскот Jimbo (1A · Chat Buddy) с мини-ригом частей тела:
 * моргание, трекинг зрачков, инерция хохолка, мимика бровей/рта и тематические пропсы (`JimboMood`).
 * Полностью pure-KMP GPU Canvas с уважением к `reducedMotion` (ADR-004).
 */
@Composable
fun JimboMascot1A(
    size: Dp = 96.dp,
    animate: Boolean = true,
    mood: JimboMood = JimboMood.IDLE,
    lookTarget: Offset = Offset.Zero,
    tapTrigger: Int = 0,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalJimmMetrics.current.reducedMotion || !animate
    val scope = rememberCoroutineScope()
    val entryScale = remember { Animatable(if (reduced) 1f else 0.52f) }
    val jump = remember { Animatable(if (reduced) 0f else -28f) }
    val tilt = remember { Animatable(if (reduced) 0f else -10f) }
    val moodPop = remember { Animatable(1f) }
    val interaction = remember { MutableInteractionSource() }

    LaunchedEffect(reduced) {
        if (!reduced) {
            launch { entryScale.animateTo(1f, JimmMotion.bouncyPop(false)) }
            launch { jump.animateTo(0f, JimmMotion.bouncyPop(false)) }
            launch { tilt.animateTo(0f, JimmMotion.bouncyPop(false)) }
        } else {
            entryScale.snapTo(1f)
            jump.snapTo(0f)
            tilt.snapTo(0f)
        }
    }

    // Реактивный прыжок при смене эмоции или внешнем триггере
    LaunchedEffect(mood, tapTrigger) {
        if (!reduced && (tapTrigger > 0 || mood != JimboMood.IDLE)) {
            launch {
                moodPop.snapTo(1.13f)
                moodPop.animateTo(1f, JimmMotion.bouncyPop(false))
            }
            if (tapTrigger > 0) {
                launch {
                    jump.snapTo(-26f)
                    jump.animateTo(0f, JimmMotion.bouncyPop(false))
                }
                launch {
                    tilt.snapTo(if (tapTrigger % 2 == 0) 12f else -12f)
                    tilt.animateTo(0f, JimmMotion.bouncyPop(false))
                }
            }
        }
    }

    val phase = if (!reduced) {
        val transition = rememberInfiniteTransition(label = "jimboRigLoop")
        val cycle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "jimboRigPhase",
        )
        cycle
    } else 0.12f

    // Вычисляем плавные фазовые волны из ОДНОГО infinite transition (экономия кадров!)
    val rad = phase * 2f * PI.toFloat()
    val bobAmp = when (mood) {
        JimboMood.PARTY, JimboMood.FIRE -> 9f
        JimboMood.HAPPY, JimboMood.WAVE, JimboMood.THUMBS_UP -> 6.5f
        JimboMood.SLEEP -> 3.5f
        JimboMood.WALL -> 4f
        else -> 5f
    }
    val bobOffset = if (reduced) 0f else sin(rad * 2f) * bobAmp
    val wobbleAmp = when (mood) {
        JimboMood.PARTY -> 6.5f
        JimboMood.DIZZY -> 7.5f
        JimboMood.WALL -> 2f
        JimboMood.SLEEP -> 2.2f
        else -> 3.2f
    }
    val wobble = if (reduced) 0f else sin(rad) * wobbleAmp
    // Удар о стену в режиме WALL
    val wallSwing = if (mood == JimboMood.WALL && !reduced) {
        val w = (phase * 3f) % 1f
        when {
            w < 0.58f -> -sin((w / 0.58f) * PI.toFloat() * 0.5f) * 26f
            w < 0.72f -> -26f + ((w - 0.58f) / 0.14f) * 62f
            else -> 36f * (1f - (w - 0.72f) / 0.28f)
        }
    } else 0f

    // Инерционный наклон хохолка (чуть отстаёт от тела)
    val tuftAngle = if (reduced) 0f else sin(rad - 0.7f) * (if (mood == JimboMood.PARTY) 14f else 7.5f)
    // Мягкое моргание каждые 3.6 сек (в районе phase 0.82..0.90)
    val blinkAmount = if (reduced) 0f else {
        val b = when {
            phase in 0.82f..0.86f -> (phase - 0.82f) / 0.04f
            phase in 0.86f..0.90f -> 1f - (phase - 0.86f) / 0.04f
            else -> 0f
        }
        b.coerceIn(0f, 1f)
    }

    val effectiveLook = remember(lookTarget, phase, mood, reduced) {
        if (lookTarget != Offset.Zero) {
            Offset(lookTarget.x.coerceIn(-1f, 1f), lookTarget.y.coerceIn(-1f, 1f))
        } else if (reduced) {
            Offset.Zero
        } else when (mood) {
            JimboMood.THINK -> Offset(0.55f, -0.55f)
            JimboMood.WALL -> Offset(0.7f, 0f)
            JimboMood.SAD -> Offset(0f, 0.55f)
            JimboMood.IDLE -> Offset(sin(rad) * 0.35f, cos(rad * 2f) * 0.12f)
            else -> Offset.Zero
        }
    }

    val baseClickModifier = Modifier.clickable(interactionSource = interaction, indication = null) {
        if (!reduced) {
            scope.launch {
                jump.snapTo(-32f)
                jump.animateTo(0f, JimmMotion.bouncyPop(false))
            }
            scope.launch {
                tilt.snapTo(-14f)
                tilt.animateTo(0f, JimmMotion.bouncyPop(false))
            }
            scope.launch {
                entryScale.snapTo(1.16f)
                entryScale.animateTo(1f, JimmMotion.bouncyPop(false))
            }
        }
        onTap?.invoke()
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(baseClickModifier)
            .graphicsLayer {
                val tx = if (mood == JimboMood.WALL) wallSwing else 0f
                translationX = tx
                translationY = bobOffset + jump.value
                rotationZ = wobble + tilt.value + if (mood == JimboMood.WALL) wallSwing * 0.25f else 0f
                val wallSquash = if (mood == JimboMood.WALL && wallSwing > 24f) 0.12f else 0f
                val stretch = 1f + (bobOffset + jump.value * 0.45f) * 0.007f
                val sc = entryScale.value * moodPop.value
                scaleX = ((sc / stretch) - wallSquash).coerceIn(0.45f, 1.35f)
                scaleY = ((sc * stretch) + wallSquash * 0.8f).coerceIn(0.45f, 1.35f)
            },
    ) {
        val s = this.size.minDimension / 512f
        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            // Задние эффекты (огонь для FIRE)
            if (mood == JimboMood.FIRE) {
                drawJimboFireBack(phase, reduced)
            }
            // Кирпичная стена для WALL
            if (mood == JimboMood.WALL) {
                drawJimboBrickWall(wallSwing > 22f)
            }

            // Инерционный золотисто-оранжевый вихор
            rotate(degrees = tuftAngle, pivot = Offset(260f, 150f)) {
                val tuftMain = Path().apply {
                    moveTo(244f, 152f)
                    cubicTo(230f, 100f, 260f, 66f, 294f, 84f)
                    cubicTo(278f, 104f, 272f, 126f, 268f, 152f)
                    close()
                }
                val tuftSide = Path().apply {
                    moveTo(266f, 150f)
                    cubicTo(276f, 112f, 314f, 88f, 344f, 112f)
                    cubicTo(320f, 124f, 298f, 138f, 286f, 154f)
                    close()
                }
                drawPath(
                    tuftMain,
                    Brush.linearGradient(
                        listOf(Color(0xFFFDE047), Color(0xFFF59E0B)),
                        Offset(235f, 75f),
                        Offset(290f, 150f),
                    ),
                )
                drawPath(tuftSide, Color(0xFFFB923C))
            }

            // Праздничный колпак для PARTY
            if (mood == JimboMood.PARTY) {
                drawPartyHat(phase, reduced)
            }

            // Тело (классический зелёный пузырь-маскот Jimbo 1A)
            val body = Path().apply {
                moveTo(96f, 254f)
                cubicTo(96f, 172f, 162f, 142f, 256f, 142f)
                cubicTo(350f, 142f, 416f, 172f, 416f, 266f)
                cubicTo(416f, 360f, 350f, 400f, 256f, 400f)
                cubicTo(216f, 400f, 182f, 392f, 156f, 378f)
                lineTo(98f, 418f)
                lineTo(118f, 346f)
                cubicTo(103f, 318f, 96f, 288f, 96f, 254f)
                close()
            }
            val bodyColors = when (mood) {
                JimboMood.FIRE -> listOf(Color(0xFF86EFAC), Color(0xFF22C55E), Color(0xFF0E7A3E))
                JimboMood.SAD -> listOf(Color(0xFF4ADE80), Color(0xFF1EA855), Color(0xFF0D5C34))
                else -> listOf(Color(0xFF4ADE80), Color(0xFF22C55E), Color(0xFF0F7B43))
            }
            drawPath(
                body,
                Brush.radialGradient(
                    colors = bodyColors,
                    center = Offset(198f, 196f),
                    radius = 290f,
                ),
            )
            // Мягкий блик
            drawOval(Color(0x55DCFCE7), Offset(132f, 164f), Size(146f, 42f))

            // Румянец с пульсацией в LOVE / SHY / HAPPY
            val blushAlpha = when (mood) {
                JimboMood.LOVE, JimboMood.SHY -> (0.72f + if (reduced) 0f else abs(sin(rad * 2f)) * 0.24f)
                JimboMood.PARTY, JimboMood.HAPPY -> 0.68f
                JimboMood.SAD -> 0.28f
                else -> 0.56f
            }
            val blushColor = Color(0xFFFB7185).copy(alpha = blushAlpha)
            drawOval(blushColor, Offset(140f, 294f), Size(46f, 25f))
            drawOval(blushColor, Offset(326f, 294f), Size(46f, 25f))

            // Брови
            drawJimboBrows(mood)

            // Глаза (живой трекинг + моргание + особые формы!)
            drawJimboEyes(mood, effectiveLook, blinkAmount, phase, reduced)

            // Очки для COOL
            if (mood == JimboMood.COOL) {
                drawCoolSunglasses(phase, reduced)
            }

            // Рот (морфинг по эмоции)
            drawJimboMouth(mood, phase, reduced)

            // Передние пропсы / ручки / эффекты
            when (mood) {
                JimboMood.WAVE -> drawWavingHand(phase, reduced)
                JimboMood.COVER_EYES -> drawCoveringHands(peek = false, phase = phase, reduced = reduced)
                JimboMood.SQUINT -> drawCoveringHands(peek = true, phase = phase, reduced = reduced)
                JimboMood.FACEPALM -> drawFacepalmHand(phase, reduced)
                JimboMood.THUMBS_UP -> drawThumbsUpProp(phase, reduced)
                JimboMood.COFFEE -> drawCoffeeProp(phase, reduced)
                JimboMood.LOVE -> drawFloatingHearts(phase, reduced)
                JimboMood.PARTY -> drawPartyConfetti(phase, reduced)
                JimboMood.SLEEP -> drawSleepZzz(phase, reduced)
                JimboMood.THINK -> drawThinkDots(phase, reduced)
                JimboMood.DIZZY -> drawDizzyStars(phase, reduced)
                else -> Unit
            }
        }
    }
}

private fun DrawScope.drawJimboBrows(mood: JimboMood) {
    val ink = Color(0xFF062112)
    val st = Stroke(width = 11f, cap = StrokeCap.Round)
    val (lPath, rPath) = when (mood) {
        JimboMood.SAD, JimboMood.SHY -> Path().apply {
            moveTo(176f, 222f); quadraticTo(202f, 214f, 228f, 204f)
        } to Path().apply {
            moveTo(284f, 204f); quadraticTo(310f, 214f, 336f, 222f)
        }
        JimboMood.WALL, JimboMood.FIRE -> Path().apply {
            moveTo(178f, 206f); quadraticTo(206f, 218f, 232f, 224f)
        } to Path().apply {
            moveTo(280f, 224f); quadraticTo(306f, 218f, 334f, 206f)
        }
        JimboMood.THINK -> Path().apply {
            moveTo(178f, 218f); quadraticTo(206f, 214f, 228f, 218f)
        } to Path().apply {
            moveTo(282f, 204f); quadraticTo(306f, 188f, 334f, 206f)
        }
        JimboMood.PARTY, JimboMood.HAPPY, JimboMood.WAVE, JimboMood.THUMBS_UP -> Path().apply {
            moveTo(178f, 208f); quadraticTo(204f, 190f, 230f, 204f)
        } to Path().apply {
            moveTo(282f, 204f); quadraticTo(308f, 190f, 334f, 208f)
        }
        JimboMood.COOL, JimboMood.SLEEP -> return
        else -> Path().apply {
            moveTo(180f, 218f); quadraticTo(206f, 202f, 228f, 214f)
        } to Path().apply {
            moveTo(284f, 214f); quadraticTo(306f, 202f, 332f, 218f)
        }
    }
    drawPath(lPath, ink, style = st)
    drawPath(rPath, ink, style = st)
}

private fun DrawScope.drawJimboEyes(
    mood: JimboMood,
    look: Offset,
    blinkAmount: Float,
    phase: Float,
    reduced: Boolean,
) {
    val ink = Color(0xFF0A1217)
    val lineStroke = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (mood) {
        JimboMood.SLEEP -> {
            drawPath(Path().apply { moveTo(178f, 264f); quadraticTo(204f, 286f, 232f, 264f) }, ink, style = lineStroke)
            drawPath(Path().apply { moveTo(280f, 264f); quadraticTo(308f, 286f, 334f, 264f) }, ink, style = lineStroke)
        }
        JimboMood.HAPPY, JimboMood.PARTY -> {
            drawPath(Path().apply { moveTo(178f, 272f); quadraticTo(204f, 236f, 232f, 272f) }, ink, style = lineStroke)
            drawPath(Path().apply { moveTo(280f, 272f); quadraticTo(308f, 236f, 334f, 272f) }, ink, style = lineStroke)
        }
        JimboMood.WALL -> {
            // Зажмуренные > <
            drawPath(Path().apply { moveTo(182f, 244f); lineTo(224f, 264f); lineTo(182f, 284f) }, ink, style = lineStroke)
            drawPath(Path().apply { moveTo(330f, 244f); lineTo(288f, 264f); lineTo(330f, 284f) }, ink, style = lineStroke)
        }
        JimboMood.LOVE -> {
            val beat = if (reduced) 1f else 1f + abs(sin(phase * 4f * PI.toFloat())) * 0.14f
            drawMiniHeart(Offset(204f, 264f), 32f * beat, Color(0xFFF43F5E))
            drawMiniHeart(Offset(308f, 264f), 32f * beat, Color(0xFFF43F5E))
        }
        JimboMood.DIZZY -> {
            val spin = if (reduced) 0f else phase * 360f * 2f
            drawSpiralEye(Offset(204f, 264f), spin, ink)
            drawSpiralEye(Offset(308f, 264f), -spin, ink)
        }
        JimboMood.FACEPALM -> {
            // Один глаз виден, второй прикрыт рукой
            drawOval(Color(0xFFF8FAFC), Offset(176f, 232f), Size(56f, 64f))
            drawCircle(ink, 14f, Offset(206f + look.x * 6f, 264f))
            drawCircle(Color.White, 5f, Offset(211f + look.x * 6f, 256f))
        }
        else -> {
            // Стандартные белки с морганием и трекингом зрачков
            val openFactor = (1f - blinkAmount * 0.92f).coerceIn(0.08f, 1f)
            val eyeH = 68f * openFactor
            val eyeTop = 264f - eyeH / 2f
            drawOval(Color(0xFFF8FAFC), Offset(176f, eyeTop), Size(56f, eyeH))
            drawOval(Color(0xFFF8FAFC), Offset(280f, eyeTop), Size(56f, eyeH))
            if (openFactor > 0.28f) {
                val px = look.x * 9.5f
                val py = look.y * 10f
                val pr = if (mood == JimboMood.SQUINT) 12.5f else 15f
                drawCircle(ink, pr, Offset(204f + px, 264f + py))
                drawCircle(ink, pr, Offset(308f + px, 264f + py))
                drawCircle(Color.White, 5.2f, Offset(210f + px, 255f + py))
                drawCircle(Color.White, 5.2f, Offset(314f + px, 255f + py))
            }
        }
    }
}

private fun DrawScope.drawSpiralEye(center: Offset, angleDeg: Float, color: Color) {
    rotate(angleDeg, pivot = center) {
        val p = Path()
        for (i in 0..22) {
            val t = i / 22f
            val a = t * 4.5f * PI.toFloat()
            val r = t * 24f
            val x = center.x + cos(a) * r
            val y = center.y + sin(a) * r
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, color, style = Stroke(width = 7f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawCoolSunglasses(phase: Float, reduced: Boolean) {
    val frame = Color(0xFF0B141A)
    val leftLens = Path().apply {
        moveTo(156f, 232f); lineTo(246f, 232f); lineTo(240f, 278f)
        quadraticTo(202f, 298f, 164f, 276f); close()
    }
    val rightLens = Path().apply {
        moveTo(266f, 232f); lineTo(356f, 232f); lineTo(348f, 276f)
        quadraticTo(310f, 298f, 272f, 278f); close()
    }
    drawPath(leftLens, frame)
    drawPath(rightLens, frame)
    drawLine(frame, Offset(240f, 244f), Offset(272f, 244f), strokeWidth = 10f, cap = StrokeCap.Round)
    drawLine(frame, Offset(158f, 242f), Offset(110f, 254f), strokeWidth = 9f, cap = StrokeCap.Round)
    drawLine(frame, Offset(354f, 242f), Offset(404f, 254f), strokeWidth = 9f, cap = StrokeCap.Round)
    // Блик по стеклу
    val gleamX = if (reduced) 0f else sin(phase * 2f * PI.toFloat()) * 14f
    drawLine(Color(0x8838BDF8), Offset(180f + gleamX, 242f), Offset(198f + gleamX, 270f), strokeWidth = 7f, cap = StrokeCap.Round)
    drawLine(Color(0x8838BDF8), Offset(290f + gleamX, 242f), Offset(308f + gleamX, 270f), strokeWidth = 7f, cap = StrokeCap.Round)
}

private fun DrawScope.drawJimboMouth(mood: JimboMood, phase: Float, reduced: Boolean) {
    val ink = Color(0xFF062112)
    when (mood) {
        JimboMood.SAD -> {
            drawPath(
                Path().apply { moveTo(222f, 356f); quadraticTo(256f, 326f, 290f, 356f) },
                ink,
                style = Stroke(width = 14f, cap = StrokeCap.Round),
            )
        }
        JimboMood.SLEEP -> {
            val r = if (reduced) 13f else 12f + abs(sin(phase * 2f * PI.toFloat())) * 5f
            drawCircle(ink, r, Offset(256f, 344f))
        }
        JimboMood.THINK -> {
            drawPath(
                Path().apply { moveTo(234f, 342f); quadraticTo(260f, 336f, 282f, 346f) },
                ink,
                style = Stroke(width = 12f, cap = StrokeCap.Round),
            )
        }
        JimboMood.DIZZY -> {
            val p = Path().apply {
                moveTo(214f, 344f)
                quadraticTo(228f, 328f, 242f, 344f)
                quadraticTo(256f, 360f, 270f, 344f)
                quadraticTo(284f, 328f, 298f, 344f)
            }
            drawPath(p, ink, style = Stroke(width = 11f, cap = StrokeCap.Round))
        }
        JimboMood.WALL, JimboMood.FACEPALM -> {
            drawPath(
                Path().apply { moveTo(220f, 348f); lineTo(292f, 348f) },
                ink,
                style = Stroke(width = 12f, cap = StrokeCap.Round),
            )
        }
        JimboMood.COOL, JimboMood.SHY -> {
            drawPath(
                Path().apply { moveTo(222f, 338f); quadraticTo(262f, 364f, 298f, 330f) },
                ink,
                style = Stroke(width = 13f, cap = StrokeCap.Round),
            )
        }
        JimboMood.SQUINT -> {
            drawPath(
                Path().apply { moveTo(224f, 342f); quadraticTo(256f, 364f, 288f, 342f) },
                ink,
                style = Stroke(width = 12f, cap = StrokeCap.Round),
            )
        }
        else -> {
            // Открытая добрая улыбка с розовым язычком
            val mouthH = if (mood == JimboMood.PARTY || mood == JimboMood.HAPPY) 378f else 372f
            val mouth = Path().apply {
                moveTo(214f, 316f)
                quadraticTo(256f, 328f, 298f, 316f)
                cubicTo(294f, mouthH - 14f, 276f, mouthH, 256f, mouthH)
                cubicTo(236f, mouthH, 218f, mouthH - 14f, 214f, 316f)
                close()
            }
            val tongue = Path().apply {
                moveTo(232f, mouthH - 16f)
                quadraticTo(256f, mouthH - 36f, 280f, mouthH - 16f)
                cubicTo(272f, mouthH - 4f, 264f, mouthH - 1f, 256f, mouthH - 1f)
                cubicTo(248f, mouthH - 1f, 240f, mouthH - 4f, 232f, mouthH - 16f)
                close()
            }
            drawPath(mouth, ink)
            drawPath(tongue, Color(0xFFFB7185))
        }
    }
}

private fun DrawScope.drawWavingHand(phase: Float, reduced: Boolean) {
    val waveDeg = if (reduced) 16f else sin(phase * 6f * PI.toFloat()) * 22f + 12f
    rotate(waveDeg, pivot = Offset(404f, 326f)) {
        drawRoundRect(
            color = Color(0xFF22C55E),
            topLeft = Offset(398f, 246f),
            size = Size(54f, 88f),
            cornerRadius = CornerRadius(27f, 27f),
        )
        drawRoundRect(
            color = Color(0xFF16A34A),
            topLeft = Offset(398f, 246f),
            size = Size(54f, 88f),
            cornerRadius = CornerRadius(27f, 27f),
            style = Stroke(width = 6f),
        )
        drawOval(Color(0x66DCFCE7), Offset(410f, 258f), Size(20f, 32f))
    }
}

private fun DrawScope.drawCoveringHands(peek: Boolean, phase: Float, reduced: Boolean) {
    val wobble = if (reduced) 0f else sin(phase * 2f * PI.toFloat()) * 5f
    val leftShift = if (peek) -22f else 0f
    val rightShift = if (peek) 22f else 0f
    drawRoundRect(
        color = Color(0xFF1EA855),
        topLeft = Offset(150f + leftShift, 224f + wobble),
        size = Size(92f, 76f),
        cornerRadius = CornerRadius(32f, 32f),
    )
    drawRoundRect(
        color = Color(0xFF0F7B43),
        topLeft = Offset(150f + leftShift, 224f + wobble),
        size = Size(92f, 76f),
        cornerRadius = CornerRadius(32f, 32f),
        style = Stroke(width = 6f),
    )
    drawRoundRect(
        color = Color(0xFF1EA855),
        topLeft = Offset(270f + rightShift, 224f - wobble),
        size = Size(92f, 76f),
        cornerRadius = CornerRadius(32f, 32f),
    )
    drawRoundRect(
        color = Color(0xFF0F7B43),
        topLeft = Offset(270f + rightShift, 224f - wobble),
        size = Size(92f, 76f),
        cornerRadius = CornerRadius(32f, 32f),
        style = Stroke(width = 6f),
    )
}

private fun DrawScope.drawFacepalmHand(phase: Float, reduced: Boolean) {
    val sway = if (reduced) 0f else sin(phase * 2f * PI.toFloat()) * 6f
    rotate(degrees = -12f + sway * 0.6f, pivot = Offset(306f, 290f)) {
        drawRoundRect(
            color = Color(0xFF16A34A),
            topLeft = Offset(260f, 212f),
            size = Size(92f, 110f),
            cornerRadius = CornerRadius(36f, 36f),
        )
        drawRoundRect(
            color = Color(0xFF062112),
            topLeft = Offset(260f, 212f),
            size = Size(92f, 110f),
            cornerRadius = CornerRadius(36f, 36f),
            style = Stroke(width = 6f),
        )
        drawLine(Color(0xFF062112), Offset(286f, 228f), Offset(286f, 268f), strokeWidth = 5f, cap = StrokeCap.Round)
        drawLine(Color(0xFF062112), Offset(310f, 222f), Offset(310f, 266f), strokeWidth = 5f, cap = StrokeCap.Round)
        drawLine(Color(0xFF062112), Offset(332f, 228f), Offset(332f, 268f), strokeWidth = 5f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawThumbsUpProp(phase: Float, reduced: Boolean) {
    val lift = if (reduced) 0f else sin(phase * 4f * PI.toFloat()) * 10f
    drawRoundRect(Color(0xFF16A34A), Offset(388f, 286f - lift), Size(68f, 66f), CornerRadius(24f, 24f))
    drawRoundRect(Color(0xFF22C55E), Offset(404f, 234f - lift), Size(28f, 64f), CornerRadius(14f, 14f))
    drawRoundRect(Color(0xFF062112), Offset(388f, 286f - lift), Size(68f, 66f), CornerRadius(24f, 24f), style = Stroke(width = 5f))
    drawRoundRect(Color(0xFF062112), Offset(404f, 234f - lift), Size(28f, 64f), CornerRadius(14f, 14f), style = Stroke(width = 5f))
    // Маленькая звёздочка сверху
    drawSparkle(Offset(446f, 206f - lift), 18f, Color(0xFFFDE047))
}

private fun DrawScope.drawCoffeeProp(phase: Float, reduced: Boolean) {
    // Кружка
    drawRoundRect(Color(0xFFF8FAFC), Offset(362f, 304f), Size(74f, 68f), CornerRadius(14f, 14f))
    drawRoundRect(Color(0xFF0B141A), Offset(362f, 304f), Size(74f, 68f), CornerRadius(14f, 14f), style = Stroke(width = 6f))
    drawOval(Color(0xFF78350F), Offset(370f, 310f), Size(58f, 16f))
    drawArc(Color(0xFF0B141A), -90f, 180f, false, Offset(420f, 316f), Size(32f, 36f), style = Stroke(width = 7f))
    // Пар
    val shift = if (reduced) 0f else sin(phase * 4f * PI.toFloat()) * 8f
    drawPath(
        Path().apply {
            moveTo(384f, 294f); quadraticTo(372f + shift, 270f, 386f, 248f)
        },
        Color(0xCCE2E8F0),
        style = Stroke(width = 6f, cap = StrokeCap.Round),
    )
    drawPath(
        Path().apply {
            moveTo(410f, 294f); quadraticTo(422f - shift, 266f, 408f, 242f)
        },
        Color(0xCCE2E8F0),
        style = Stroke(width = 6f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawFloatingHearts(phase: Float, reduced: Boolean) {
    val t1 = if (reduced) 0.25f else (phase * 1.5f) % 1f
    val t2 = if (reduced) 0.65f else (phase * 1.5f + 0.5f) % 1f
    drawMiniHeart(Offset(96f, 168f - t1 * 76f), 26f + t1 * 6f, Color(0xFFFB7185).copy(alpha = 1f - t1 * 0.7f))
    drawMiniHeart(Offset(416f, 184f - t2 * 76f), 22f + t2 * 6f, Color(0xFFF43F5E).copy(alpha = 1f - t2 * 0.7f))
    drawMiniHeart(Offset(256f, 76f - (if (reduced) 0f else sin(phase * 2f * PI.toFloat()) * 10f)), 24f, Color(0xFFFB7185))
}

private fun DrawScope.drawPartyHat(phase: Float, reduced: Boolean) {
    val deg = if (reduced) -14f else -14f + sin(phase * 4f * PI.toFloat()) * 6f
    rotate(deg, pivot = Offset(202f, 150f)) {
        val hat = Path().apply { moveTo(148f, 160f); lineTo(194f, 52f); lineTo(246f, 150f); close() }
        drawPath(hat, Color(0xFF38BDF8))
        drawLine(Color(0xFFFDE047), Offset(164f, 126f), Offset(234f, 120f), strokeWidth = 10f)
        drawLine(Color(0xFFFB7185), Offset(178f, 92f), Offset(214f, 88f), strokeWidth = 9f)
        drawCircle(Color(0xFFFDE047), 14f, Offset(194f, 48f))
    }
}

private fun DrawScope.drawPartyConfetti(phase: Float, reduced: Boolean) {
    val drift = if (reduced) 0f else phase * 42f
    val colors = listOf(Color(0xFFFDE047), Color(0xFFFB7185), Color(0xFF38BDF8), Color(0xFFA78BFA))
    drawSparkle(Offset(76f, 122f + (drift % 32f)), 18f, colors[0])
    drawSparkle(Offset(438f, 114f + ((drift + 16f) % 32f)), 18f, colors[1])
    drawCircle(colors[2], 9f, Offset(108f, 208f + ((drift + 9f) % 24f)))
    drawCircle(colors[3], 9f, Offset(426f, 214f + ((drift + 20f) % 24f)))
    drawRect(colors[1], Offset(404f, 160f), Size(16f, 10f))
    drawRect(colors[0], Offset(86f, 174f), Size(14f, 10f))
}

private fun DrawScope.drawSleepZzz(phase: Float, reduced: Boolean) {
    val t = if (reduced) 0.4f else phase
    val stroke = Stroke(width = 9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val c1 = Color(0xFF93C5FD).copy(alpha = 0.85f)
    val c2 = Color(0xFF60A5FA).copy(alpha = 0.65f)
    val y1 = 152f - (t * 28f)
    drawPath(Path().apply { moveTo(366f, y1); lineTo(398f, y1); lineTo(366f, y1 + 30f); lineTo(398f, y1 + 30f) }, c1, style = stroke)
    val y2 = 96f - ((t + 0.5f) % 1f * 26f)
    drawPath(Path().apply { moveTo(410f, y2); lineTo(436f, y2); lineTo(410f, y2 + 24f); lineTo(436f, y2 + 24f) }, c2, style = stroke)
}

private fun DrawScope.drawThinkDots(phase: Float, reduced: Boolean) {
    val pulse = if (reduced) 1f else 0.7f + abs(sin(phase * 4f * PI.toFloat())) * 0.45f
    drawCircle(Color(0xFFE2E8F0), 10f, Offset(388f, 184f))
    drawCircle(Color(0xFFE2E8F0), 15f * pulse.coerceAtMost(1.1f), Offset(418f, 146f))
    drawCircle(Color(0xFFF8FAFC), 26f, Offset(442f, 92f))
    drawCircle(Color(0xFF0B141A), 4f, Offset(442f, 102f))
    drawPath(
        Path().apply { moveTo(434f, 80f); cubicTo(434f, 68f, 452f, 68f, 452f, 80f); lineTo(442f, 92f) },
        Color(0xFF0B141A),
        style = Stroke(width = 5f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawDizzyStars(phase: Float, reduced: Boolean) {
    val a1 = if (reduced) 0f else phase * 2f * PI.toFloat()
    val x1 = 256f + cos(a1) * 144f
    val y1 = 112f + sin(a1) * 26f
    val x2 = 256f + cos(a1 + PI.toFloat()) * 144f
    val y2 = 112f + sin(a1 + PI.toFloat()) * 26f
    drawSparkle(Offset(x1, y1), 22f, Color(0xFFFDE047))
    drawSparkle(Offset(x2, y2), 18f, Color(0xFFFB923C))
}

private fun DrawScope.drawJimboFireBack(phase: Float, reduced: Boolean) {
    val f = if (reduced) 0f else sin(phase * 6f * PI.toFloat()) * 18f
    val outer = Path().apply {
        moveTo(100f, 340f)
        cubicTo(60f, 200f, 130f, 100f + f, 200f, 110f)
        cubicTo(220f, 30f - f, 300f, 30f + f, 320f, 110f)
        cubicTo(390f, 90f - f, 460f, 200f, 412f, 340f)
        close()
    }
    drawPath(outer, Brush.verticalGradient(listOf(Color(0xFFFDE047), Color(0xFFF97316), Color(0xFFDC2626))))
}

private fun DrawScope.drawJimboBrickWall(impact: Boolean) {
    val wall = Color(0xFFB45309)
    val mortar = Color(0xFFFDE68A)
    drawRect(mortar, Offset(426f, 112f), Size(74f, 302f))
    for (row in 0..6) {
        val y = 116f + row * 42f
        val xOff = if (row % 2 == 0) 0f else 18f
        drawRect(wall, Offset(430f + xOff, y), Size(34f, 34f))
        drawRect(wall, Offset(470f, y), Size(26f, 34f))
    }
    if (impact) {
        drawSparkle(Offset(422f, 250f), 26f, Color(0xFFFDE047))
        drawSparkle(Offset(406f, 212f), 14f, Color(0xFFFB923C))
    }
}

internal fun DrawScope.drawMiniHeart(center: Offset, size: Float, color: Color) {
    val half = size * 0.5f
    val p = Path().apply {
        moveTo(center.x, center.y + half * 0.7f)
        cubicTo(center.x - size * 0.9f, center.y + half * 0.1f, center.x - half, center.y - size * 0.65f, center.x, center.y - half * 0.18f)
        cubicTo(center.x + half, center.y - size * 0.65f, center.x + size * 0.9f, center.y + half * 0.1f, center.x, center.y + half * 0.7f)
        close()
    }
    drawPath(p, color)
}

internal fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.34f
    val p = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(p, color)
}
