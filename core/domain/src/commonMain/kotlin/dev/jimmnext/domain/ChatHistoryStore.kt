package dev.jimmnext.domain

/**
 * Протокольно-нейтральная запись сообщения для локальной БД (ADR-003, ADR-005).
 * Секреты (пароли, auth cookies) сюда НИКОГДА не записываются.
 */
data class StoredMessageRecord(
    val accountId: String,
    val chatId: String,
    val uid: String,
    val protocolMsgId: String,
    val outgoing: Boolean,
    val text: String,
    val protocolId: String,
    val timeLabel: String,
    val dateLabel: String,
    val timestampMs: Long,
    val ackLevel: Int,
    val tags: List<String> = emptyList(),
    val replyToUid: String? = null,
    val replyToAuthor: String? = null,
    val replyToPreview: String? = null,
)

/**
 * Метаданные диалога (черновик, архив, пин, мьют, последняя активность).
 */
data class StoredChatMeta(
    val accountId: String,
    val chatId: String,
    val displayName: String = "",
    val draft: String = "",
    val isArchived: Boolean = false,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val lastActivityMs: Long = 0L,
    val lastReadTimestampMs: Long = 0L,
)

/**
 * Единый интерфейс локального хранилища истории и метаданных (изолирует UI и domain
 * от конкретного движка; основная реализация — `:core:data` `SqliteHistoryStore`
 * поверх `BundledSQLiteDriver` + `WAL` + `FTS5 trigram` для Android, Desktop и iOS).
 */
interface ChatHistoryStore {
    fun loadAccountMessages(accountId: String, limitPerChat: Int = 200): Map<String, List<StoredMessageRecord>>
    fun loadAccountChatMeta(accountId: String): Map<String, StoredChatMeta>
    fun upsertMessage(record: StoredMessageRecord)
    fun updateMessageAck(accountId: String, chatId: String, uidOrCookie: String, newCookie: String, ackLevel: Int)
    fun updateMessageTags(accountId: String, chatId: String, uid: String, tags: List<String>)
    fun deleteMessages(accountId: String, chatId: String, uids: Set<String>)
    fun upsertChatMeta(meta: StoredChatMeta)
    fun searchMessages(accountId: String, query: String, limit: Int = 40): List<StoredMessageRecord>
}

object NoOpChatHistoryStore : ChatHistoryStore {
    override fun loadAccountMessages(accountId: String, limitPerChat: Int): Map<String, List<StoredMessageRecord>> = emptyMap()
    override fun loadAccountChatMeta(accountId: String): Map<String, StoredChatMeta> = emptyMap()
    override fun upsertMessage(record: StoredMessageRecord) {}
    override fun updateMessageAck(accountId: String, chatId: String, uidOrCookie: String, newCookie: String, ackLevel: Int) {}
    override fun updateMessageTags(accountId: String, chatId: String, uid: String, tags: List<String>) {}
    override fun deleteMessages(accountId: String, chatId: String, uids: Set<String>) {}
    override fun upsertChatMeta(meta: StoredChatMeta) {}
    override fun searchMessages(accountId: String, query: String, limit: Int): List<StoredMessageRecord> = emptyList()
}
