package dev.jimmnext.protocols.codec

/**
 * Компактный pure-KMP XML-утилитный модуль для потокового протокола XMPP (RFC 6120/6121).
 * Включает защиту от чрезмерных буферов и безопасное экранирование сущностей.
 */
object XmlLite {
    private const val MAX_STANZA_BUFFER = 262_144

    fun escape(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    fun unescape(text: String): String {
        if (!text.contains('&')) return text
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '&') {
                val semi = text.indexOf(';', startIndex = i + 1)
                if (semi > i + 1 && semi - i <= 10) {
                    val entity = text.substring(i + 1, semi)
                    val decoded = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity.startsWith("#x") || entity.startsWith("#X") ->
                            entity.substring(2).toIntOrNull(16)?.let { codePointToString(it) }
                        entity.startsWith("#") ->
                            entity.substring(1).toIntOrNull(10)?.let { codePointToString(it) }
                        else -> null
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun codePointToString(cp: Int): String? {
        if (cp <= 0 || cp > 0x10FFFF) return null
        return if (cp <= 0xFFFF) {
            cp.toChar().toString()
        } else {
            val offset = cp - 0x10000
            charArrayOf(
                (0xD800 + (offset ushr 10)).toChar(),
                (0xDC00 + (offset and 0x3FF)).toChar(),
            ).concatToString()
        }
    }

    /** Извлекает значение атрибута из открывающего тега или элемента (поддерживает `'` и `"`). */
    fun attr(xml: String, name: String): String? {
        val openEnd = xml.indexOf('>').let { if (it < 0) xml.length else it }
        val header = xml.substring(0, openEnd)
        val regex = Regex("""\b${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)')""")
        val m = regex.find(header) ?: return null
        return unescape(m.groupValues[1].ifEmpty { m.groupValues[2] })
    }

    /** Возвращает раскодированное текстовое содержимое первого вхождения тега `<tag>...</tag>`. */
    fun childText(xml: String, tagName: String): String? {
        val regex = Regex("""<${Regex.escape(tagName)}(?:\s[^>]*)?>(.*?)</${Regex.escape(tagName)}>""", setOf(RegexOption.DOT_MATCHES_ALL))
        val m = regex.find(xml) ?: return null
        return unescape(m.groupValues[1])
    }

    /** Находит все элементы `<tag ...>...</tag>` и `<tag .../>` (например, `<item>` в roster). */
    fun findElements(xml: String, tagName: String): List<String> {
        val esc = Regex.escape(tagName)
        val regex = Regex("""<$esc(?:\s[^>]*?)?(?:/>|>.*?</$esc>)""", setOf(RegexOption.DOT_MATCHES_ALL))
        return regex.findAll(xml).map { it.value }.toList()
    }

    fun hasTag(xml: String, tagName: String): Boolean {
        val esc = Regex.escape(tagName)
        return Regex("""<$esc(?:\s|/?>)""").containsMatchIn(xml)
    }

    /**
     * Потоковый выделитель верхнеуровневых XMPP-станз из TCP-буфера.
     * Безопасно пропускает декларацию `<?xml ...?>`, открывающий `<stream:stream ...>`
     * и возвращает `</stream:stream>` как отдельный токен.
     */
    class StanzaBuffer {
        private val buf = StringBuilder()

        fun append(chunk: String) {
            if (buf.length + chunk.length > MAX_STANZA_BUFFER) {
                error("XMPP stanza buffer overflow (>$MAX_STANZA_BUFFER chars)")
            }
            buf.append(chunk)
        }

        fun clear() {
            buf.setLength(0)
        }

        fun nextStanza(): String? {
            while (true) {
                // Убираем пробелы в начале
                var start = 0
                while (start < buf.length && buf[start] <= ' ') start++
                if (start > 0) buf.delete(0, start)
                if (buf.isEmpty()) return null

                val s = buf.toString()
                if (s[0] != '<') {
                    val nextLt = s.indexOf('<')
                    if (nextLt < 0) {
                        buf.setLength(0)
                        return null
                    }
                    buf.delete(0, nextLt)
                    continue
                }

                // <?xml ...?>
                if (s.startsWith("<?")) {
                    val end = s.indexOf("?>")
                    if (end < 0) return null
                    val token = s.substring(0, end + 2)
                    buf.delete(0, end + 2)
                    continue
                }

                // Закрытие потока
                if (s.startsWith("</stream:stream")) {
                    val end = s.indexOf('>')
                    if (end < 0) return null
                    val token = s.substring(0, end + 1)
                    buf.delete(0, end + 1)
                    return token
                }

                // Открытие потока (<stream:stream ...>) — не ждём парного закрывающего тега
                if (s.startsWith("<stream:stream")) {
                    val end = findTagClose(s, 0)
                    if (end < 0) return null
                    val token = s.substring(0, end + 1)
                    buf.delete(0, end + 1)
                    return token
                }

                // Обычная станза с отслеживанием глубины вложенности
                var pos = 0
                var depth = 0
                while (pos < s.length) {
                    val lt = s.indexOf('<', startIndex = pos)
                    if (lt < 0) return null
                    if (s.startsWith("<!--", lt)) {
                        val cEnd = s.indexOf("-->", lt + 4)
                        if (cEnd < 0) return null
                        pos = cEnd + 3
                        continue
                    }
                    val gt = findTagClose(s, lt)
                    if (gt < 0) return null
                    val isClosing = lt + 1 < s.length && s[lt + 1] == '/'
                    val isSelfClosing = !isClosing && gt > lt && s[gt - 1] == '/'
                    when {
                        isClosing -> {
                            depth--
                            pos = gt + 1
                            if (depth <= 0) {
                                val stanza = s.substring(0, pos)
                                buf.delete(0, pos)
                                return stanza
                            }
                        }
                        isSelfClosing -> {
                            pos = gt + 1
                            if (depth == 0) {
                                val stanza = s.substring(0, pos)
                                buf.delete(0, pos)
                                return stanza
                            }
                        }
                        else -> {
                            depth++
                            pos = gt + 1
                        }
                    }
                }
                return null
            }
        }

        private fun findTagClose(s: String, start: Int): Int {
            var quote: Char? = null
            for (i in start until s.length) {
                val ch = s[i]
                if (quote != null) {
                    if (ch == quote) quote = null
                } else {
                    when (ch) {
                        '"', '\'' -> quote = ch
                        '>' -> return i
                    }
                }
            }
            return -1
        }
    }
}
