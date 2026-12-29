package dev.jimmnext.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.jimmnext.designsystem.JimmTheme
import dev.jimmnext.designsystem.JimboIcon1D
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalKolobokRenderer
import dev.jimmnext.designsystem.jimboBouncyClickable
import dev.jimmnext.domain.AccountId
import dev.jimmnext.domain.MediaKind
import dev.jimmnext.domain.MediaUploadPayload
import dev.jimmnext.domain.OscarProtocolAdapter
import dev.jimmnext.domain.ProtocolId
import dev.jimmnext.protocols.matrix.MatrixProtocolAdapter
import dev.jimmnext.protocols.media.JimmOnlineMediaClient
import dev.jimmnext.protocols.mesh.LanMeshProtocolAdapter
import dev.jimmnext.protocols.xmpp.XmppProtocolAdapter
import dev.jimmnext.oscar.session.OscarSession
import dev.jimmnext.oscar.transport.AuthMode
import dev.jimmnext.oscar.transport.RedactedPacketTap
import dev.jimmnext.oscar.transport.ServerProfile
import dev.jimmnext.platform.createPlatformOscarTransportFactory
import dev.jimmnext.sharedui.JimmBackDispatcher
import dev.jimmnext.sharedui.JimmNextApp
import dev.jimmnext.sharedui.LoginConnectionRequest
import dev.jimmnext.sharedui.MediaUiCallbacks
import dev.jimmnext.sharedui.MessengerStore
import dev.jimmnext.sharedui.SoundPresetUi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import org.jetbrains.skia.Image as SkiaImage
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.swing.JFileChooser

private val HH_MM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))

fun main() = application {
    val windowState = rememberWindowState(width = 1120.dp, height = 750.dp)
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val transportFactory = remember { createPlatformOscarTransportFactory() }
    val soundItems = remember { DesktopSoundEngine.library.map { SoundPresetUi(it.id, it.label, it.isRecommended) } }
    val lastAttemptedLoginRef = remember { AtomicReference<LoginConnectionRequest?>(null) }

    val store = remember {
        MessengerStore(
            scope = appScope,
            timeLabelProvider = { LocalTime.now().format(HH_MM_FMT) },
            dateLabelProvider = { LocalDate.now().format(DATE_FMT) },
            clockMs = { System.currentTimeMillis() },
            historyStore = DesktopHistoryStore,
            mediaBridge = JimmOnlineMediaClient(),
            soundLibrary = soundItems,
            soundPlayer = DesktopSoundEngine::playPresetOrFile,
            onIncomingNotification = { _, senderTitle, text ->
                DesktopTrayNotifier.showNotification(senderTitle, text)
            },
            adapterFactory = { req, onLabLine ->
                lastAttemptedLoginRef.set(req)
                when (req.protocolId) {
                    ProtocolId.XMPP -> XmppProtocolAdapter(
                        accountId = AccountId("xmpp-${req.uin}"),
                        jidInput = req.uin,
                        password = req.password,
                        host = req.host,
                        port = req.port,
                        useTls = req.useTls,
                        scope = appScope,
                        onLabLine = onLabLine,
                    )
                    ProtocolId.MATRIX -> MatrixProtocolAdapter(
                        accountId = AccountId("matrix-${req.uin}"),
                        userInput = req.uin,
                        password = req.password,
                        host = req.host,
                        port = req.port,
                        useTls = req.useTls,
                        scope = appScope,
                        onLabLine = onLabLine,
                    )
                    ProtocolId.MESH -> LanMeshProtocolAdapter(
                        accountId = AccountId("mesh-${req.uin}"),
                        displayName = req.uin,
                        directPeerHost = req.host,
                        preferredPort = req.port,
                        scope = appScope,
                        onLabLine = onLabLine,
                    )
                    else -> {
                        val tap = RedactedPacketTap { ev ->
                            val arrow = if (ev.direction.name == "OUTBOUND") "→" else "←"
                            onLabLine("$arrow FLAP ch=0x${(ev.channel.toInt() and 0xFF).toString(16)} seq=${ev.sequence} (${ev.totalBytes}B) ${ev.summary}")
                        }
                        val profile = ServerProfile(
                            name = "${req.host}:${req.port}",
                            host = req.host,
                            port = req.port,
                            useTls = req.useTls,
                            authMode = if (req.useRoastedAuth) AuthMode.FLAP_ROASTED else AuthMode.BUCP_MD5,
                        )
                        val session = OscarSession(
                            profile = profile,
                            uin = req.uin,
                            password = req.password,
                            transportFactory = transportFactory,
                            scope = appScope,
                            clockMs = { System.currentTimeMillis() },
                            tap = tap,
                        )
                        OscarProtocolAdapter(
                            accountId = AccountId("oscar-${req.uin}"),
                            session = session,
                            scope = appScope,
                        )
                    }
                }
            },
        ).also { DesktopPrefsStorage.loadInto(it) }
    }

    DisposableEffect(Unit) {
        DesktopTrayNotifier.install(
            onOpen = {
                windowState.isMinimized = false
            },
            onLockApp = { store.lockAppNow() },
            onToggleConnection = {
                val st = store.state.value
                if (st.isLoggedIn && !st.isDemoMode) {
                    if (st.isOnlineConnected || st.isConnecting || st.isReconnecting) store.disconnectManual()
                    else store.reconnectNow()
                }
            },
            onExit = ::exitApplication,
        )
        onDispose {
            DesktopTrayNotifier.uninstall()
            if (!store.state.value.isDemoMode) {
                DesktopPrefsStorage.save(store.state.value)
            }
            store.disconnect()
            appScope.cancel()
        }
    }

    val appIconBitmap = remember { loadResourceImageBitmap("/jimmnext_icon.png") }

    val backDispatcher = remember { JimmBackDispatcher() }
    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "Jimbo — OSCAR Messenger",
        icon = appIconBitmap?.let { BitmapPainter(it) },
        undecorated = true,
        onPreviewKeyEvent = { ev ->
            store.recordUserActivity()
            when {
                ev.type == KeyEventType.KeyDown && ev.key == Key.Escape -> backDispatcher.dispatchBack()
                ev.type == KeyEventType.KeyDown && ev.key == Key.L && (ev.isCtrlPressed || ev.isMetaPressed) -> {
                    store.lockAppNow()
                    true
                }
                else -> false
            }
        },
    ) {
        val state by store.state.collectAsState()
        var prevLoggedIn by remember { mutableStateOf(false) }

        // Автоматический вход по сохранённой через Windows DPAPI сессии (Passcode Lock при включении остаётся закрытым!)
        LaunchedEffect(Unit) {
            val savedReq = withContext(Dispatchers.IO) { DesktopSessionVault.load() }
            if (savedReq != null && !store.state.value.isLoggedIn && !store.state.value.isConnecting && !store.state.value.isDemoMode) {
                store.connectLive(savedReq)
            }
        }

        // Сохраняем сессию только после успешного входа; очищаем строго при явном выходе (logout / сброс код-пароля)
        LaunchedEffect(state.isLoggedIn, state.isOnlineConnected, state.isDemoMode) {
            if (!state.isDemoMode && state.isLoggedIn && state.isOnlineConnected) {
                val req = lastAttemptedLoginRef.get()
                if (req != null) {
                    appScope.launch(Dispatchers.IO) { DesktopSessionVault.save(req) }
                }
            }
            if (prevLoggedIn && !state.isLoggedIn && !state.isDemoMode) {
                lastAttemptedLoginRef.set(null)
                appScope.launch(Dispatchers.IO) { DesktopSessionVault.clear() }
            }
            prevLoggedIn = state.isLoggedIn && !state.isDemoMode
        }

        LaunchedEffect(
            state.visualStyle,
            state.darkTheme,
            state.metrics,
            state.selfProfile,
            state.soundSettings,
            state.privacySettings,
            state.customKolobokDir,
            state.selfXStatus,
            state.folders,
            state.chatSortMode,
            state.nowPlayingEnabled,
            state.passcodeSettings,
            state.isDemoMode,
        ) {
            if (!state.isDemoMode) {
                DesktopPrefsStorage.save(state)
            }
        }
        JimmTheme(style = state.visualStyle, darkTheme = state.darkTheme, metrics = state.metrics) {
            val palette = LocalJimmColors.current
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background)
                    .border(1.dp, palette.border),
            ) {
                // Единая бесшовная шапка окна в стиле Jimbo Classic
                UnifiedTitleBar(
                    appIcon = appIconBitmap,
                    isMaximized = windowState.placement == WindowPlacement.Maximized,
                    subtitle = if (state.isLoggedIn) "${state.selfUin} · ${state.selfServerLabel}" else "OSCAR TLS Client",
                    showNetToggle = state.isLoggedIn && !state.isDemoMode,
                    isOnline = state.isOnlineConnected || state.isConnecting || state.isReconnecting,
                    onToggleNet = {
                        if (state.isOnlineConnected || state.isConnecting || state.isReconnecting) store.disconnectManual()
                        else store.reconnectNow()
                    },
                    showLock = state.passcodeSettings.enabled && !state.isAppLocked && !state.isDemoMode,
                    onLock = store::lockAppNow,
                    onMinimize = { windowState.isMinimized = true },
                    onToggleMaximize = {
                        windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                            WindowPlacement.Floating
                        } else {
                            WindowPlacement.Maximized
                        }
                    },
                    onClose = ::exitApplication,
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    CompositionLocalProvider(
                        LocalKolobokRenderer provides { kind, size, animate ->
                            DesktopAnimatedKolobok(kind, size, animate, state.customKolobokDir)
                        },
                    ) {
                        JimmNextApp(
                            store = store,
                            avatarLoader = ::loadLocalImageBitmap,
                            onPickAvatarFile = { onSelected -> pickFile("Выберите аватарку (PNG/JPG)", "*.png;*.jpg;*.jpeg;*.webp", onSelected) },
                            onUploadAvatar = { path ->
                                val bytes = prepareDesktopBartAvatarBytes(path)
                                if (bytes != null) {
                                    store.uploadSelfAvatarToServer(bytes)
                                } else {
                                    store.updateSelfProfile { it.copy(avatarSyncStatus = dev.jimmnext.sharedui.AvatarSyncStatus.FAILED) }
                                }
                            },
                            onPickWavFile = { onSelected -> pickFile("Выберите звук (.wav)", "*.wav", onSelected) },
                            onPickKolobokFolder = { onSelected ->
                                val chooser = JFileChooser().apply {
                                    dialogTitle = "Выберите папку с .gif-Колобками (QIP / Jimm)"
                                    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                                }
                                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                                    DesktopKolobokEngine.clearCache()
                                    onSelected(chooser.selectedFile.absolutePath)
                                }
                            },
                            backDispatcher = backDispatcher,
                            mediaCallbacks = MediaUiCallbacks(
                                decodeImage = { bytes -> runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull() },
                                onPickPhoto = {
                                    pickFile("Выберите фото (JPG/PNG/WebP)", "*.jpg;*.jpeg;*.png;*.webp") { path ->
                                        val f = File(path)
                                        val mime = when (f.extension.lowercase()) {
                                            "png" -> "image/png"
                                            "webp" -> "image/webp"
                                            else -> "image/jpeg"
                                        }
                                        runCatching { f.readBytes() }.onSuccess { b ->
                                            store.uploadAndSendMedia(MediaUploadPayload(MediaKind.PHOTO, f.name, mime, b))
                                        }
                                    }
                                },
                                onPickAudio = {
                                    pickFile("Выберите аудио (M4A/MP3/MP4)", "*.m4a;*.aac;*.mp3;*.mp4") { path ->
                                        val f = File(path)
                                        val mime = if (f.extension.lowercase() == "mp3") "audio/mpeg" else "audio/mp4"
                                        runCatching { f.readBytes() }.onSuccess { b ->
                                            store.uploadAndSendMedia(MediaUploadPayload(MediaKind.VOICE, f.name, mime, b))
                                        }
                                    }
                                },
                                onPickVideo = {
                                    pickFile("Выберите видео (MP4/MOV ≤60с)", "*.mp4;*.mov") { path ->
                                        val f = File(path)
                                        val mime = if (f.extension.lowercase() == "mov") "video/quicktime" else "video/mp4"
                                        runCatching { f.readBytes() }.onSuccess { b ->
                                            store.uploadAndSendMedia(MediaUploadPayload(MediaKind.VIDEO_NOTE, f.name, mime, b))
                                        }
                                    }
                                },
                                onRecordVideoNote = {
                                    pickFile("Выберите видео-кружочек (MP4/MOV ≤60с)", "*.mp4;*.mov") { path ->
                                        val f = File(path)
                                        runCatching { f.readBytes() }.onSuccess { b ->
                                            store.uploadAndSendMedia(MediaUploadPayload(MediaKind.VIDEO_NOTE, f.name, "video/mp4", b))
                                        }
                                    }
                                },
                                onOpenImage = { _, _, url -> openUrlDesktop(url) },
                                onOpenVideo = { _, _, url -> openUrlDesktop(url) },
                                onOpenUrl = ::openUrlDesktop,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WindowScope.UnifiedTitleBar(
    appIcon: ImageBitmap?,
    isMaximized: Boolean,
    subtitle: String,
    showNetToggle: Boolean = false,
    isOnline: Boolean = false,
    onToggleNet: () -> Unit = {},
    showLock: Boolean = false,
    onLock: () -> Unit = {},
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(palette.background)
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Без combinedClickable внутри — WindowDraggableArea теперь перетаскивает окно свободно!
        WindowDraggableArea(modifier = Modifier.weight(1f).height(36.dp)) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (appIcon != null) {
                    Image(bitmap = appIcon, contentDescription = "Jimbo", modifier = Modifier.size(20.dp))
                } else {
                    JimboIcon1D(size = 20.dp)
                }
                Text("Jimbo", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("· $subtitle", color = palette.textSecondary, fontSize = 11.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showNetToggle) {
                Text(
                    if (isOnline) "● Откл." else "○ Подкл.",
                    color = if (isOnline) palette.accent else palette.statusAway,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.surface)
                        .border(0.6.dp, palette.border, RoundedCornerShape(7.dp))
                        .jimboBouncyClickable(pressedScale = 0.9f, onClick = onToggleNet)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (showLock) {
                TitleBarButton("🔒", isDanger = false, onClick = onLock)
            }
            TitleBarButton("─", isDanger = false, onClick = onMinimize)
            TitleBarButton(if (isMaximized) "❐" else "□", isDanger = false, onClick = onToggleMaximize)
            TitleBarButton("✕", isDanger = true, onClick = onClose)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TitleBarButton(
    symbol: String,
    isDanger: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalJimmColors.current
    var hovered by remember { mutableStateOf(false) }
    val bg = when {
        hovered && isDanger -> Color(0xFFDC2626)
        hovered -> palette.surfaceVariant
        else -> Color.Transparent
    }
    val fg = if (hovered && isDanger) Color.White else palette.textSecondary
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .jimboBouncyClickable(pressedScale = 0.88f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    }
}

private fun pickFile(title: String, pattern: String, onSelected: (String) -> Unit) {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    dialog.file = pattern
    dialog.isVisible = true
    val dir = dialog.directory
    val file = dialog.file
    if (dir != null && file != null) {
        onSelected(File(dir, file).absolutePath)
    }
}

private fun openUrlDesktop(url: String) {
    runCatching {
        if (java.awt.Desktop.isDesktopSupported()) {
            java.awt.Desktop.getDesktop().browse(java.net.URI(url))
        }
    }
}

private fun loadLocalImageBitmap(path: String): ImageBitmap? = runCatching {
    val bytes = File(path).readBytes()
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

private fun loadResourceImageBitmap(resourcePath: String): ImageBitmap? = runCatching {
    val bytes = DesktopSoundEngine::class.java.getResourceAsStream(resourcePath)?.use { it.readBytes() } ?: return null
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

/** Центр-кроп и сжатие фото до 64×64 JPEG (≤ 7168 Б) — лимит BART 0x0001 на icq.jimm.online. */
private fun prepareDesktopBartAvatarBytes(path: String): ByteArray? = runCatching {
    val raw = javax.imageio.ImageIO.read(File(path)) ?: return@runCatching null
    val side = minOf(raw.width, raw.height).coerceAtLeast(1)
    val x = (raw.width - side) / 2
    val y = (raw.height - side) / 2
    val square = java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_RGB)
    val g = square.createGraphics()
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
    g.color = java.awt.Color.WHITE
    g.fillRect(0, 0, 64, 64)
    g.drawImage(raw, 0, 0, 64, 64, x, y, x + side, y + side, null)
    g.dispose()
    val writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpeg").next()
    try {
        for (q in floatArrayOf(0.85f, 0.70f, 0.55f, 0.40f, 0.25f)) {
            val baos = java.io.ByteArrayOutputStream()
            javax.imageio.ImageIO.createImageOutputStream(baos).use { ios ->
                writer.output = ios
                val param = writer.defaultWriteParam.apply {
                    compressionMode = javax.imageio.ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = q
                }
                writer.write(null, javax.imageio.IIOImage(square, null, null), param)
            }
            if (baos.size() <= 7_168) return@runCatching baos.toByteArray()
        }
        null
    } finally {
        writer.dispose()
    }
}.getOrNull()
