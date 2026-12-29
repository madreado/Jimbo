package dev.jimmnext.desktop

import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

/**
 * Лёгкий системный трей и всплывающие Windows-уведомления (0 сторонних библиотек).
 * Работает и при заблокированном код-пароле (соблюдая `hideNotificationText`).
 */
object DesktopTrayNotifier {
    private var trayIcon: TrayIcon? = null
    private var onOpenWindow: () -> Unit = {}
    private var onLock: () -> Unit = {}
    private var onToggleConnect: () -> Unit = {}
    private var onQuit: () -> Unit = {}

    fun install(
        onOpen: () -> Unit,
        onLockApp: () -> Unit,
        onToggleConnection: () -> Unit,
        onExit: () -> Unit,
    ) {
        if (trayIcon != null) return
        if (!runCatching { SystemTray.isSupported() }.getOrDefault(false)) return
        onOpenWindow = onOpen
        onLock = onLockApp
        onToggleConnect = onToggleConnection
        onQuit = onExit

        runCatching {
            val iconStream = DesktopTrayNotifier::class.java.getResourceAsStream("/jimmnext_icon.png")
            val image = iconStream?.use { ImageIO.read(it) }
                ?: Toolkit.getDefaultToolkit().createImage(ByteArray(0))
            val popup = PopupMenu().apply {
                add(MenuItem("Открыть Jimbo").apply { addActionListener { SwingUtilities.invokeLater { onOpenWindow() } } })
                add(MenuItem("Заблокировать (Ctrl+L)").apply { addActionListener { SwingUtilities.invokeLater { onLock() } } })
                add(MenuItem("Подключиться / Отключиться").apply { addActionListener { SwingUtilities.invokeLater { onToggleConnect() } } })
                addSeparator()
                add(MenuItem("Выход").apply { addActionListener { SwingUtilities.invokeLater { onQuit() } } })
            }
            val icon = TrayIcon(image, "Jimbo", popup).apply {
                isImageAutoSize = true
                addActionListener { SwingUtilities.invokeLater { onOpenWindow() } }
            }
            SystemTray.getSystemTray().add(icon)
            trayIcon = icon
        }
    }

    fun showNotification(title: String, message: String) {
        val icon = trayIcon ?: return
        val cleanTitle = title.trim().ifEmpty { "Jimbo" }.take(64)
        val cleanMsg = message.trim().ifEmpty { "Новое сообщение" }.take(180)
        SwingUtilities.invokeLater {
            runCatching {
                icon.displayMessage(cleanTitle, cleanMsg, TrayIcon.MessageType.INFO)
            }
        }
    }

    fun uninstall() {
        val icon = trayIcon ?: return
        trayIcon = null
        runCatching { SystemTray.getSystemTray().remove(icon) }
    }
}
