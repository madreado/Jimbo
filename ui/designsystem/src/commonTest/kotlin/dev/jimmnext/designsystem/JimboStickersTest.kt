package dev.jimmnext.designsystem

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JimboStickersTest {

    @Test
    fun catalogHasUniqueIdsCodesAndReactionTokens() {
        val all = JimboStickerCatalog.all
        assertTrue(all.size >= 12)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(all.size, all.map { it.code }.toSet().size)
        assertEquals(all.size, all.map { it.reactionToken }.toSet().size)
        assertTrue(all.all { it.code.startsWith("*JIMBO:") && it.code.endsWith("*") })
        assertTrue(all.all { it.classicFallback.isNotBlank() })
        assertTrue(JimboStickerCatalog.miniEmojis.size >= 6)
    }

    @Test
    fun exactAndReactionLookupsAreCaseInsensitiveAndSafe() {
        val hi = JimboStickerCatalog.findByExactText("  *jimbo:hi* ")
        assertNotNull(hi)
        assertEquals(JimboMood.WAVE, hi.mood)
        assertEquals("*HI*", hi.classicFallback)

        assertNull(JimboStickerCatalog.findByExactText("hello *JIMBO:HI*"))
        assertNull(JimboStickerCatalog.findByExactText("*JIMBO:UNKNOWN*"))

        val love = JimboStickerCatalog.findByReactionToken("JIMBO:LOVE")
        assertNotNull(love)
        assertEquals(JimboMood.LOVE, love.mood)
        assertNull(JimboStickerCatalog.findByReactionToken("👍"))
    }

    @Test
    fun inlineTokenizerParsesMixedTextAndPreservesUnknownTokens() {
        assertFalse(JimboStickerCatalog.containsInlineShortcode("Обычный привет :-)"))
        val plain = JimboStickerCatalog.tokenizeInline("Обычный привет :-)")
        assertEquals(listOf(JimboInlineSegment.Plain("Обычный привет :-)")), plain)

        val mixed = JimboStickerCatalog.tokenizeInline("Привет *JIMBO:HI*! Как *jimbo:coffee*? *JIMBO:NOPE*")
        assertEquals(5, mixed.size)
        assertEquals(JimboInlineSegment.Plain("Привет "), mixed[0])
        assertEquals("hi", (mixed[1] as JimboInlineSegment.Sticker).spec.id)
        assertEquals(JimboInlineSegment.Plain("! Как "), mixed[2])
        assertEquals("coffee", (mixed[3] as JimboInlineSegment.Sticker).spec.id)
        assertEquals(JimboInlineSegment.Plain("? *JIMBO:NOPE*"), mixed[4])
    }
}
