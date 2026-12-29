package dev.jimmnext.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Утверждённый единый источник правды дизайн-токенов JimmNext (ADR-004).
 * Пресет по умолчанию: Neo-Jimm Pro Dark · 24.dp пузыри · компактная плотность.
 */
enum class JimmVisualStyle {
    NEO_JIMM_PRO,
    EMERALD_AIR,
    OBSIDIAN_SILK,
    AMOLED_BLACK,
    CLASSIC_QIP,
}

@Immutable
data class JimmColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val border: Color,
    val bubbleOutgoing: Color,
    val bubbleOutgoingText: Color,
    val bubbleIncoming: Color,
    val bubbleIncomingText: Color,
    val accent: Color,
    val accentSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val statusOnline: Color = Color(0xFF24C75C),
    val statusAway: Color = Color(0xFFF59E0B),
    val statusDnd: Color = Color(0xFFEF4444),
    val statusInvisible: Color = Color(0xFF8B5CF6),
    val statusOffline: Color = Color(0xFF94A3B8),
    val protoOscar: Color = Color(0xFF24C75C),
    val protoXmpp: Color = Color(0xFF0EA5E9),
    val protoMatrix: Color = Color(0xFF8B5CF6),
    val protoMesh: Color = Color(0xFFF59E0B),
)

enum class JimmDensityMode(
    val label: String,
    val rowPadV: Dp,
    val rowGap: Dp,
    val avatarSize: Dp,
    val bubblePadH: Dp,
    val bubblePadV: Dp,
    val bubbleGap: Dp,
) {
    ULTRA("Ультра", 3.dp, 0.dp, 30.dp, 9.dp, 4.dp, 2.dp),
    COMPACT("Компакт", 5.dp, 1.dp, 34.dp, 10.dp, 5.dp, 3.dp),
    COMFORT("Свободно", 8.dp, 2.dp, 38.dp, 13.dp, 8.dp, 5.dp),
}

enum class ProtocolBadgeStyle(val label: String) {
    DOT("Точка"),
    COMPACT_TEXT("Текст"),
    HIDDEN("Скрыть"),
}

@Immutable
data class JimmMetrics(
    val bubbleRadius: Dp = 20.dp,
    val bubbleTailRadius: Dp = 6.dp,
    val density: JimmDensityMode = JimmDensityMode.COMPACT,
    val showProtocolBadges: Boolean = true,
    val protocolBadgeStyle: ProtocolBadgeStyle = ProtocolBadgeStyle.DOT,
    val kolobokSizeDp: Int = 36,
    val animateKoloboks: Boolean = true,
    val instantSendSmileys: Boolean = true,
    val reducedMotion: Boolean = false,
)

object JimmPalettes {
    val NeoJimmProDark = JimmColors(
        isDark = true,
        background = Color(0xFF0C1015),
        surface = Color(0xFF151B23),
        surfaceVariant = Color(0xFF1F2732),
        border = Color(0x1CF2F4F7),
        bubbleOutgoing = Color(0xFF133826),
        bubbleOutgoingText = Color(0xFFE6FFF0),
        bubbleIncoming = Color(0xFF1B222C),
        bubbleIncomingText = Color(0xFFF3F6FA),
        accent = Color(0xFF22C55E),
        accentSoft = Color(0x2B22C55E),
        textPrimary = Color(0xFFF3F6FA),
        textSecondary = Color(0xFFA7B4C4),
    )

    val NeoJimmProLight = JimmColors(
        isDark = false,
        background = Color(0xFFF8FAFC),
        surface = Color(0xFFEDF2F7),
        surfaceVariant = Color(0xFFE2E8F0),
        border = Color(0x14101317),
        bubbleOutgoing = Color(0xFFDCFCE7),
        bubbleOutgoingText = Color(0xFF052E16),
        bubbleIncoming = Color(0xFFFFFFFF),
        bubbleIncomingText = Color(0xFF101317),
        accent = Color(0xFF16A34A),
        accentSoft = Color(0x2416A34A),
        textPrimary = Color(0xFF101317),
        textSecondary = Color(0xFF667085),
    )

    val EmeraldAirDark = NeoJimmProDark.copy(
        background = Color(0xFF101317),
        surface = Color(0xFF181D23),
        surfaceVariant = Color(0xFF202731),
        bubbleOutgoing = Color(0xFF1B3D2A),
        bubbleIncoming = Color(0xFF1E242C),
        accent = Color(0xFF29D167),
        accentSoft = Color(0x2929D167),
    )

    val EmeraldAirLight = NeoJimmProLight.copy(
        background = Color(0xFFFFFFFF),
        surface = Color(0xFFF4F6F8),
        bubbleOutgoing = Color(0xFFE3F9EB),
        accent = Color(0xFF21B858),
        accentSoft = Color(0x2421B858),
    )

    val ObsidianSilkDark = NeoJimmProDark.copy(
        background = Color(0xFF090B0E),
        surface = Color(0xFF111419),
        surfaceVariant = Color(0xFF191E26),
        bubbleOutgoing = Color(0xFF222834),
        bubbleOutgoingText = Color(0xFFF8FAFC),
        bubbleIncoming = Color(0xFF14181F),
        accent = Color(0xFF34D399),
        accentSoft = Color(0x2434D399),
    )

    val AmoledBlackDark = NeoJimmProDark.copy(
        background = Color(0xFF000000),
        surface = Color(0xFF0A0D10),
        surfaceVariant = Color(0xFF14191F),
        border = Color(0x22FFFFFF),
        bubbleOutgoing = Color(0xFF0F2E1E),
        bubbleOutgoingText = Color(0xFFE8FFF2),
        bubbleIncoming = Color(0xFF111418),
        bubbleIncomingText = Color(0xFFF3F6FA),
        accent = Color(0xFF22C55E),
        accentSoft = Color(0x2822C55E),
        textSecondary = Color(0xFF9AA7B8),
    )

    // Лёгкая плоская ностальгия по QIP 2005 (без тяжёлых блюров и WinXP-шума)
    val ClassicQipDark = NeoJimmProDark.copy(
        background = Color(0xFF1A222D),
        surface = Color(0xFF222C3A),
        surfaceVariant = Color(0xFF2C3849),
        border = Color(0x24BFD4EC),
        bubbleOutgoing = Color(0xFF254738),
        bubbleOutgoingText = Color(0xFFE9FFF2),
        bubbleIncoming = Color(0xFF263344),
        bubbleIncomingText = Color(0xFFEEF4FA),
        accent = Color(0xFF4ADE80),
        accentSoft = Color(0x264ADE80),
        textSecondary = Color(0xFFB3C2D4),
    )

    val ClassicQipLight = NeoJimmProLight.copy(
        background = Color(0xFFE6ECF2),
        surface = Color(0xFFF4F7FA),
        surfaceVariant = Color(0xFFD8E2EC),
        border = Color(0x263B5978),
        bubbleOutgoing = Color(0xFFD9F2DF),
        bubbleOutgoingText = Color(0xFF0E2918),
        bubbleIncoming = Color(0xFFFFFFFF),
        bubbleIncomingText = Color(0xFF16212E),
        accent = Color(0xFF2E7D32),
        accentSoft = Color(0x222E7D32),
        textPrimary = Color(0xFF16212E),
        textSecondary = Color(0xFF4E6278),
    )

    fun resolve(style: JimmVisualStyle, darkTheme: Boolean): JimmColors = when (style) {
        JimmVisualStyle.NEO_JIMM_PRO -> if (darkTheme) NeoJimmProDark else NeoJimmProLight
        JimmVisualStyle.EMERALD_AIR -> if (darkTheme) EmeraldAirDark else EmeraldAirLight
        JimmVisualStyle.OBSIDIAN_SILK -> if (darkTheme) ObsidianSilkDark else NeoJimmProLight
        JimmVisualStyle.AMOLED_BLACK -> if (darkTheme) AmoledBlackDark else NeoJimmProLight
        JimmVisualStyle.CLASSIC_QIP -> if (darkTheme) ClassicQipDark else ClassicQipLight
    }
}

object JimmMotion {
    fun <T> snappySpring(reducedMotion: Boolean = false): SpringSpec<T> =
        if (reducedMotion) spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring(stiffness = 680f, dampingRatio = 0.80f)

    fun <T> elasticTabSpring(reducedMotion: Boolean = false): SpringSpec<T> =
        if (reducedMotion) spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring(stiffness = 460f, dampingRatio = 0.56f)

    /** Живая «прыгучая» пружина бренда Jimbo (GPU scale/pop без пересчёта layout). */
    fun <T> bouncyPop(reducedMotion: Boolean = false): SpringSpec<T> =
        if (reducedMotion) spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring(stiffness = 440f, dampingRatio = 0.44f)

    /** Мгновенный тактильный отклик на нажатие кнопок, чипов и иконок. */
    fun <T> bouncyPress(reducedMotion: Boolean = false): SpringSpec<T> =
        if (reducedMotion) spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        else spring(stiffness = 720f, dampingRatio = 0.42f)
}

fun jimmBubbleShape(outgoing: Boolean, metrics: JimmMetrics): RoundedCornerShape {
    val r = metrics.bubbleRadius
    val tail = metrics.bubbleTailRadius
    return if (outgoing) {
        RoundedCornerShape(topStart = r, topEnd = r, bottomStart = r, bottomEnd = tail)
    } else {
        RoundedCornerShape(topStart = r, topEnd = r, bottomStart = tail, bottomEnd = r)
    }
}

val LocalJimmColors = staticCompositionLocalOf { JimmPalettes.NeoJimmProDark }
val LocalJimmMetrics = staticCompositionLocalOf { JimmMetrics() }

@Composable
fun JimmTheme(
    style: JimmVisualStyle = JimmVisualStyle.NEO_JIMM_PRO,
    darkTheme: Boolean = true,
    metrics: JimmMetrics = JimmMetrics(),
    content: @Composable () -> Unit,
) {
    val colors = JimmPalettes.resolve(style, darkTheme)
    val m3Colors = if (darkTheme) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = Color(0xFF04210F),
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceVariant,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.border,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = Color.White,
            background = colors.background,
            onBackground = colors.textPrimary,
            surface = colors.surface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.surfaceVariant,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.border,
        )
    }

    CompositionLocalProvider(
        LocalJimmColors provides colors,
        LocalJimmMetrics provides metrics,
    ) {
        MaterialTheme(colorScheme = m3Colors, content = content)
    }
}
