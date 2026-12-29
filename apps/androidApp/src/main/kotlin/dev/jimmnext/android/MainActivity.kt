package dev.jimmnext.android

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import dev.jimmnext.designsystem.JimmPalettes
import dev.jimmnext.designsystem.LocalKolobokRenderer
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
import dev.jimmnext.sharedui.MediaUiCallbacks
import dev.jimmnext.sharedui.MessengerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HH_MM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))

/**
 * Хранит живой MessengerStore на уровне Application, чтобы поворот экрана и сворачивание не рвали TLS-сессию.
 */
class JimmNextApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile
    var isAppInForeground: Boolean = false
    lateinit var store: MessengerStore
        private set

    override fun onCreate() {
        super.onCreate()
        AndroidSoundEngine.init(this)
        val transportFactory = createPlatformOscarTransportFactory()
        val historyDb = AndroidHistoryDb(this)
        store = MessengerStore(
            scope = appScope,
            timeLabelProvider = { LocalTime.now().format(HH_MM_FMT) },
            dateLabelProvider = { LocalDate.now().format(DATE_FMT) },
            clockMs = { System.currentTimeMillis() },
            historyStore = historyDb,
            mediaBridge = JimmOnlineMediaClient(),
            soundLibrary = AndroidSoundEngine.uiList(),
            soundPlayer = { presetId, customPath, vol -> AndroidSoundEngine.play(this, presetId, customPath, vol) },
            onIncomingNotification = { senderId, senderTitle, text ->
                if (!isAppInForeground || store.state.value.activeContactId != senderId) {
                    OscarForegroundService.showIncomingMessage(this, senderId, senderTitle, text)
                }
            },
            adapterFactory = { req, onLabLine ->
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
        )
        AndroidPrefsStorage.loadInto(this, store)
    }
}

class MainActivity : ComponentActivity() {
    private var musicGrantedState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        val app = application as JimmNextApplication
        val store = app.store
        musicGrantedState.value = NowPlayingListenerService.isGranted(this)

        setContent {
            val state by store.state.collectAsState()
            val isMusicGranted by musicGrantedState
            val backDispatcher = remember { JimmBackDispatcher() }
            var pendingAvatarCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
            var pendingWavCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }

            // Синхронизируем цвет иконок статус-бара и навигации с темой Jimbo
            DisposableEffect(state.darkTheme) {
                if (state.darkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    )
                }
                onDispose {}
            }

            // Нативный системный BackHandler (поддерживает свайп-назад и кнопку Back на Android 8–16)
            BackHandler(enabled = backDispatcher.canGoBack) {
                backDispatcher.dispatchBack()
            }

            val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            // Постоянное уведомление ForegroundService теперь включается ТОЛЬКО по желанию пользователя
            LaunchedEffect(
                state.isLoggedIn,
                state.isDemoMode,
                state.selfUin,
                state.selfServerLabel,
                state.soundSettings.keepAliveNotification,
            ) {
                if (state.isLoggedIn && !state.isDemoMode && state.soundSettings.keepAliveNotification) {
                    OscarForegroundService.start(this@MainActivity, "${state.selfUin} · ${state.selfServerLabel}")
                } else {
                    OscarForegroundService.stop(this@MainActivity)
                }
            }

            LaunchedEffect(state.activeContactId) {
                state.activeContactId?.let { OscarForegroundService.cancelIncomingForContact(this@MainActivity, it) }
            }

            // Автосохранение настроек, профиля, аватарки, звуков, папок, сортировки и бан-листа
            LaunchedEffect(
                state.visualStyle, state.darkTheme, state.metrics, state.selfProfile,
                state.soundSettings, state.privacySettings, state.selfXStatus, state.folders,
                state.chatSortMode, state.nowPlayingEnabled, state.passcodeSettings, state.isDemoMode,
            ) {
                if (!state.isDemoMode) {
                    AndroidPrefsStorage.save(this@MainActivity, state)
                }
                if (state.nowPlayingEnabled && isMusicGranted) {
                    NowPlayingListenerService.refreshActiveTrack(this@MainActivity)
                }
            }

            val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    val savedPath = copyUriToInternalFile(uri, "avatar_${System.currentTimeMillis()}.img")
                    if (savedPath != null) pendingAvatarCallback?.invoke(savedPath)
                }
                pendingAvatarCallback = null
            }

            val wavPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri != null) {
                    val savedPath = copyUriToInternalFile(uri, "custom_sound_${System.currentTimeMillis()}.wav")
                    if (savedPath != null) pendingWavCallback?.invoke(savedPath)
                }
                pendingWavCallback = null
            }

            val voiceRecorder = remember { AndroidVoiceRecorder(this@MainActivity) }
            val voicePlayer = remember { AndroidVoicePlayer(this@MainActivity) }
            var voiceRecordingActive by remember { mutableStateOf(false) }
            var voiceElapsedSec by remember { mutableStateOf(0) }
            var voiceAmp by remember { mutableStateOf(0) }
            var playingVoiceId by remember { mutableStateOf<String?>(null) }
            var playingVoiceProgress by remember { mutableStateOf(0f) }
            var playingVoicePosSec by remember { mutableStateOf(0) }
            var playingVoiceDurSec by remember { mutableStateOf(0) }
            var viewerItem by remember { mutableStateOf<InAppMediaItem?>(null) }

            DisposableEffect(Unit) {
                onDispose {
                    voiceRecorder.stopAndDiscard()
                    voicePlayer.stop()
                }
            }

            LaunchedEffect(playingVoiceId) {
                val activeId = playingVoiceId
                if (activeId != null) {
                    while (playingVoiceId == activeId) {
                        val dur = voicePlayer.durationMs()
                        val pos = voicePlayer.positionMs()
                        playingVoiceDurSec = (dur / 1000).coerceAtLeast(0)
                        playingVoicePosSec = (pos / 1000).coerceAtLeast(0)
                        playingVoiceProgress = if (dur > 0) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                        kotlinx.coroutines.delay(100L)
                    }
                } else {
                    playingVoiceProgress = 0f
                    playingVoicePosSec = 0
                    playingVoiceDurSec = 0
                }
            }

            LaunchedEffect(voiceRecordingActive) {
                if (voiceRecordingActive) {
                    val startMs = System.currentTimeMillis()
                    while (voiceRecordingActive) {
                        voiceAmp = voiceRecorder.pollAmplitude()
                        voiceElapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
                        kotlinx.coroutines.delay(150L)
                    }
                } else {
                    voiceElapsedSec = 0
                    voiceAmp = 0
                }
            }

            fun uploadUri(uri: android.net.Uri?, kind: MediaKind) {
                if (uri == null) return
                store.applyInitialSnapshot { it.copy(mediaUploadingLabel = "Чтение «${kind.labelRu}»…") }
                app.appScope.launch(Dispatchers.IO) {
                    AndroidMediaIo.readPayload(this@MainActivity, uri, kind)
                        .onSuccess { store.uploadAndSendMedia(it) }
                        .onFailure { err ->
                            store.applyInitialSnapshot {
                                it.copy(
                                    mediaUploadingLabel = null,
                                    lastNotice = err.message ?: "Не удалось прочитать файл",
                                )
                            }
                        }
                }
            }

            val photoSendPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                uploadUri(uri, MediaKind.PHOTO)
            }
            val audioSendPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                uploadUri(uri, MediaKind.VOICE)
            }
            val videoSendPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                uploadUri(uri, MediaKind.VIDEO_NOTE)
            }
            val recordVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
                uploadUri(res.data?.data, MediaKind.VIDEO_NOTE)
            }
            val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted && voiceRecorder.start()) {
                    voiceRecordingActive = true
                } else if (!granted) {
                    store.applyInitialSnapshot { it.copy(lastNotice = "Нет разрешения на микрофон для записи голосового") }
                }
            }

            val mediaCallbacks = MediaUiCallbacks(
                decodeImage = AndroidMediaIo::decodeImageBitmap,
                onPickPhoto = { photoSendPicker.launch("image/*") },
                onPickAudio = { audioSendPicker.launch("audio/*") },
                onPickVideo = { videoSendPicker.launch("video/*") },
                onRecordVideoNote = {
                    val camIntent = android.content.Intent(android.provider.MediaStore.ACTION_VIDEO_CAPTURE).apply {
                        putExtra(android.provider.MediaStore.EXTRA_DURATION_LIMIT, 60)
                        putExtra(android.provider.MediaStore.EXTRA_VIDEO_QUALITY, 0)
                    }
                    runCatching { recordVideoLauncher.launch(camIntent) }
                        .onFailure { videoSendPicker.launch("video/*") }
                },
                onStartVoiceRecord = {
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        if (voiceRecorder.start()) voiceRecordingActive = true
                        else store.applyInitialSnapshot { it.copy(lastNotice = "Не удалось запустить запись с микрофона") }
                    } else {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onStopVoiceRecord = { send ->
                    voiceRecordingActive = false
                    if (send) {
                        val rec = voiceRecorder.stopAndBuild()
                        if (rec != null) {
                            store.uploadAndSendMedia(
                                MediaUploadPayload(
                                    kind = MediaKind.VOICE,
                                    fileName = rec.fileName,
                                    contentType = "audio/mp4",
                                    bytes = rec.bytes,
                                    waveform = rec.waveform,
                                ),
                                durationSec = rec.durationSec,
                            )
                        }
                    } else {
                        voiceRecorder.stopAndDiscard()
                    }
                },
                voiceRecordingActive = voiceRecordingActive,
                voiceRecordingElapsedSec = voiceElapsedSec,
                voiceRecordingAmp = voiceAmp,
                onPlayVoice = { mediaId, bytes ->
                    playingVoiceId = mediaId
                    playingVoiceProgress = 0f
                    playingVoicePosSec = 0
                    voicePlayer.play(mediaId, bytes) {
                        if (playingVoiceId == mediaId) playingVoiceId = null
                    }
                },
                onStopVoicePlayback = {
                    voicePlayer.stop()
                    playingVoiceId = null
                },
                onSeekVoice = { mediaId, fraction ->
                    voicePlayer.seekTo(mediaId, fraction)
                    val dur = voicePlayer.durationMs()
                    playingVoiceProgress = fraction.coerceIn(0f, 1f)
                    if (dur > 0) {
                        playingVoicePosSec = ((dur * fraction) / 1000f).toInt().coerceAtLeast(0)
                    }
                },
                playingVoiceMediaId = playingVoiceId,
                playingVoiceProgress = playingVoiceProgress,
                playingVoicePositionSec = playingVoicePosSec,
                playingVoiceDurationSec = playingVoiceDurSec,
                onOpenImage = { id, bytes, url ->
                    viewerItem = InAppMediaItem(id, MediaKind.PHOTO, bytes, url)
                },
                onOpenVideo = { id, bytes, url ->
                    voicePlayer.stop()
                    playingVoiceId = null
                    viewerItem = InAppMediaItem(id, MediaKind.VIDEO_NOTE, bytes, url)
                },
                onOpenUrl = { url -> AndroidMediaIo.openUrl(this@MainActivity, url) },
            )

            val bgColor = JimmPalettes.resolve(state.visualStyle, state.darkTheme).background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .safeDrawingPadding(),
            ) {
                CompositionLocalProvider(
                    LocalKolobokRenderer provides { kind, size, animate ->
                        AndroidAnimatedKolobok(kind, size, animate)
                    },
                ) {
                    JimmNextApp(
                        store = store,
                        avatarLoader = { path -> loadAndroidAvatarBitmap(this@MainActivity, path) },
                        onPickAvatarFile = { cb -> pendingAvatarCallback = cb; imagePicker.launch("image/*") },
                        onUploadAvatar = { path ->
                            val bytes = prepareBartAvatarBytes(path)
                            if (bytes != null) {
                                store.uploadSelfAvatarToServer(bytes)
                            } else {
                                store.updateSelfProfile { it.copy(avatarSyncStatus = dev.jimmnext.sharedui.AvatarSyncStatus.FAILED) }
                            }
                        },
                        onPickWavFile = { cb -> pendingWavCallback = cb; wavPicker.launch("audio/*") },
                        onRequestNowPlayingAccess = { NowPlayingListenerService.openAccessSettings(this@MainActivity) },
                        isNowPlayingGranted = isMusicGranted,
                        backDispatcher = backDispatcher,
                        mediaCallbacks = mediaCallbacks,
                    )
                }
                viewerItem?.let { item ->
                    AndroidInAppMediaViewer(
                        item = item,
                        onOpenExternal = {
                            AndroidMediaIo.openMediaExternal(this@MainActivity, item.mediaId, item.bytes, item.fallbackUrl, item.kind)
                        },
                        onDismiss = { viewerItem = null },
                    )
                }
            }
        }
        handleOpenContactIntent(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleOpenContactIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        val app = application as JimmNextApplication
        app.isAppInForeground = true
        app.store.checkAutoLockIfNeeded()
        val granted = NowPlayingListenerService.isGranted(this)
        musicGrantedState.value = granted
        if (granted) NowPlayingListenerService.refreshActiveTrack(this)
    }

    override fun onPause() {
        (application as JimmNextApplication).isAppInForeground = false
        super.onPause()
    }

    private fun handleOpenContactIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val app = application as JimmNextApplication
        if (intent.action == android.content.Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                app.store.queueSharedText(shared)
            }
            return
        }
        val cid = intent.getStringExtra(OscarForegroundService.EXTRA_CONTACT_ID) ?: return
        app.store.selectContact(cid)
        OscarForegroundService.cancelIncomingForContact(this, cid)
    }

    /** Сжимает фото в центр-кроп 64×64 JPEG (≤ 7168 Б) — стандартный лимит BART 0x0001. */
    private fun prepareBartAvatarBytes(path: String): ByteArray? = runCatching {
        val raw = android.graphics.BitmapFactory.decodeFile(path) ?: return@runCatching null
        val side = minOf(raw.width, raw.height).coerceAtLeast(1)
        val x = (raw.width - side) / 2
        val y = (raw.height - side) / 2
        val cropped = android.graphics.Bitmap.createBitmap(raw, x, y, side, side)
        val scaled = android.graphics.Bitmap.createScaledBitmap(cropped, 64, 64, true)
        val out = java.io.ByteArrayOutputStream()
        for (q in intArrayOf(85, 70, 55, 40, 25, 15)) {
            out.reset()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, out)
            if (out.size() <= 7_168) return@runCatching out.toByteArray()
        }
        out.toByteArray().takeIf { it.size <= 7_168 }
    }.getOrNull()

    private fun copyUriToInternalFile(uri: android.net.Uri, fileName: String): String? = runCatching {
        val target = File(filesDir, fileName)
        contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        target.absolutePath
    }.getOrNull()
}
