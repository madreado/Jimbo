package dev.jimmnext.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput

/**
 * Обработчик действий прямо из шторки уведомлений Android:
 * - быстрый ответ (`RemoteInput`)
 * - пометить диалог как прочитанный
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val contactId = intent.getStringExtra(OscarForegroundService.EXTRA_CONTACT_ID) ?: return
        val app = context.applicationContext as? JimmNextApplication ?: return
        when (intent.action) {
            ACTION_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_REPLY_TEXT)
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (replyText.isNotEmpty()) {
                    app.store.sendMessageTo(contactId, replyText)
                }
                app.store.markContactRead(contactId)
                OscarForegroundService.cancelIncomingForContact(context, contactId)
            }
            ACTION_MARK_READ -> {
                app.store.markContactRead(contactId)
                OscarForegroundService.cancelIncomingForContact(context, contactId)
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "dev.jimmnext.android.ACTION_REPLY"
        const val ACTION_MARK_READ = "dev.jimmnext.android.ACTION_MARK_READ"
        const val KEY_REPLY_TEXT = "key_reply_text"
    }
}
