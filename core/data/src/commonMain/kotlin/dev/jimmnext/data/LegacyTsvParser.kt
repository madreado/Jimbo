package dev.jimmnext.data

import dev.jimmnext.domain.StoredChatMeta
import dev.jimmnext.domain.StoredMessageRecord

/**
 * Результат разбора устаревшего TSV-файла Desktop (`~/.jimmnext/history_v1.dat`)
 * для однократной безопасной миграции в SQLite.
 */
data class LegacyHistorySnapshot(
    val messages: List<StoredMessageRecord>,
    val metas: List<StoredChatMeta>,
)

/**
 * Pure-KMP парсер legacy TSV-формата `history_v1.dat` (без java.*).
 */
object LegacyTsvParser {
    private const val TAG_SEP = "\u001F"

    fun parse(content: String): LegacyHistorySnapshot {
        val messages = mutableListOf<StoredMessageRecord>()
        val metas = mutableListOf<StoredChatMeta>()

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isEmpty()) return@forEach
            val parts = line.split('\t')
            when (parts.firstOrNull()) {
                "M" -> if (parts.size >= 16) {
                    val tagsRaw = unescape(parts[12])
                    messages += StoredMessageRecord(
                        accountId = unescape(parts[1]),
                        chatId = unescape(parts[2]),
                        uid = unescape(parts[3]),
                        protocolMsgId = unescape(parts[4]),
                        outgoing = parts[5] == "1",
                        text = unescape(parts[6]),
                        protocolId = unescape(parts[7]),
                        timeLabel = unescape(parts[8]),
                        dateLabel = unescape(parts[9]),
                        timestampMs = parts[10].toLongOrNull() ?: 0L,
                        ackLevel = parts[11].toIntOrNull() ?: 0,
                        tags = if (tagsRaw.isEmpty()) emptyList() else tagsRaw.split(TAG_SEP).filter { it.isNotEmpty() },
                        replyToUid = unescape(parts[13]).ifEmpty { null },
                        replyToAuthor = unescape(parts[14]).ifEmpty { null },
                        replyToPreview = unescape(parts[15]).ifEmpty { null },
                    )
                }

                "C" -> if (parts.size >= 10) {
                    metas += StoredChatMeta(
                        accountId = unescape(parts[1]),
                        chatId = unescape(parts[2]),
                        displayName = unescape(parts[3]),
                        draft = unescape(parts[4]),
                        isArchived = parts[5] == "1",
                        isPinned = parts[6] == "1",
                        isMuted = parts[7] == "1",
                        lastActivityMs = parts[8].toLongOrNull() ?: 0L,
                        lastReadTimestampMs = parts[9].toLongOrNull() ?: 0L,
                    )
                }
            }
        }
        return LegacyHistorySnapshot(messages = messages, metas = metas)
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '\\' -> sb.append('\\')
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }
}
