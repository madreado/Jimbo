package dev.jimmnext.data

/**
 * Кроссплатформенный рекурсивный lock для сериализации доступа к [androidx.sqlite.SQLiteConnection]
 * без импорта java.* в commonMain (AGENTS.md §4.1).
 */
internal expect class SyncLock() {
    fun lock()
    fun unlock()
}

internal inline fun <T> SyncLock.withLock(block: () -> T): T {
    lock()
    try {
        return block()
    } finally {
        unlock()
    }
}

/**
 * Однопоточная последовательная очередь фоновой записи (чтобы UI-поток не блокировался на I/O).
 */
internal expect class SerialBackgroundExecutor(name: String) {
    fun execute(task: () -> Unit)
    fun flush()
    fun shutdown()
}
