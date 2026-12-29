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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
            // Симметричные жёлто-оранжевые листочки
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
            // Глаза
            drawOval(Color.White, Offset(170f, 225f), Size(68f, 78f))
            drawOval(Color.White, Offset(274f, 225f), Size(68f, 78f))
            drawCircle(Color(0xFF0B141A), 18f, Offset(212f, 264f))
            drawCircle(Color(0xFF0B141A), 18f, Offset(316f, 264f))
            drawCircle(Color.White, 6f, Offset(219f, 254f))
            drawCircle(Color.White, 6f, Offset(323f, 254f))
            // Улыбка
            val smile = Path().apply {
                moveTo(214f, 330f)
                quadraticTo(256f, 370f, 298f, 330f)
            }
            drawPath(smile, Color(0xFF0B141A), style = Stroke(width = 18f, cap = StrokeCap.Round))
        }
    }
}

/**
 * Живой дружелюбный маскот Jimbo (1A · Chat Buddy) для экрана входа, пустого чата и приветствий.
 * Мягкое GPU-дыхание через graphicsLayer с уважением к reducedMotion (ADR-004).
 */
@Composable
fun JimboMascot1A(
    size: Dp = 96.dp,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalJimmMetrics.current.reducedMotion || !animate
    val scope = rememberCoroutineScope()
    val entryScale = remember { Animatable(if (reduced) 1f else 0.52f) }
    val jump = remember { Animatable(if (reduced) 0f else -28f) }
    val tilt = remember { Animatable(if (reduced) 0f else -10f) }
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

    val (bobOffset, wobble) = if (!reduced) {
        val transition = rememberInfiniteTransition(label = "jimboMascotBob")
        val y by transition.animateFloat(
            initialValue = -5.5f,
            targetValue = 5.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "jimboBobY",
        )
        val rot by transition.animateFloat(
            initialValue = -3.2f,
            targetValue = 3.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "jimboWobble",
        )
        y to rot
    } else 0f to 0f

    Canvas(
        modifier = modifier
            .size(size)
            .clickable(interactionSource = interaction, indication = null) {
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
            }
            .graphicsLayer {
                translationY = bobOffset + jump.value
                rotationZ = wobble + tilt.value
                val stretch = 1f + (bobOffset + jump.value * 0.45f) * 0.007f
                scaleX = (entryScale.value / stretch).coerceIn(0.45f, 1.32f)
                scaleY = (entryScale.value * stretch).coerceIn(0.45f, 1.32f)
            },
    ) {
        val s = this.size.minDimension / 512f
        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            // Озорной золотисто-оранжевый вихор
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
                Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B)), Offset(235f, 75f), Offset(290f, 150f)),
            )
            drawPath(tuftSide, Color(0xFFFB923C))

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
            drawPath(
                body,
                Brush.radialGradient(
                    colors = listOf(Color(0xFF4ADE80), Color(0xFF22C55E), Color(0xFF0F7B43)),
                    center = Offset(198f, 196f),
                    radius = 290f,
                ),
            )
            // Мягкий блик
            translate(0f, 0f) {
                drawOval(Color(0x55DCFCE7), Offset(132f, 164f), Size(146f, 42f))
            }
            // Брови
            val browL = Path().apply { moveTo(180f, 218f); quadraticTo(206f, 202f, 228f, 214f) }
            val browR = Path().apply { moveTo(284f, 214f); quadraticTo(306f, 202f, 332f, 218f) }
            drawPath(browL, Color(0xFF062112), style = Stroke(width = 11f, cap = StrokeCap.Round))
            drawPath(browR, Color(0xFF062112), style = Stroke(width = 11f, cap = StrokeCap.Round))
            // Румянец
            drawOval(Color(0x94FB7185), Offset(142f, 294f), Size(44f, 24f))
            drawOval(Color(0x94FB7185), Offset(326f, 294f), Size(44f, 24f))
            // Глаза
            drawOval(Color(0xFFF8FAFC), Offset(176f, 230f), Size(56f, 68f))
            drawOval(Color(0xFFF8FAFC), Offset(280f, 230f), Size(56f, 68f))
            drawCircle(Color(0xFF0A1217), 15f, Offset(212f, 264f))
            drawCircle(Color(0xFF0A1217), 15f, Offset(316f, 264f))
            drawCircle(Color.White, 5.5f, Offset(218f, 255f))
            drawCircle(Color.White, 5.5f, Offset(322f, 255f))
            // Открытая улыбка и язычок
            val mouth = Path().apply {
                moveTo(214f, 316f)
                quadraticTo(256f, 328f, 298f, 316f)
                cubicTo(294f, 358f, 276f, 372f, 256f, 372f)
                cubicTo(236f, 372f, 218f, 358f, 214f, 316f)
                close()
            }
            val tongue = Path().apply {
                moveTo(232f, 356f)
                quadraticTo(256f, 336f, 280f, 356f)
                cubicTo(272f, 368f, 264f, 371f, 256f, 371f)
                cubicTo(248f, 371f, 240f, 368f, 232f, 356f)
                close()
            }
            drawPath(mouth, Color(0xFF062112))
            drawPath(tongue, Color(0xFFFB7185))
        }
    }
}
