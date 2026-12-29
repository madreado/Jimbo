package dev.jimmnext.data

import platform.Foundation.NSRecursiveLock

internal actual class SyncLock actual constructor() {
    private val delegate = NSRecursiveLock()
    actual fun lock() {
        delegate.lock()
    }
    actual fun unlock() {
        delegate.unlock()
    }
}

/**
 * На iOS до подключения выделенного GCD/Actor-пула операции выполняются последовательно
 * под [SyncLock] (безопасно и без утечек потоков).
 */
internal actual class SerialBackgroundExecutor actual constructor(name: String) {
    actual fun execute(task: () -> Unit) {
        task()
    }

    actual fun flush() {}

    actual fun shutdown() {}
}
