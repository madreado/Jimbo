package dev.jimmnext.android

import android.content.Context
import dev.jimmnext.data.SqliteHistoryStore
import dev.jimmnext.domain.ChatHistoryStore
import dev.jimmnext.domain.StoredChatMeta
import dev.jimmnext.domain.StoredMessageRecord

/**
 * Android-обёртка над единым KMP-хранилищем [SqliteHistoryStore] (`BundledSQLiteDriver`, `WAL` + `FTS5 trigram`).
 * Открывает прежний файл `jimmnext_history.db`, поэтому вся история из `v1.3.0–v1.3.2`
 * мигрирует на схему `v2` (колонка `text_lc` + индекс `messages_fts`) автоматически и без потерь.
 */
class AndroidHistoryDb(context: Context) : ChatHistoryStore {

    private val delegate: SqliteHistoryStore by lazy {
        val dbFile = context.applicationContext.getDatabasePath(DB_NAME)
        dbFile.parentFile?.mkdirs()
        SqliteHistoryStore(
            dbPath = dbFile.absolutePath,
            workerName = "jimbo-android-sqlite",
        )
    }

    val ftsEnabled: Boolean
        get() = delegate.ftsEnabled

    val sqliteVersion: String
        get() = delegate.sqliteVersion

    override fun loadAccountMessages(accountId: String, limitPerChat: Int): Map<String, List<StoredMessageRecord>> =
        delegate.loadAccountMessages(accountId, limitPerChat)

    override fun loadAccountChatMeta(accountId: String): Map<String, StoredChatMeta> =
        delegate.loadAccountChatMeta(accountId)

    override fun upsertMessage(record: StoredMessageRecord) =
        delegate.upsertMessage(record)

    override fun updateMessageAck(accountId: String, chatId: String, uidOrCookie: String, newCookie: String, ackLevel: Int) =
        delegate.updateMessageAck(accountId, chatId, uidOrCookie, newCookie, ackLevel)

    override fun updateMessageTags(accountId: String, chatId: String, uid: String, tags: List<String>) =
        delegate.updateMessageTags(accountId, chatId, uid, tags)

    override fun deleteMessages(accountId: String, chatId: String, uids: Set<String>) =
        delegate.deleteMessages(accountId, chatId, uids)

    override fun upsertChatMeta(meta: StoredChatMeta) =
        delegate.upsertChatMeta(meta)

    override fun searchMessages(accountId: String, query: String, limit: Int): List<StoredMessageRecord> =
        delegate.searchMessages(accountId, query, limit)

    fun close() {
        delegate.close()
    }

    companion object {
        private const val DB_NAME = "jimmnext_history.db"
    }
}
