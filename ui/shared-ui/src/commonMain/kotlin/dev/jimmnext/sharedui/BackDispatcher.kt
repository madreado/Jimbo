package dev.jimmnext.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Мультиплатформенный стек обработки жеста/кнопки «Назад» (Android BackHandler, Desktop Esc, iOS pop).
 * Позволяет сначала закрывать модалки/подменю/поиск/смайлы, затем выходить из чата в список,
 * и лишь с корневого списка передавать управление системе.
 */
class JimmBackDispatcher {
    private val handlers = mutableListOf<() -> Boolean>()
    private var count by mutableIntStateOf(0)

    val canGoBack: Boolean
        get() = count > 0

    fun register(handler: () -> Boolean): () -> Unit {
        handlers += handler
        count = handlers.size
        return {
            if (handlers.remove(handler)) {
                count = handlers.size
            }
        }
    }

    fun dispatchBack(): Boolean {
        for (i in handlers.lastIndex downTo 0) {
            if (handlers[i].invoke()) return true
        }
        return false
    }
}

val LocalBackDispatcher = staticCompositionLocalOf<JimmBackDispatcher?> { null }

@Composable
fun JimmBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
) {
    val dispatcher = LocalBackDispatcher.current ?: return
    val currentOnBack by rememberUpdatedState(onBack)
    DisposableEffect(dispatcher, enabled) {
        if (!enabled) {
            onDispose {}
        } else {
            val unregister = dispatcher.register {
                currentOnBack()
                true
            }
            onDispose { unregister() }
        }
    }
}
