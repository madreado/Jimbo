package dev.jimmnext.data

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.jimmnext.domain.ChatHistoryStore
import dev.jimmnext.domain.StoredChatMeta
import dev.jimmnext.domain.StoredMessageRecord
import kotlin.concurrent.Volatile

/**
 * Единое кроссплатформенное ACID-хранилище истории и метаданных для Android, Desktop и iOS
 * поверх SQLite (`Public Domain`) + `androidx.sqlite:sqlite-bundled` (`Apache 2.0`).
 *
 * Особенности:
 * - Режим `WAL` + `synchronous = NORMAL` (быстрая запись и устойчивость к сбоям).
 * - Одинаковая свежая версия SQLite с `FTS5 trigram` на всех ОС (включая старые Android).
 * - Колонка `text_lc` приводится к нижнему регистру средствами Kotlin (полный Unicode/кириллица/«Ё»),
 *   т.к. стандартный `LOWER()` и `trigram case_sensitive 0` в SQLite без ICU работают только с ASCII.
 * - Бесшовная in-place миграция legacy-схемы `v1` (`jimmnext_history.db` на Android).
 * - Пароли и auth cookies сюда НИКОГДА не записываются (ADR-003).
 */
class SqliteHistoryStore(
    dbPath: String,
    driver: SQLiteDriver = BundledSQLiteDriver(),
    private val asyncWrites: Boolean = true,
    workerName: String = "jimbo-sqlite-writer",
) : ChatHistoryStore {

    private val lock = SyncLock()
    private val writer = SerialBackgroundExecutor(workerName)
    private val connection: SQLiteConnection = driver.open(dbPath)
    private var closed = false

    @Volatile
    var ftsEnabled: Boolean = false
        private set

    @Volatile
    var sqliteVersion: String = ""
        private set

    init {
        lock.withLock {
            configurePragmas(connection)
            sqliteVersion = querySingleText(connection, "SELECT sqlite_version()").orEmpty()
            ensureSchemaAndMigrate(connection)
        }
    }

    private fun configurePragmas(conn: SQLiteConnection) {
        // На :memory: WAL возвращает "memory" — безопасно не падаем
        runCatching { conn.execSQL("PRAGMA journal_mode = WAL") }
        runCatching { conn.execSQL("PRAGMA synchronous = NORMAL") }
        runCatching { conn.execSQL("PRAGMA busy_timeout = 5000") }
        runCatching { conn.execSQL("PRAGMA temp_store = MEMORY") }
        runCatching { conn.execSQL("PRAGMA cache_size = -4000") }
        runCatching { conn.execSQL("PRAGMA foreign_keys = ON") }
    }

    private fun ensureSchemaAndMigrate(conn: SQLiteConnection) {
        conn.execSQL(
            """
            CREATE TABLE IF NOT EXISTS messages (
                account_id TEXT NOT NULL,
                chat_id TEXT NOT NULL,
                uid TEXT NOT NULL,
                protocol_msg_id TEXT NOT NULL,
                outgoing INTEGER NOT NULL,
                text TEXT NOT NULL,
                text_lc TEXT NOT NULL DEFAULT '',
                protocol_id TEXT NOT NULL,
                time_label TEXT NOT NULL,
                date_label TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                ack_level INTEGER NOT NULL,
                tags TEXT NOT NULL,
                reply_to_uid TEXT,
                reply_to_author TEXT,
                reply_to_preview TEXT,
                PRIMARY KEY (account_id, chat_id, uid)
            )
            """.trimIndent(),
        )

        // Миграция с Android SQLiteOpenHelper v1 (где ещё не было колонки text_lc)
        if (!hasColumn(conn, "messages", "text_lc")) {
            conn.execSQL("ALTER TABLE messages ADD COLUMN text_lc TEXT NOT NULL DEFAULT ''")
        }

        conn.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_messages_chat_ts ON messages (account_id, chat_id, timestamp_ms)",
        )
        conn.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_messages_cookie ON messages (account_id, chat_id, protocol_msg_id)",
        )
        conn.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_messages_acc_ts ON messages (account_id, timestamp_ms DESC)",
        )

        conn.execSQL(
            """
            CREATE TABLE IF NOT EXISTS chat_meta (
                account_id TEXT NOT NULL,
                chat_id TEXT NOT NULL,
                display_name TEXT NOT NULL,
                draft TEXT NOT NULL,
                is_archived INTEGER NOT NULL,
                is_pinned INTEGER NOT NULL,
                is_muted INTEGER NOT NULL,
                last_activity_ms INTEGER NOT NULL,
                last_read_ts_ms INTEGER NOT NULL,
                PRIMARY KEY (account_id, chat_id)
            )
            """.trimIndent(),
        )

        conn.execSQL(
            """
            CREATE TABLE IF NOT EXISTS schema_meta (
                key TEXT PRIMARY KEY NOT NULL,
                value TEXT NOT NULL
            )
            """.trimIndent(),
        )

        ftsEnabled = runCatching {
            conn.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS messages_fts USING fts5(
                    text_lc,
                    tokenize = 'trigram'
                )
                """.trimIndent(),
            )
            true
        }.getOrDefault(false)

        val currentVersion = querySingleLong(conn, "PRAGMA user_version")
        val ftsVersion = getMetaFlagInternal(conn, KEY_FTS_VERSION)
        val needsFullBackfill = currentVersion < SCHEMA_VERSION ||
            (ftsEnabled && ftsVersion != FTS_VERSION_VALUE)

        if (needsFullBackfill) {
            inTransaction(conn) {
                backfillLowercaseText(conn)
                if (ftsEnabled) {
                    rebuildFtsInternal(conn)
                    setMetaFlagInternal(conn, KEY_FTS_VERSION, FTS_VERSION_VALUE)
                }
                conn.execSQL("PRAGMA user_version = $SCHEMA_VERSION")
            }
        }
    }

    private fun backfillLowercaseText(conn: SQLiteConnection) {
        val pending = mutableListOf<Pair<Long, String>>()
        conn.prepare("SELECT rowid, text, text_lc FROM messages").use { stmt ->
            while (stmt.step()) {
                val rowId = stmt.getLong(0)
                val text = stmt.getText(1)
                val existingLc = stmt.getText(2)
                val expectedLc = text.lowercase()
                if (existingLc != expectedLc) {
                    pending += rowId to expectedLc
                }
            }
        }
        if (pending.isNotEmpty()) {
            conn.prepare("UPDATE messages SET text_lc = ? WHERE rowid = ?").use { upd ->
                pending.forEach { (rowId, lc) ->
                    upd.reset()
                    upd.bindText(1, lc)
                    upd.bindLong(2, rowId)
                    upd.step()
                }
            }
        }
    }

    private fun rebuildFtsInternal(conn: SQLiteConnection) {
        conn.execSQL("DELETE FROM messages_fts")
        conn.execSQL("INSERT INTO messages_fts(rowid, text_lc) SELECT rowid, text_lc FROM messages")
    }

    override fun loadAccountMessages(
        accountId: String,
        limitPerChat: Int,
    ): Map<String, List<StoredMessageRecord>> {
        val safeLimit = limitPerChat.coerceIn(1, 5_000)
        return lock.withLock {
            if (closed) return@withLock emptyMap()
            val result = linkedMapOf<String, MutableList<StoredMessageRecord>>()
            runCatching {
                val sql = """
                    SELECT chat_id, uid, protocol_msg_id, outgoing, text, protocol_id,
                           time_label, date_label, timestamp_ms, ack_level, tags,
                           reply_to_uid, reply_to_author, reply_to_preview
                    FROM (
                        SELECT chat_id, uid, protocol_msg_id, outgoing, text, protocol_id,
                               time_label, date_label, timestamp_ms, ack_level, tags,
                               reply_to_uid, reply_to_author, reply_to_preview,
                               ROW_NUMBER() OVER (
                                   PARTITION BY chat_id
                                   ORDER BY timestamp_ms DESC, rowid DESC
                               ) AS rn,
                               rowid AS orig_rowid
                        FROM messages
                        WHERE account_id = ?
                    )
                    WHERE rn <= ?
                    ORDER BY chat_id ASC, timestamp_ms ASC, orig_rowid ASC
                """.trimIndent()
                connection.prepare(sql).use { stmt ->
                    stmt.bindText(1, accountId)
                    stmt.bindLong(2, safeLimit.toLong())
                    while (stmt.step()) {
                        val rec = readMessageRow(accountId, stmt)
                        result.getOrPut(rec.chatId) { mutableListOf() }.add(rec)
                    }
                }
            }
            result
        }
    }

    override fun loadAccountChatMeta(accountId: String): Map<String, StoredChatMeta> {
        return lock.withLock {
            if (closed) return@withLock emptyMap()
            val result = linkedMapOf<String, StoredChatMeta>()
            runCatching {
                val sql = """
                    SELECT chat_id, display_name, draft, is_archived, is_pinned, is_muted,
                           last_activity_ms, last_read_ts_ms
                    FROM chat_meta
                    WHERE account_id = ?
                """.trimIndent()
                connection.prepare(sql).use { stmt ->
                    stmt.bindText(1, accountId)
                    while (stmt.step()) {
                        val chatId = stmt.getText(0)
                        result[chatId] = StoredChatMeta(
                            accountId = accountId,
                            chatId = chatId,
                            displayName = stmt.getText(1),
                            draft = stmt.getText(2),
                            isArchived = stmt.getLong(3) != 0L,
                            isPinned = stmt.getLong(4) != 0L,
                            isMuted = stmt.getLong(5) != 0L,
                            lastActivityMs = stmt.getLong(6),
                            lastReadTimestampMs = stmt.getLong(7),
                        )
                    }
                }
            }
            result
        }
    }

    override fun upsertMessage(record: StoredMessageRecord) {
        enqueueWrite {
            inTransaction(connection) {
                upsertMessageInternal(connection, record)
            }
        }
    }

    override fun updateMessageAck(
        accountId: String,
        chatId: String,
        uidOrCookie: String,
        newCookie: String,
        ackLevel: Int,
    ) {
        enqueueWrite {
            connection.prepare(
                """
                UPDATE messages
                SET protocol_msg_id = ?, ack_level = ?
                WHERE account_id = ? AND chat_id = ? AND (uid = ? OR (outgoing = 1 AND protocol_msg_id = ?))
                """.trimIndent(),
            ).use { stmt ->
                stmt.bindText(1, newCookie)
                stmt.bindLong(2, ackLevel.toLong())
                stmt.bindText(3, accountId)
                stmt.bindText(4, chatId)
                stmt.bindText(5, uidOrCookie)
                stmt.bindText(6, uidOrCookie)
                stmt.step()
            }
        }
    }

    override fun updateMessageTags(accountId: String, chatId: String, uid: String, tags: List<String>) {
        val joined = tags.joinToString(TAG_SEP)
        enqueueWrite {
            connection.prepare(
                "UPDATE messages SET tags = ? WHERE account_id = ? AND chat_id = ? AND uid = ?",
            ).use { stmt ->
                stmt.bindText(1, joined)
                stmt.bindText(2, accountId)
                stmt.bindText(3, chatId)
                stmt.bindText(4, uid)
                stmt.step()
            }
        }
    }

    override fun deleteMessages(accountId: String, chatId: String, uids: Set<String>) {
        if (uids.isEmpty()) return
        val ids = uids.toList()
        enqueueWrite {
            inTransaction(connection) {
                ids.forEach { uid ->
                    val rowId = findMessageRowId(connection, accountId, chatId, uid)
                    if (rowId != null && ftsEnabled) {
                        connection.prepare("DELETE FROM messages_fts WHERE rowid = ?").use { ftsDel ->
                            ftsDel.bindLong(1, rowId)
                            ftsDel.step()
                        }
                    }
                    connection.prepare(
                        "DELETE FROM messages WHERE account_id = ? AND chat_id = ? AND uid = ?",
                    ).use { del ->
                        del.bindText(1, accountId)
                        del.bindText(2, chatId)
                        del.bindText(3, uid)
                        del.step()
                    }
                }
            }
        }
    }

    override fun upsertChatMeta(meta: StoredChatMeta) {
        enqueueWrite {
            upsertChatMetaInternal(connection, meta)
        }
    }

    override fun searchMessages(accountId: String, query: String, limit: Int): List<StoredMessageRecord> {
        val needle = query.trim().lowercase()
        if (needle.length < 2) return emptyList()
        val safeLimit = limit.coerceIn(1, 200)

        return lock.withLock {
            if (closed) return@withLock emptyList()
            if (ftsEnabled && needle.length >= 3) {
                val ftsHits = runCatching { searchViaFts5(connection, accountId, needle, safeLimit) }.getOrNull()
                if (ftsHits != null) return@withLock ftsHits
            }
            runCatching { searchViaLike(connection, accountId, needle, safeLimit) }.getOrDefault(emptyList())
        }
    }

    private fun searchViaFts5(
        conn: SQLiteConnection,
        accountId: String,
        needleLc: String,
        limit: Int,
    ): List<StoredMessageRecord> {
        // Оборачиваем в двойные кавычки как phrase query — спецсимволы (*, -, :, ()) не ломают синтаксис FTS5
        val ftsExpr = "\"" + needleLc.replace("\"", "\"\"") + "\""
        val hits = mutableListOf<StoredMessageRecord>()
        val sql = """
            SELECT m.chat_id, m.uid, m.protocol_msg_id, m.outgoing, m.text, m.protocol_id,
                   m.time_label, m.date_label, m.timestamp_ms, m.ack_level, m.tags,
                   m.reply_to_uid, m.reply_to_author, m.reply_to_preview
            FROM messages_fts f
            INNER JOIN messages m ON m.rowid = f.rowid
            WHERE messages_fts MATCH ? AND m.account_id = ?
            ORDER BY m.timestamp_ms DESC, m.rowid DESC
            LIMIT ?
        """.trimIndent()
        conn.prepare(sql).use { stmt ->
            stmt.bindText(1, ftsExpr)
            stmt.bindText(2, accountId)
            stmt.bindLong(3, limit.toLong())
            while (stmt.step()) {
                hits += readMessageRow(accountId, stmt)
            }
        }
        return hits
    }

    private fun searchViaLike(
        conn: SQLiteConnection,
        accountId: String,
        needleLc: String,
        limit: Int,
    ): List<StoredMessageRecord> {
        val escaped = needleLc
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        val hits = mutableListOf<StoredMessageRecord>()
        val sql = """
            SELECT chat_id, uid, protocol_msg_id, outgoing, text, protocol_id,
                   time_label, date_label, timestamp_ms, ack_level, tags,
                   reply_to_uid, reply_to_author, reply_to_preview
            FROM messages
            WHERE account_id = ? AND text_lc LIKE ? ESCAPE '\'
            ORDER BY timestamp_ms DESC, rowid DESC
            LIMIT ?
        """.trimIndent()
        conn.prepare(sql).use { stmt ->
            stmt.bindText(1, accountId)
            stmt.bindText(2, "%$escaped%")
            stmt.bindLong(3, limit.toLong())
            while (stmt.step()) {
                hits += readMessageRow(accountId, stmt)
            }
        }
        return hits
    }

    /**
     * Атомарный пакетный импорт (используется для однократной миграции Desktop TSV → SQLite).
     */
    fun importAll(
        messages: List<StoredMessageRecord>,
        metas: List<StoredChatMeta>,
        metaFlagKey: String? = null,
        metaFlagValue: String = "1",
    ) {
        if (messages.isEmpty() && metas.isEmpty() && metaFlagKey == null) return
        flush()
        lock.withLock {
            if (closed) return@withLock
            inTransaction(connection) {
                messages.forEach { upsertMessageInternal(connection, it) }
                metas.forEach { upsertChatMetaInternal(connection, it) }
                if (metaFlagKey != null) {
                    setMetaFlagInternal(connection, metaFlagKey, metaFlagValue)
                }
            }
        }
    }

    fun getMetaFlag(key: String): String? = lock.withLock {
        if (closed) null else getMetaFlagInternal(connection, key)
    }

    fun setMetaFlag(key: String, value: String) = lock.withLock {
        if (!closed) setMetaFlagInternal(connection, key, value)
    }

    fun countMessages(): Long = lock.withLock {
        if (closed) 0L else querySingleLong(connection, "SELECT COUNT(*) FROM messages")
    }

    fun countFtsRows(): Long = lock.withLock {
        if (closed || !ftsEnabled) 0L else querySingleLong(connection, "SELECT COUNT(*) FROM messages_fts")
    }

    fun flush() {
        writer.flush()
    }

    fun close() {
        writer.shutdown()
        lock.withLock {
            if (!closed) {
                closed = true
                runCatching { connection.close() }
            }
        }
    }

    private fun enqueueWrite(block: () -> Unit) {
        val run: () -> Unit = {
            lock.withLock {
                if (!closed) {
                    runCatching(block)
                }
            }
        }
        if (asyncWrites) writer.execute(run) else run()
    }

    private fun upsertMessageInternal(conn: SQLiteConnection, record: StoredMessageRecord) {
        val textLc = record.text.lowercase()
        val tagsRaw = record.tags.joinToString(TAG_SEP)
        // ON CONFLICT DO UPDATE сохраняет существующий rowid записи
        conn.prepare(
            """
            INSERT INTO messages (
                account_id, chat_id, uid, protocol_msg_id, outgoing, text, text_lc,
                protocol_id, time_label, date_label, timestamp_ms, ack_level, tags,
                reply_to_uid, reply_to_author, reply_to_preview
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(account_id, chat_id, uid) DO UPDATE SET
                protocol_msg_id = excluded.protocol_msg_id,
                outgoing = excluded.outgoing,
                text = excluded.text,
                text_lc = excluded.text_lc,
                protocol_id = excluded.protocol_id,
                time_label = excluded.time_label,
                date_label = excluded.date_label,
                timestamp_ms = excluded.timestamp_ms,
                ack_level = excluded.ack_level,
                tags = excluded.tags,
                reply_to_uid = excluded.reply_to_uid,
                reply_to_author = excluded.reply_to_author,
                reply_to_preview = excluded.reply_to_preview
            """.trimIndent(),
        ).use { stmt ->
            stmt.bindText(1, record.accountId)
            stmt.bindText(2, record.chatId)
            stmt.bindText(3, record.uid)
            stmt.bindText(4, record.protocolMsgId)
            stmt.bindLong(5, if (record.outgoing) 1L else 0L)
            stmt.bindText(6, record.text)
            stmt.bindText(7, textLc)
            stmt.bindText(8, record.protocolId)
            stmt.bindText(9, record.timeLabel)
            stmt.bindText(10, record.dateLabel)
            stmt.bindLong(11, record.timestampMs)
            stmt.bindLong(12, record.ackLevel.toLong())
            stmt.bindText(13, tagsRaw)
            stmt.bindNullableText(14, record.replyToUid)
            stmt.bindNullableText(15, record.replyToAuthor)
            stmt.bindNullableText(16, record.replyToPreview)
            stmt.step()
        }

        if (ftsEnabled) {
            val rowId = findMessageRowId(conn, record.accountId, record.chatId, record.uid)
            if (rowId != null) {
                conn.prepare("DELETE FROM messages_fts WHERE rowid = ?").use { del ->
                    del.bindLong(1, rowId)
                    del.step()
                }
                conn.prepare("INSERT INTO messages_fts(rowid, text_lc) VALUES (?, ?)").use { ins ->
                    ins.bindLong(1, rowId)
                    ins.bindText(2, textLc)
                    ins.step()
                }
            }
        }
    }

    private fun upsertChatMetaInternal(conn: SQLiteConnection, meta: StoredChatMeta) {
        conn.prepare(
            """
            INSERT INTO chat_meta (
                account_id, chat_id, display_name, draft, is_archived, is_pinned, is_muted,
                last_activity_ms, last_read_ts_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(account_id, chat_id) DO UPDATE SET
                display_name = excluded.display_name,
                draft = excluded.draft,
                is_archived = excluded.is_archived,
                is_pinned = excluded.is_pinned,
                is_muted = excluded.is_muted,
                last_activity_ms = excluded.last_activity_ms,
                last_read_ts_ms = excluded.last_read_ts_ms
            """.trimIndent(),
        ).use { stmt ->
            stmt.bindText(1, meta.accountId)
            stmt.bindText(2, meta.chatId)
            stmt.bindText(3, meta.displayName)
            stmt.bindText(4, meta.draft)
            stmt.bindLong(5, if (meta.isArchived) 1L else 0L)
            stmt.bindLong(6, if (meta.isPinned) 1L else 0L)
            stmt.bindLong(7, if (meta.isMuted) 1L else 0L)
            stmt.bindLong(8, meta.lastActivityMs)
            stmt.bindLong(9, meta.lastReadTimestampMs)
            stmt.step()
        }
    }

    private fun findMessageRowId(
        conn: SQLiteConnection,
        accountId: String,
        chatId: String,
        uid: String,
    ): Long? {
        conn.prepare(
            "SELECT rowid FROM messages WHERE account_id = ? AND chat_id = ? AND uid = ? LIMIT 1",
        ).use { stmt ->
            stmt.bindText(1, accountId)
            stmt.bindText(2, chatId)
            stmt.bindText(3, uid)
            return if (stmt.step()) stmt.getLong(0) else null
        }
    }

    private fun getMetaFlagInternal(conn: SQLiteConnection, key: String): String? {
        conn.prepare("SELECT value FROM schema_meta WHERE key = ? LIMIT 1").use { stmt ->
            stmt.bindText(1, key)
            return if (stmt.step()) stmt.getText(0) else null
        }
    }

    private fun setMetaFlagInternal(conn: SQLiteConnection, key: String, value: String) {
        conn.prepare(
            "INSERT INTO schema_meta(key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        ).use { stmt ->
            stmt.bindText(1, key)
            stmt.bindText(2, value)
            stmt.step()
        }
    }

    private fun hasColumn(conn: SQLiteConnection, table: String, column: String): Boolean {
        conn.prepare("PRAGMA table_info($table)").use { stmt ->
            while (stmt.step()) {
                if (stmt.getText(1) == column) return true
            }
        }
        return false
    }

    private fun querySingleLong(conn: SQLiteConnection, sql: String): Long {
        conn.prepare(sql).use { stmt ->
            return if (stmt.step()) stmt.getLong(0) else 0L
        }
    }

    private fun querySingleText(conn: SQLiteConnection, sql: String): String? {
        conn.prepare(sql).use { stmt ->
            return if (stmt.step()) stmt.getText(0) else null
        }
    }

    private inline fun inTransaction(conn: SQLiteConnection, block: () -> Unit) {
        conn.execSQL("BEGIN IMMEDIATE")
        try {
            block()
            conn.execSQL("COMMIT")
        } catch (t: Throwable) {
            runCatching { conn.execSQL("ROLLBACK") }
            throw t
        }
    }

    private fun readMessageRow(accountId: String, stmt: SQLiteStatement): StoredMessageRecord {
        val tagsRaw = stmt.getText(10)
        return StoredMessageRecord(
            accountId = accountId,
            chatId = stmt.getText(0),
            uid = stmt.getText(1),
            protocolMsgId = stmt.getText(2),
            outgoing = stmt.getLong(3) != 0L,
            text = stmt.getText(4),
            protocolId = stmt.getText(5),
            timeLabel = stmt.getText(6),
            dateLabel = stmt.getText(7),
            timestampMs = stmt.getLong(8),
            ackLevel = stmt.getLong(9).toInt(),
            tags = if (tagsRaw.isEmpty()) emptyList() else tagsRaw.split(TAG_SEP).filter { it.isNotEmpty() },
            replyToUid = stmt.getNullableText(11),
            replyToAuthor = stmt.getNullableText(12),
            replyToPreview = stmt.getNullableText(13),
        )
    }

    private fun SQLiteStatement.bindNullableText(index: Int, value: String?) {
        if (value == null) bindNull(index) else bindText(index, value)
    }

    private fun SQLiteStatement.getNullableText(index: Int): String? =
        if (isNull(index)) null else getText(index)

    companion object {
        const val SCHEMA_VERSION = 2
        const val KEY_FTS_VERSION = "fts_version"
        const val KEY_TSV_MIGRATED = "desktop_tsv_migrated_v1"
        private const val FTS_VERSION_VALUE = "trigram-lc-2"
        private const val TAG_SEP = "\u001F"
    }
}
