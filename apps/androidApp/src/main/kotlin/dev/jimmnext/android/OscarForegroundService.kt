package dev.jimmnext.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat

/**
 * Опциональный фоновый сервис remoteMessaging (включается пользователем в Настройках → Звук и уведомления)
 * + помощник реальных уведомлений о входящих сообщениях.
 */
class OscarForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val statusText = intent?.getStringExtra(EXTRA_STATUS) ?: "Подключено к icq.jimm.online (TLS)"
        ensureConnectionChannel(this)
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_jimm)
            .setContentTitle("Jimbo · В сети")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "jimmnext_oscar_fg"
        private const val MSG_CHANNEL_ID = "jimmnext_messages"
        private const val NOTIF_ID = 1001
        private const val EXTRA_STATUS = "status_text"
        const val EXTRA_CONTACT_ID = "open_contact_id"

        private fun ensureConnectionChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Фоновое соединение", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Постоянное уведомление для удержания сокета OSCAR 24/7"
                        setShowBadge(false)
                    }
                )
            }
        }

        private fun ensureMessageChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(MSG_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(MSG_CHANNEL_ID, "Сообщения", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Уведомления о новых сообщениях"
                        setShowBadge(true)
                    }
                )
            }
        }

        fun showIncomingMessage(context: Context, contactId: String, senderTitle: String, text: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            ensureMessageChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val notifId = 2000 + (contactId.hashCode() and 0x7FFF)
            val openIntent = PendingIntent.getActivity(
                context,
                notifId,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(EXTRA_CONTACT_ID, contactId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            // Быстрый ответ прямо из шторки уведомлений (RemoteInput требует MUTABLE на Android 12+)
            val replyFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val replyPendingIntent = PendingIntent.getBroadcast(
                context,
                notifId + 10000,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(NotificationActionReceiver.ACTION_REPLY)
                    .putExtra(EXTRA_CONTACT_ID, contactId),
                replyFlags,
            )
            val remoteInput = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY_TEXT)
                .setLabel("Ответить…")
                .build()
            val replyAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_send,
                "Ответить",
                replyPendingIntent,
            ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()

            val readPendingIntent = PendingIntent.getBroadcast(
                context,
                notifId + 20000,
                Intent(context, NotificationActionReceiver::class.java)
                    .setAction(NotificationActionReceiver.ACTION_MARK_READ)
                    .putExtra(EXTRA_CONTACT_ID, contactId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val readAction = NotificationCompat.Action.Builder(
                android.R.drawable.ic_menu_view,
                "Прочитано",
                readPendingIntent,
            ).build()

            val sender = Person.Builder().setName(senderTitle).build()
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName("Вы").build())
                .addMessage(text, System.currentTimeMillis(), sender)

            val notification = NotificationCompat.Builder(context, MSG_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_jimm)
                .setContentTitle(senderTitle)
                .setContentText(text)
                .setStyle(style)
                .setAutoCancel(true)
                .setGroup("jimmnext_chats")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openIntent)
                .addAction(replyAction)
                .addAction(readAction)
                .build()
            nm.notify(notifId, notification)
        }

        fun cancelIncomingForContact(context: Context, contactId: String) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.cancel(2000 + (contactId.hashCode() and 0x7FFF))
        }

        fun start(context: Context, statusText: String) {
            val intent = Intent(context, OscarForegroundService::class.java).putExtra(EXTRA_STATUS, statusText)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, OscarForegroundService::class.java)) }
        }
    }
}
