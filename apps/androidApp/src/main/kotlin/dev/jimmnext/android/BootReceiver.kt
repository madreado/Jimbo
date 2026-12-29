package dev.jimmnext.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Мягкий автозапуск фонового сервиса после перезагрузки устройства или обновления APK —
 * срабатывает СТРОГО только если пользователь сам включил «Фоновое соединение 24/7» в настройках.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!AndroidPrefsStorage.isKeepAliveEnabled(context)) return
        val uin = AndroidPrefsStorage.savedUin(context).orEmpty()
        val label = if (uin.isNotBlank()) "Восстановление связи для $uin" else "Jimbo · фоновая служба"
        OscarForegroundService.start(context, label)
    }
}
