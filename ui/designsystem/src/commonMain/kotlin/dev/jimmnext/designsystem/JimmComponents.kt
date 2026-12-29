package dev.jimmnext.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class AvatarColors(val start: Color, val end: Color)

/**
 * Тактильная прыгучая GPU-анимация нажатия Jimbo (0 пересчётов layout, 120 FPS, учитывает reducedMotion).
 * Использует общий MutableInteractionSource с clickable, чтобы отклик работал мгновенно на тач и клик.
 */
fun Modifier.jimboBouncyClickable(
    pressedScale: Float = 0.92f,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val metrics = LocalJimmMetrics.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !metrics.reducedMotion) pressedScale else 1f,
        animationSpec = JimmMotion.bouncyPress(metrics.reducedMotion),
        label = "jimboBouncyScale",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

/**
 * Компактный 3-точечный индикатор набора текста (строго GPU translationY + alpha).
 */
@Composable
fun TypingDotsIndicator(
    color: Color = LocalJimmColors.current.accent,
    dotSize: Dp = 4.5.dp,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalJimmMetrics.current.reducedMotion
    if (reduced) {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) {
                Box(Modifier.size(dotSize).clip(CircleShape).background(color))
            }
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "typingDots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "typingPhase",
    )
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        val d = kotlin.math.abs(phase - i).coerceAtMost(1.2f)
                        val wave = (1f - d / 1.2f).coerceIn(0f, 1f)
                        translationY = -wave * 6f
                        alpha = 0.35f + 0.65f * wave
                        val sc = 0.85f + 0.3f * wave
                        scaleX = sc
                        scaleY = sc
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
fun JimmAvatar(
    initials: String,
    avatarColors: AvatarColors,
    statusColor: Color,
    size: Dp = 38.dp,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val cleanInitials = initials.trim()
    val isNumericOnly = cleanInitials.isNotEmpty() && cleanInitials.all { it.isDigit() }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(avatarColors.start, avatarColors.end))),
            contentAlignment = Alignment.Center,
        ) {
            if (isNumericOnly) {
                // Для числовых UIN (например, 900900) показываем чистый символ цветка вместо обрезанного "90"
                Icon(
                    imageVector = JimmIcons.Flower,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.56f),
                )
            } else {
                Text(
                    text = cleanInitials.take(2).uppercase(),
                    color = Color.White,
                    fontSize = (size.value * 0.35f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size((size * 0.31f).coerceAtLeast(10.dp))
                .clip(CircleShape)
                .background(palette.background)
                .padding(1.5.dp)
                .clip(CircleShape)
                .background(statusColor),
        )
    }
}

@Composable
fun ProtocolBadge(
    label: String,
    color: Color,
    compactDot: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (compactDot) {
        Box(
            modifier = modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(5.dp))
                .background(color.copy(alpha = 0.16f))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        ) {
            Text(
                text = label,
                color = color,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

/**
 * Упругий индикатор вкладок SSI (ADR-004): строго GPU graphicsLayer translationX.
 * При > 4 папок автоматически переключается в плавный горизонтальный скролл, чтобы названия не обрезались.
 */
@Composable
fun ElasticFolderTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    if (tabs.isEmpty()) return

    if (tabs.size > 4) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(36.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.accentSoft else palette.surface)
                        .border(0.5.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
                        .jimboBouncyClickable(pressedScale = 0.93f) { onSelect(index) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) palette.accent else palette.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        return
    }

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.coerceIn(0, tabs.lastIndex).toFloat(),
        animationSpec = JimmMotion.elasticTabSpring(metrics.reducedMotion),
        label = "elasticTabIndex",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(palette.surface)
            .border(0.5.dp, palette.border, RoundedCornerShape(13.dp))
            .padding(3.dp),
    ) {
        val tabWidth = maxWidth / tabs.size
        Box(
            modifier = Modifier
                .width(tabWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = animatedIndex * tabWidth.toPx()
                }
                .clip(RoundedCornerShape(10.dp))
                .background(palette.background)
                .border(0.5.dp, palette.border, RoundedCornerShape(10.dp)),
        )
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, title ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .jimboBouncyClickable(pressedScale = 0.93f) { onSelect(index) }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
