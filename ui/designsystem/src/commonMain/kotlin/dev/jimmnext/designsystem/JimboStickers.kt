package dev.jimmnext.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Спецификация векторного стикера и мини-эмодзи маскота Jimbo.
 * Передаётся в OSCAR как компактный ASCII-код (`*JIMBO:ID*`),
 * который в старых клиентах (QIP / Neo IM) остаётся читаемым и безопасным.
 */
@Immutable
data class JimboStickerSpec(
    val id: String,
    val code: String,
    val title: String,
    val mood: JimboMood,
    val classicFallback: String,
    val reactionToken: String = "jimbo:$id",
    val isMiniEmoji: Boolean = false,
)

@Immutable
sealed interface JimboInlineSegment {
    data class Plain(val text: String) : JimboInlineSegment
    data class Sticker(val spec: JimboStickerSpec) : JimboInlineSegment
}

object JimboStickerCatalog {
    val all: List<JimboStickerSpec> = listOf(
        JimboStickerSpec("hi", "*JIMBO:HI*", "Привет!", JimboMood.WAVE, "*HI*", isMiniEmoji = true),
        JimboStickerSpec("happy", "*JIMBO:HAPPY*", "Рад!", JimboMood.HAPPY, ":-D", isMiniEmoji = true),
        JimboStickerSpec("love", "*JIMBO:LOVE*", "Люблю!", JimboMood.LOVE, "*IN LOVE*", isMiniEmoji = true),
        JimboStickerSpec("thumbs", "*JIMBO:THUMBS*", "Класс!", JimboMood.THUMBS_UP, "*THUMBS UP*", isMiniEmoji = true),
        JimboStickerSpec("cool", "*JIMBO:COOL*", "Крутой", JimboMood.COOL, "B-)", isMiniEmoji = true),
        JimboStickerSpec("fire", "*JIMBO:FIRE*", "Огонь!", JimboMood.FIRE, "*FIRE*", isMiniEmoji = true),
        JimboStickerSpec("party", "*JIMBO:PARTY*", "Ура!", JimboMood.PARTY, "*YAHOO*", isMiniEmoji = true),
        JimboStickerSpec("dizzy", "*JIMBO:DIZZY*", "Шок!", JimboMood.DIZZY, "*CRAZY*", isMiniEmoji = true),
        JimboStickerSpec("wall", "*JIMBO:WALL*", "Об стену", JimboMood.WALL, "*WALL*"),
        JimboStickerSpec("facepalm", "*JIMBO:FACEPALM*", "Рукалицо", JimboMood.FACEPALM, "*FACEPALM*"),
        JimboStickerSpec("coffee", "*JIMBO:COFFEE*", "Кофе", JimboMood.COFFEE, "*DRINK*"),
        JimboStickerSpec("think", "*JIMBO:THINK*", "Думаю", JimboMood.THINK, "*THINK*"),
        JimboStickerSpec("sleep", "*JIMBO:SLEEP*", "Сплю", JimboMood.SLEEP, "*SLEEP*"),
        JimboStickerSpec("sad", "*JIMBO:SAD*", "Грустно", JimboMood.SAD, ":'("),
    )

    val miniEmojis: List<JimboStickerSpec> = all.filter { it.isMiniEmoji }

    private val byCode: Map<String, JimboStickerSpec> = all.associateBy { it.code }
    private val byId: Map<String, JimboStickerSpec> = all.associateBy { it.id }
    private val byReaction: Map<String, JimboStickerSpec> = all.associateBy { it.reactionToken }

    /** Быстрый матч целого сообщения-стикера (без учёта крайних пробелов и регистра). */
    fun findByExactText(text: String): JimboStickerSpec? {
        val t = text.trim()
        if (t.length < 9 || t.length > 20 || !t.startsWith('*') || !t.endsWith('*')) return null
        return byCode[t.uppercase()]
    }

    /** Матч токена реакции (`jimbo:love` и т.п.). */
    fun findByReactionToken(token: String): JimboStickerSpec? = byReaction[token.trim().lowercase()]

    fun findById(id: String): JimboStickerSpec? = byId[id.trim().lowercase()]

    /** Дешёвая проверка перед разбором текста (чтобы обычные сообщения вообще не аллоцировали). */
    fun containsInlineShortcode(text: String): Boolean =
        text.contains("*JIMBO:", ignoreCase = true)

    /**
     * Разбивает произвольный текст на сегменты текста и мини-эмодзи `*JIMBO:ID*`.
     * Неизвестные шорткоды остаются обычным текстом без падений.
     */
    fun tokenizeInline(text: String): List<JimboInlineSegment> {
        if (!containsInlineShortcode(text)) return listOf(JimboInlineSegment.Plain(text))
        val out = ArrayList<JimboInlineSegment>(4)
        var scan = 0
        var plainStart = 0
        val upper = text.uppercase()
        val prefix = "*JIMBO:"
        while (scan < text.length) {
            val start = upper.indexOf(prefix, startIndex = scan)
            if (start < 0) break
            val end = text.indexOf('*', startIndex = start + prefix.length)
            if (end < 0) break
            if (end - start > 22) {
                scan = start + prefix.length
                continue
            }
            val id = text.substring(start + prefix.length, end).lowercase()
            val spec = byId[id]
            if (spec != null) {
                if (start > plainStart) {
                    out.add(JimboInlineSegment.Plain(text.substring(plainStart, start)))
                }
                out.add(JimboInlineSegment.Sticker(spec))
                scan = end + 1
                plainStart = scan
            } else {
                scan = start + prefix.length
            }
        }
        if (plainStart < text.length) {
            out.add(JimboInlineSegment.Plain(text.substring(plainStart)))
        }
        return out
    }
}

/**
 * Большой векторный живой стикер Jimbo для чата и пикера (без рамки пузыря!).
 */
@Composable
fun JimboSticker(
    spec: JimboStickerSpec,
    size: Dp = 120.dp,
    animate: Boolean = LocalJimmMetrics.current.animateKoloboks,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        // Мягкая тень на «полу» под стикером
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            drawOval(
                color = Color(0x30000000),
                topLeft = Offset(w * 0.24f, h * 0.82f),
                size = Size(w * 0.52f, h * 0.085f),
            )
        }
        JimboMascot1A(
            size = size,
            animate = animate,
            mood = spec.mood,
            onTap = onTap,
        )
    }
}

/**
 * Компактная векторная мини-мордочка Jimbo для реакций и вставки прямо внутрь текста.
 * Очень лёгкий draw без `InfiniteTransition`, чтобы не нагружать скролл сотен сообщений.
 */
@Composable
fun JimboMiniEmoji(
    mood: JimboMood,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 128f
        scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
            // Хохолок
            drawPath(
                Path().apply {
                    moveTo(58f, 26f)
                    cubicTo(54f, 8f, 70f, 4f, 78f, 12f)
                    cubicTo(72f, 16f, 68f, 22f, 66f, 28f)
                    close()
                },
                Color(0xFFFBBF24),
            )
            // Голова-пузырь
            val body = Path().apply {
                moveTo(16f, 62f)
                cubicTo(16f, 34f, 36f, 24f, 64f, 24f)
                cubicTo(92f, 24f, 112f, 34f, 112f, 64f)
                cubicTo(112f, 94f, 92f, 108f, 64f, 108f)
                cubicTo(48f, 108f, 36f, 104f, 28f, 98f)
                lineTo(14f, 110f)
                lineTo(22f, 88f)
                cubicTo(18f, 80f, 16f, 72f, 16f, 62f)
                close()
            }
            drawPath(
                body,
                Brush.radialGradient(
                    colors = listOf(Color(0xFF4ADE80), Color(0xFF22C55E), Color(0xFF15803D)),
                    center = Offset(46f, 42f),
                    radius = 86f,
                ),
            )
            // Румянец
            drawOval(Color(0x90FB7185), Offset(28f, 74f), Size(16f, 9f))
            drawOval(Color(0x90FB7185), Offset(84f, 74f), Size(16f, 9f))
            val ink = Color(0xFF0A1217)
            when (mood) {
                JimboMood.LOVE -> {
                    drawMiniHeart(Offset(46f, 62f), 16f, Color(0xFFF43F5E))
                    drawMiniHeart(Offset(82f, 62f), 16f, Color(0xFFF43F5E))
                }
                JimboMood.COOL -> {
                    drawRoundRect(ink, Offset(28f, 50f), Size(32f, 22f), CornerRadius(6f, 6f))
                    drawRoundRect(ink, Offset(68f, 50f), Size(32f, 22f), CornerRadius(6f, 6f))
                    drawLine(ink, Offset(58f, 56f), Offset(70f, 56f), strokeWidth = 4f)
                }
                JimboMood.HAPPY, JimboMood.PARTY -> {
                    drawPath(Path().apply { moveTo(36f, 66f); quadraticTo(46f, 50f, 56f, 66f) }, ink, style = Stroke(5f, cap = StrokeCap.Round))
                    drawPath(Path().apply { moveTo(72f, 66f); quadraticTo(82f, 50f, 92f, 66f) }, ink, style = Stroke(5f, cap = StrokeCap.Round))
                }
                JimboMood.DIZZY -> {
                    drawLine(ink, Offset(38f, 54f), Offset(54f, 70f), strokeWidth = 5f, cap = StrokeCap.Round)
                    drawLine(ink, Offset(54f, 54f), Offset(38f, 70f), strokeWidth = 5f, cap = StrokeCap.Round)
                    drawLine(ink, Offset(74f, 54f), Offset(90f, 70f), strokeWidth = 5f, cap = StrokeCap.Round)
                    drawLine(ink, Offset(90f, 54f), Offset(74f, 70f), strokeWidth = 5f, cap = StrokeCap.Round)
                }
                else -> {
                    drawOval(Color.White, Offset(38f, 50f), Size(18f, 22f))
                    drawOval(Color.White, Offset(72f, 50f), Size(18f, 22f))
                    drawCircle(ink, 5.5f, Offset(47f, 61f))
                    drawCircle(ink, 5.5f, Offset(81f, 61f))
                }
            }
            // Рот
            when (mood) {
                JimboMood.SAD -> drawPath(
                    Path().apply { moveTo(48f, 92f); quadraticTo(64f, 78f, 80f, 92f) },
                    ink,
                    style = Stroke(5.5f, cap = StrokeCap.Round),
                )
                else -> drawPath(
                    Path().apply { moveTo(48f, 82f); quadraticTo(64f, 98f, 80f, 82f) },
                    ink,
                    style = Stroke(5.5f, cap = StrokeCap.Round),
                )
            }
            if (mood == JimboMood.FIRE) {
                drawSparkle(Offset(106f, 26f), 14f, Color(0xFFF97316))
            } else if (mood == JimboMood.PARTY) {
                drawSparkle(Offset(106f, 26f), 14f, Color(0xFFFDE047))
            }
        }
    }
}

/**
 * Рендерит текст сообщения, автоматически подменяя встроенные токены `*JIMBO:ID*`
 * на компактные векторные мини-эмодзи Jimbo (если токенов нет — обычный `Text` без оверхеда).
 */
@Composable
fun JimboStickerText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
) {
    if (!JimboStickerCatalog.containsInlineShortcode(text)) {
        Text(text = text, color = color, fontSize = fontSize, lineHeight = lineHeight, modifier = modifier)
        return
    }
    val segments = remember(text) { JimboStickerCatalog.tokenizeInline(text) }
    val annotated = remember(segments) {
        buildAnnotatedString {
            segments.forEach { seg ->
                when (seg) {
                    is JimboInlineSegment.Plain -> append(seg.text)
                    is JimboInlineSegment.Sticker -> appendInlineContent("jimbo_${seg.spec.id}", seg.spec.code)
                }
            }
        }
    }
    val inlineMap = remember(segments, fontSize) {
        val szSp = (fontSize.value * 1.38f).sp
        val szDp = (fontSize.value * 1.32f).dp
        buildMap<String, InlineTextContent> {
            segments.forEach { seg ->
                if (seg is JimboInlineSegment.Sticker) {
                    put(
                        "jimbo_${seg.spec.id}",
                        InlineTextContent(
                            Placeholder(szSp, szSp, PlaceholderVerticalAlign.TextCenter)
                        ) {
                            JimboMiniEmoji(mood = seg.spec.mood, size = szDp)
                        },
                    )
                }
            }
        }
    }
    Text(
        text = annotated,
        inlineContent = inlineMap,
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        modifier = modifier,
    )
}
