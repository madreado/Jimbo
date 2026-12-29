package dev.jimmnext.android

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Строго opt-in сервис для фишки «Сейчас играет» в X-статусе (как в Neo IM и старой ICQ).
 * Не читает тексты уведомлений — опрашивает ТОЛЬКО метаданные активного MediaSession.
 */
class NowPlayingListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshActiveTrack(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActiveTrack(this)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshActiveTrack(this)
    }

    companion object {
        fun isGranted(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            val component = ComponentName(context, NowPlayingListenerService::class.java).flattenToString()
            return enabled.contains(component)
        }

        fun openAccessSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun refreshActiveTrack(context: Context) {
            val app = context.applicationContext as? JimmNextApplication ?: return
            if (!app.store.state.value.nowPlayingEnabled || !isGranted(context)) return
            val label = runCatching {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return@runCatching null
                val cn = ComponentName(context, NowPlayingListenerService::class.java)
                val controllers: List<MediaController> = msm.getActiveSessions(cn)
                val active = controllers.firstOrNull {
                    it.playbackState?.state == PlaybackState.STATE_PLAYING
                } ?: return@runCatching null
                val meta = active.metadata ?: return@runCatching null
                val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
                val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim().orEmpty()
                when {
                    artist.isNotEmpty() && title.isNotEmpty() -> "$artist — $title"
                    title.isNotEmpty() -> title
                    else -> null
                }
            }.getOrNull()
            app.store.updateNowPlayingTrack(label)
        }
    }
}
