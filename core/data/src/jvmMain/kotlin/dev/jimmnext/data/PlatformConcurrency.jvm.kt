package dev.jimmnext.data

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

internal actual class SyncLock actual constructor() {
    private val delegate = ReentrantLock()
    actual fun lock() = delegate.lock()
    actual fun unlock() = delegate.unlock()
}

internal actual class SerialBackgroundExecutor actual constructor(name: String) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, name).apply { isDaemon = true }
    }

    actual fun execute(task: () -> Unit) {
        if (!executor.isShutdown) {
            executor.execute(task)
        }
    }

    actual fun flush() {
        if (executor.isShutdown) return
        val latch = CountDownLatch(1)
        try {
            executor.execute { latch.countDown() }
            latch.await(15, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Throwable) {
            // Игнорируем, если пул уже останавливается
        }
    }

    actual fun shutdown() {
        flush()
        executor.shutdown()
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}
