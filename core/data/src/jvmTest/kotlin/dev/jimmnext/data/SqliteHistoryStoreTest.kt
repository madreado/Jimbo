package dev.jimmnext.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import dev.jimmnext.domain.StoredChatMeta
import dev.jimmnext.domain.StoredMessageRecord
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SqliteHistoryStoreTest {

    private fun withTempDb(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("jimbo-sqlite-test").toFile()
        try {
            block(File(dir, "history.db"))
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun msg(
        accountId: String = "oscar-900900",
        chatId: String = "11111",
        uid: String,
        text: String,
        ts: Long,
        cookie: String = "c-$uid",
        outgoing: Boolean = false,
        ack: Int = 1,
        tags: List<String> = emptyList(),
        replyToUid: String? = null,
        replyToAuthor: String? = null,
        replyToPreview: String? = null,
    ) = StoredMessageRecord(
        accountId = accountId,
        chatId = chatId,
        uid = uid,
        protocolMsgId = cookie,
        outgoing = outgoing,
        text = text,
        protocolId = "oscar",
        timeLabel = "12:00",
        dateLabel = "29 декабря 2026",
        timestampMs = ts,
        ackLevel = ack,
        tags = tags,
        replyToUid = replyToUid,
        replyToAuthor = replyToAuthor,
        replyToPreview = replyToPreview,
    )

    @Test
    fun `bundled sqlite enables FTS5 and handles Cyrillic case-insensitive search`() = withTempDb { dbFile ->
        val store = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = false)
        try {
            assertTrue(store.ftsEnabled, "FTS5 must be enabled in BundledSQLiteDriver (sqlite=${store.sqliteVersion})")
            assertTrue(store.sqliteVersion.isNotBlank())

            store.upsertMessage(msg(uid = "1", text = "Привет МИР! Как дела с Ёлкой?", ts = 1000L))
            store.upsertMessage(msg(uid = "2", text = "Проверяем переподключение TLS в DeepSeek", ts = 2000L))
            store.upsertMessage(msg(uid = "3", text = "Кофе готов, всё ок!", ts = 3000L))
            store.upsertMessage(msg(accountId = "oscar-222222", uid = "4", text = "Привет чужой аккаунт", ts = 4000L))

            assertEquals(4L, store.countMessages())
            assertEquals(4L, store.countFtsRows())

            // Trigram FTS5: полный Unicode lowercase (кириллица, Ё, подстрока внутри слова)
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "привет").map { it.uid })
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "ПРИВЕТ").map { it.uid })
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "иве").map { it.uid })
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "ёлка".dropLast(1)).map { it.uid })
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "ЁЛК").map { it.uid })
            assertEquals(listOf("2"), store.searchMessages("oscar-900900", "подключ").map { it.uid })
            assertEquals(listOf("2"), store.searchMessages("oscar-900900", "deepseek").map { it.uid })

            // Короткий 2-символьный запрос (LIKE fallback по text_lc)
            assertEquals(listOf("3"), store.searchMessages("oscar-900900", "ОК").map { it.uid })
            // 1 символ — пусто
            assertTrue(store.searchMessages("oscar-900900", "а").isEmpty())
            // Изоляция между аккаунтами
            assertEquals(listOf("4"), store.searchMessages("oscar-222222", "привет").map { it.uid })
            assertFalse(store.searchMessages("oscar-900900", "чужой").isNotEmpty())
        } finally {
            store.close()
        }
    }

    @Test
    fun `upsert updates FTS index in place and delete removes FTS rows`() = withTempDb { dbFile ->
        val store = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = false)
        try {
            store.upsertMessage(msg(uid = "1", text = "Старый текст альфа", ts = 100L))
            store.upsertMessage(msg(uid = "2", text = "Второе сообщение бета", ts = 200L))
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "альфа").map { it.uid })

            // Обновление существующего сообщения должно заменить терм в FTS5 без дублей
            store.upsertMessage(msg(uid = "1", text = "Новый текст гамма", ts = 150L, tags = listOf("pinned")))
            assertTrue(store.searchMessages("oscar-900900", "альфа").isEmpty())
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "гамма").map { it.uid })
            assertEquals(2L, store.countMessages())
            assertEquals(2L, store.countFtsRows())

            // ACK и теги
            store.updateMessageAck("oscar-900900", "11111", "1", "cookie-99", ackLevel = 2)
            store.updateMessageTags("oscar-900900", "11111", "1", listOf("fav", "reply"))
            val loaded = store.loadAccountMessages("oscar-900900")["11111"]!!
            val updated = loaded.first { it.uid == "1" }
            assertEquals("cookie-99", updated.protocolMsgId)
            assertEquals(2, updated.ackLevel)
            assertEquals(listOf("fav", "reply"), updated.tags)

            // Удаление синхронно чистит FTS5
            store.deleteMessages("oscar-900900", "11111", setOf("1"))
            assertEquals(1L, store.countMessages())
            assertEquals(1L, store.countFtsRows())
            assertTrue(store.searchMessages("oscar-900900", "гамма").isEmpty())
        } finally {
            store.close()
        }
    }

    @Test
    fun `search safely escapes FTS5 syntax and SQL injection characters`() = withTempDb { dbFile ->
        val store = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = false)
        try {
            val tricky = """quote "test" * - (a OR b) : ' OR 1=1 -- 100% _path_\end"""
            store.upsertMessage(msg(uid = "1", text = tricky, ts = 100L))
            store.upsertMessage(msg(uid = "2", text = "обычная запись", ts = 200L))

            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "\"test\"").map { it.uid })
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "' OR 1=1 --").map { it.uid })
            assertEquals(listOf("1"), store.searchMessages("oscar-900900", "100% _path_").map { it.uid })
            assertTrue(store.searchMessages("oscar-900900", "%%%___***(((").isEmpty())
        } finally {
            store.close()
        }
    }

    @Test
    fun `window pagination returns latest messages per chat while search covers full history`() = withTempDb { dbFile ->
        val store = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = false)
        try {
            for (i in 1..250) {
                val text = if (i == 1) "уникальныйстарыймаркер самое начало" else "Сообщение номер $i"
                store.upsertMessage(msg(uid = "u$i", text = text, ts = i.toLong()))
            }

            val loaded = store.loadAccountMessages("oscar-900900", limitPerChat = 50)["11111"]!!
            assertEquals(50, loaded.size)
            assertEquals("u201", loaded.first().uid)
            assertEquals("u250", loaded.last().uid)

            // Полнотекстовый поиск видит даже самые старые сообщения вне окна загрузки
            assertEquals(listOf("u1"), store.searchMessages("oscar-900900", "старыймаркер").map { it.uid })
        } finally {
            store.close()
        }
    }

    @Test
    fun `migrates legacy Android schema v1 in place with Cyrillic backfill and FTS5`() = withTempDb { dbFile ->
        // Имитируем старую БД jimmnext_history.db (v1: без text_lc и без messages_fts)
        val rawConn = BundledSQLiteDriver().open(dbFile.absolutePath)
        try {
            rawConn.execSQL(
                """
                CREATE TABLE messages (
                    account_id TEXT NOT NULL,
                    chat_id TEXT NOT NULL,
                    uid TEXT NOT NULL,
                    protocol_msg_id TEXT NOT NULL,
                    outgoing INTEGER NOT NULL,
                    text TEXT NOT NULL,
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
            rawConn.execSQL(
                """
                CREATE TABLE chat_meta (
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
            rawConn.execSQL(
                """
                INSERT INTO messages VALUES (
                    'oscar-900900', '11112', 'old1', 'ck1', 0,
                    'Старая ПЕРЕПИСКА про Кириллицу!', 'oscar', '10:00', '28 декабря 2026',
                    500, 1, 'fav', NULL, NULL, NULL
                )
                """.trimIndent(),
            )
            rawConn.execSQL(
                """
                INSERT INTO chat_meta VALUES (
                    'oscar-900900', '11112', 'DeepSeek', 'черновик', 0, 1, 0, 500, 400
                )
                """.trimIndent(),
            )
            rawConn.execSQL("PRAGMA user_version = 1")
        } finally {
            rawConn.close()
        }

        val migrated = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = false)
        try {
            assertTrue(migrated.ftsEnabled)
            assertEquals(1L, migrated.countMessages())
            assertEquals(1L, migrated.countFtsRows())
            assertEquals(listOf("old1"), migrated.searchMessages("oscar-900900", "переписк").map { it.uid })
            assertEquals(listOf("old1"), migrated.searchMessages("oscar-900900", "кириллиц").map { it.uid })
            val meta = migrated.loadAccountChatMeta("oscar-900900")["11112"]!!
            assertEquals("DeepSeek", meta.displayName)
            assertEquals("черновик", meta.draft)
            assertTrue(meta.isPinned)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun `parses and imports legacy Desktop TSV snapshot across reopen`() = withTempDb { dbFile ->
        val tsv = listOf(
            "M\toscar-900900\t11121\tm1\tck1\t1\tПервая строка\\nВторая\\tстрока\\\\конец\toscar\t14:05\t29 декабря 2026\t1000\t2\tfav\u001Fpin\tr0\tAlice\tПривет",
            "C\toscar-900900\t11121\tPrivateChats\tне отправлено\t1\t0\t1\t1000\t900",
        ).joinToString("\n")

        val snap = LegacyTsvParser.parse(tsv)
        assertEquals(1, snap.messages.size)
        assertEquals("Первая строка\nВторая\tстрока\\конец", snap.messages[0].text)
        assertEquals(listOf("fav", "pin"), snap.messages[0].tags)
        assertEquals("Alice", snap.messages[0].replyToAuthor)
        assertEquals(1, snap.metas.size)

        val store = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = false)
        store.importAll(snap.messages, snap.metas, SqliteHistoryStore.KEY_TSV_MIGRATED, "1")
        store.close()

        val reopened = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = false)
        try {
            assertEquals("1", reopened.getMetaFlag(SqliteHistoryStore.KEY_TSV_MIGRATED))
            assertEquals(listOf("m1"), reopened.searchMessages("oscar-900900", "вторая").map { it.uid })
            val meta = reopened.loadAccountChatMeta("oscar-900900")["11121"]!!
            assertEquals("не отправлено", meta.draft)
            assertTrue(meta.isArchived)
            assertTrue(meta.isMuted)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun `async writes flush cleanly before reads and close`() = withTempDb { dbFile ->
        val store = SqliteHistoryStore(dbFile.absolutePath, asyncWrites = true)
        for (i in 1..200) {
            store.upsertMessage(msg(uid = "a$i", text = "Потоковая запись номер $i", ts = i.toLong()))
        }
        store.upsertChatMeta(StoredChatMeta("oscar-900900", "11111", displayName = "Test", isPinned = true))
        store.flush()
        assertEquals(200L, store.countMessages())
        assertEquals(200L, store.countFtsRows())
        assertEquals(listOf("a199"), store.searchMessages("oscar-900900", "номер 199").map { it.uid })
        store.close()
    }
}
