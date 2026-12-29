package dev.jimmnext.desktop

import dev.jimmnext.data.LegacyTsvParser
import dev.jimmnext.data.SqliteHistoryStore
import dev.jimmnext.domain.ChatHistoryStore
import dev.jimmnext.domain.StoredChatMeta
import dev.jimmnext.domain.StoredMessageRecord
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Desktop-обёртка над единым KMP-хранилищем [SqliteHistoryStore] (`BundledSQLiteDriver`, `WAL` + `FTS5 trigram`).
 * Заменяет прежнюю полную перезапись плоского TSV-файла (`O(N)`) на ACID SQLite (`O(log N)`).
 * При первом запуске автоматически и безопасно мигрирует `~/.jimmnext/history_v1.dat` в SQLite
 * и оставляет резервную копию `history_v1.dat.bak`.
 */
object DesktopHistoryStore : ChatHistoryStore {
    private val dataDir = File(System.getProperty("user.home"), ".jimmnext")
    private val dbFile = File(dataDir, "jimbo_history.db")
    private val legacyTsvFile = File(dataDir, "history_v1.dat")
    private val legacyBackupFile = File(dataDir, "history_v1.dat.bak")

    private val delegate: SqliteHistoryStore by lazy {
        dataDir.mkdirs()
        val store = SqliteHistoryStore(
            dbPath = dbFile.absolutePath,
            workerName = "jimbo-desktop-sqlite",
        )
        migrateLegacyTsvIfNeeded(store)
        store
    }

    private fun migrateLegacyTsvIfNeeded(store: SqliteHistoryStore) {
        if (store.getMetaFlag(SqliteHistoryStore.KEY_TSV_MIGRATED) == "1") return
        if (!legacyTsvFile.exists()) {
            store.setMetaFlag(SqliteHistoryStore.KEY_TSV_MIGRATED, "1")
            return
        }
        runCatching {
            val raw = legacyTsvFile.readText(StandardCharsets.UTF_8)
            val snapshot = LegacyTsvParser.parse(raw)
            store.importAll(
                messages = snapshot.messages,
                metas = snapshot.metas,
                metaFlagKey = SqliteHistoryStore.KEY_TSV_MIGRATED,
                metaFlagValue = "1",
            )
            // Сохраняем резервную копию вместо удаления — нулевой риск потери данных
            if (!legacyBackupFile.exists()) {
                legacyTsvFile.renameTo(legacyBackupFile)
            }
        }
    }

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
}
