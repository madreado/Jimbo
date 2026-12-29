package dev.jimmnext.protocols.codec

/**
 * Компактный pure-KMP кодек JSON (RFC 8259) — 0 внешних зависимостей.
 * Защищён от чрезмерной вложенности (DoS) и поддерживает суррогатные пары `\uXXXX`.
 */
sealed class JsonValue {
    data class Obj(val entries: Map<String, JsonValue>) : JsonValue() {
        fun str(key: String): String? = (entries[key] as? Str)?.value
        fun num(key: String): Double? = (entries[key] as? Num)?.value
        fun long(key: String): Long? = (entries[key] as? Num)?.value?.toLong()
        fun bool(key: String): Boolean? = (entries[key] as? Bool)?.value
        fun obj(key: String): Obj? = entries[key] as? Obj
        fun arr(key: String): Arr? = entries[key] as? Arr
    }

    data class Arr(val items: List<JsonValue>) : JsonValue()
    data class Str(val value: String) : JsonValue()
    data class Num(val value: Double) : JsonValue()
    data class Bool(val value: Boolean) : JsonValue()
    data object Null : JsonValue()
}

object MiniJson {
    private const val MAX_DEPTH = 64

    fun parse(input: String): Result<JsonValue> = runCatching {
        val parser = Parser(input)
        val value = parser.parseValue(depth = 0)
        parser.skipWs()
        if (!parser.eof()) error("Trailing data at offset ${parser.pos}")
        value
    }

    fun parseObject(input: String): Result<JsonValue.Obj> = parse(input).mapCatching {
        it as? JsonValue.Obj ?: error("Expected JSON object")
    }

    fun obj(vararg pairs: Pair<String, Any?>): String = buildString {
        append('{')
        pairs.forEachIndexed { idx, (k, v) ->
            if (idx > 0) append(',')
            appendQuoted(this, k)
            append(':')
            appendAny(this, v)
        }
        append('}')
    }

    fun quote(value: String): String = buildString(value.length + 2) { appendQuoted(this, value) }

    private fun appendAny(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Int, is Long, is Double, is Float -> sb.append(value.toString())
            is String -> appendQuoted(sb, value)
            is List<*> -> {
                sb.append('[')
                value.forEachIndexed { idx, item ->
                    if (idx > 0) sb.append(',')
                    appendAny(sb, item)
                }
                sb.append(']')
            }
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                value.forEach { (k, v) ->
                    if (!first) sb.append(',')
                    first = false
                    appendQuoted(sb, k.toString())
                    sb.append(':')
                    appendAny(sb, v)
                }
                sb.append('}')
            }
            else -> appendQuoted(sb, value.toString())
        }
    }

    private fun appendQuoted(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    val hex = ch.code.toString(16).padStart(4, '0')
                    sb.append("\\u").append(hex)
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val s: String) {
        var pos = 0

        fun eof(): Boolean = pos >= s.length

        fun skipWs() {
            while (pos < s.length && (s[pos] == ' ' || s[pos] == '\t' || s[pos] == '\n' || s[pos] == '\r')) {
                pos++
            }
        }

        fun parseValue(depth: Int): JsonValue {
            if (depth > MAX_DEPTH) error("JSON nesting limit exceeded ($MAX_DEPTH)")
            skipWs()
            if (eof()) error("Unexpected EOF at $pos")
            return when (val ch = s[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> JsonValue.Str(parseString())
                't' -> expectLiteral("true", JsonValue.Bool(true))
                'f' -> expectLiteral("false", JsonValue.Bool(false))
                'n' -> expectLiteral("null", JsonValue.Null)
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected character '$ch' at $pos")
            }
        }

        private fun parseObject(depth: Int): JsonValue.Obj {
            pos++ // '{'
            val map = linkedMapOf<String, JsonValue>()
            skipWs()
            if (!eof() && s[pos] == '}') {
                pos++
                return JsonValue.Obj(map)
            }
            while (true) {
                skipWs()
                if (eof() || s[pos] != '"') error("Expected object key at $pos")
                val key = parseString()
                skipWs()
                if (eof() || s[pos] != ':') error("Expected ':' at $pos")
                pos++
                map[key] = parseValue(depth)
                skipWs()
                if (eof()) error("Unterminated JSON object")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonValue.Obj(map)
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(depth: Int): JsonValue.Arr {
            pos++ // '['
            val list = mutableListOf<JsonValue>()
            skipWs()
            if (!eof() && s[pos] == ']') {
                pos++
                return JsonValue.Arr(list)
            }
            while (true) {
                list += parseValue(depth)
                skipWs()
                if (eof()) error("Unterminated JSON array")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonValue.Arr(list)
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val ch = s[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (eof()) error("Unterminated escape at $pos")
                        when (val esc = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> sb.append(readHexChar())
                            else -> error("Invalid escape '\\$esc' at $pos")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated JSON string")
        }

        private fun readHexChar(): Char {
            if (pos + 4 > s.length) error("Truncated \\u escape at $pos")
            val hex = s.substring(pos, pos + 4)
            pos += 4
            return hex.toInt(16).toChar()
        }

        private fun parseNumber(): JsonValue.Num {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && s[pos] in '0'..'9') pos++
            if (pos < s.length && s[pos] == '.') {
                pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val raw = s.substring(start, pos)
            val value = raw.toDoubleOrNull() ?: error("Invalid number '$raw' at $start")
            return JsonValue.Num(value)
        }

        private fun expectLiteral(literal: String, result: JsonValue): JsonValue {
            if (!s.startsWith(literal, startIndex = pos)) error("Expected '$literal' at $pos")
            pos += literal.length
            return result
        }
    }
}
