package dev.jimmnext.sharedui

import androidx.compose.runtime.Immutable
import dev.jimmnext.designsystem.JimmDensityMode
import dev.jimmnext.designsystem.JimmMetrics
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.designsystem.ProtocolBadgeStyle
import dev.jimmnext.domain.AdapterConnectionState
import dev.jimmnext.domain.ChatHistoryStore
import dev.jimmnext.domain.ClientMessageId
import dev.jimmnext.domain.MediaKind
import dev.jimmnext.domain.MediaMeta
import dev.jimmnext.domain.MediaRef
import dev.jimmnext.domain.MediaServiceBridge
import dev.jimmnext.domain.MediaUploadPayload
import dev.jimmnext.domain.NoOpChatHistoryStore
import dev.jimmnext.domain.OutboundMessage
import dev.jimmnext.domain.PasscodeHasher
import dev.jimmnext.domain.PeerId
import dev.jimmnext.domain.ProtocolAdapter
import dev.jimmnext.domain.ProtocolCapabilities
import dev.jimmnext.domain.ProtocolId
import dev.jimmnext.domain.StoredChatMeta
import dev.jimmnext.domain.StoredMessageRecord
import dev.jimmnext.domain.TransportEvent
import dev.jimmnext.domain.isJimmOnlineHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val APP_DISPLAY_NAME = "Jimbo"
const val APP_VERSION_NAME = "1.7.1"
const val APP_VERSION_CODE = 15

/**
 * Конфигурация подключения с экрана входа (передаётся фабрике адаптера из apps:desktopApp / apps:androidApp).
 */
@Immutable
data class LoginConnectionRequest(
    val uin: String,
    val password: String,
    val host: String = "icq.jimm.online",
    val port: Int = 5193,
    val useTls: Boolean = true,
    val useRoastedAuth: Boolean = false,
    val protocolId: ProtocolId = ProtocolId.OSCAR,
)

enum class SoundEffect {
    INCOMING_UH_OH,
    OUTGOING_SEND,
    BUDDY_ONLINE,
}

@Immutable
data class SoundPresetUi(
    val id: String,
    val label: String,
    val isRecommended: Boolean = false,
)

@Immutable
data class SoundSettingsUi(
    val enabled: Boolean = true,
    val classicUhOh: Boolean = true,
    val playOnSend: Boolean = true,
    val playOnOnline: Boolean = true,
    val volumePercent: Int = 80,
    val dndSilent: Boolean = false,
    val incomingSoundId: String = "mat_simple_1",
    val outgoingSoundId: String = "mat_nav_min",
    val onlineSoundId: String = "mat_hero_1",
    val incomingCustomWav: String? = null,
    val outgoingCustomWav: String? = null,
    val onlineCustomWav: String? = null,
    val incomingNotifications: Boolean = true,
    val keepAliveNotification: Boolean = false,
)

/**
 * Честный статус синхронизации аватара с сервером (задел под BART 0x0010 / Meta 0x0015).
 */
enum class AvatarSyncStatus {
    NONE,
    LOCAL_ONLY,
    UPLOADING,
    SYNCED,
    FAILED,
}

@Immutable
data class BannedEntryUi(
    val address: String,
    val displayName: String,
    val reason: String = "Заблокирован вручную",
)

@Immutable
data class PasscodeSettingsUi(
    val enabled: Boolean = false,
    val saltHash: String? = null, // saltHex:iterations:hashHex — открытый пароль НЕ хранится
    val autoLockMinutes: Int = 5, // 0 = выкл, иначе минуты бездействия
    val hideNotificationText: Boolean = true,
)

@Immutable
data class PrivacySettingsUi(
    val banned: List<BannedEntryUi> = emptyList(),
    val hideBannedCompletely: Boolean = true,
    val antiSpamEnabled: Boolean = false,
    val antiSpamQuestion: String = "Сколько будет два плюс два?",
    val antiSpamAnswer: String = "4",
)

enum class ChatSortMode(val label: String) {
    ACTIVITY("По активности"),
    ALPHA("По имени"),
    STATUS("По статусу"),
}

@Immutable
data class GlobalSearchHitUi(
    val chatId: String,
    val chatTitle: String,
    val messageUid: String,
    val text: String,
    val timeLabel: String,
    val outgoing: Boolean,
)

enum class LocalMediaUploadStatus { UPLOADING, FAILED }

@Immutable
data class LocalMediaUi(
    val kind: MediaKind,
    val fileName: String,
    val sizeBytes: Int,
    val previewBytes: ByteArray? = null,
    val waveform: List<Int> = emptyList(),
    val durationSec: Int = 0,
    val status: LocalMediaUploadStatus = LocalMediaUploadStatus.UPLOADING,
    val errorText: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LocalMediaUi) return false
        return kind == other.kind &&
            fileName == other.fileName &&
            sizeBytes == other.sizeBytes &&
            waveform == other.waveform &&
            durationSec == other.durationSec &&
            status == other.status &&
            errorText == other.errorText &&
            (previewBytes?.contentEquals(other.previewBytes) ?: (other.previewBytes == null))
    }

    override fun hashCode(): Int {
        var r = kind.hashCode()
        r = 31 * r + fileName.hashCode()
        r = 31 * r + sizeBytes
        r = 31 * r + (previewBytes?.contentHashCode() ?: 0)
        r = 31 * r + waveform.hashCode()
        r = 31 * r + durationSec
        r = 31 * r + status.hashCode()
        r = 31 * r + (errorText?.hashCode() ?: 0)
        return r
    }
}

@Immutable
data class MessageUi(
    /** Гарантированно уникальный ключ для LazyColumn (боты icq.jimm.online шлют cookie = 0000000000000000). */
    val uid: String,
    /** Протокольный cookie/ID для матчинга SERVER_ACK. */
    val protocolMsgId: String,
    val outgoing: Boolean,
    val text: String,
    val protocolId: ProtocolId,
    val timeLabel: String,
    val dateLabel: String = "Сегодня",
    val timestampMs: Long = 0L,
    val ackLevel: Int = 0, // 0 = pending, 1 = server ack, 2 = delivered, -1 = failed
    val tags: List<String> = emptyList(),
    val reactions: List<String> = emptyList(),
    val revisionNote: String? = null,
    val replyToUid: String? = null,
    val replyToAuthor: String? = null,
    val replyToPreview: String? = null,
    val localMedia: LocalMediaUi? = null,
)

@Immutable
data class ContactUi(
    val id: String,
    val peerId: PeerId,
    val displayName: String,
    val groupId: String,
    val statusCode: String = "OFFLINE",
    val xStatus: String = "",
    val clientLabel: String = "OSCAR",
    val capabilitiesSummary: String? = null,
    val routes: List<PeerId> = listOf(peerId),
    val activeRouteIndex: Int = 0,
    val unreadCount: Int = 0,
    val isTyping: Boolean = false,
    val isMuted: Boolean = false,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val lastActivityMs: Long = 0L,
    val firstUnreadUid: String? = null,
)

@Immutable
data class FolderUi(
    val id: String,
    val title: String,
    val isCustom: Boolean = false,
)

@Immutable
data class SavedAccountUi(
    val id: String,
    val protocolId: ProtocolId = ProtocolId.OSCAR,
    val uin: String,
    val host: String,
    val port: Int,
    val useTls: Boolean,
    val active: Boolean,
    val statusNote: String = "Подключён",
)

@Immutable
data class SelfProfileUi(
    val nickname: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val city: String = "",
    val about: String = "",
    val avatarImagePath: String? = null,
    val avatarSyncStatus: AvatarSyncStatus = AvatarSyncStatus.NONE,
    val avatarServerHash: String? = null,
)

@Immutable
data class MessengerUiState(
    val isLoggedIn: Boolean = false,
    val isDemoMode: Boolean = false,
    val isConnecting: Boolean = false,
    val isOnlineConnected: Boolean = false,
    val isReconnecting: Boolean = false,
    val isManualOffline: Boolean = false,
    val isAppLocked: Boolean = false,
    val passcodeSettings: PasscodeSettingsUi = PasscodeSettingsUi(),
    val isMediaAvailable: Boolean = false,
    val mediaUploadingLabel: String? = null,
    val lastNotice: String? = null,
    val selfUin: String = "900900",
    val selfServerLabel: String = "TLS · icq.jimm.online:5193",
    val selfMainStatus: String = "ONLINE",
    val selfXStatus: String = "☕ Кофе",
    val selfProfile: SelfProfileUi = SelfProfileUi(),
    val savedAccounts: List<SavedAccountUi> = emptyList(),
    val connectionError: String? = null,
    val capabilities: ProtocolCapabilities = ProtocolCapabilities.OSCAR_BASE,
    val folders: List<FolderUi> = listOf(FolderUi("all", "Все")),
    val selectedFolderIndex: Int = 0,
    val chatSortMode: ChatSortMode = ChatSortMode.ACTIVITY,
    val showArchivedChats: Boolean = false,
    val searchQuery: String = "",
    val globalSearchHits: List<GlobalSearchHitUi> = emptyList(),
    val contacts: List<ContactUi> = emptyList(),
    val activeContactId: String? = null,
    val highlightMessageUid: String? = null,
    val pendingSharedText: String? = null,
    val messagesByContact: Map<String, List<MessageUi>> = emptyMap(),
    val draftsByContact: Map<String, String> = emptyMap(),
    val replyTargetByContact: Map<String, MessageUi> = emptyMap(),
    val nowPlayingEnabled: Boolean = false,
    val nowPlayingTrack: String? = null,
    val showContactDrawer: Boolean = false,
    val showSettingsModal: Boolean = false,
    val showPresenceSheet: Boolean = false,
    val soundSettings: SoundSettingsUi = SoundSettingsUi(),
    val soundLibrary: List<SoundPresetUi> = emptyList(),
    val customKolobokDir: String? = null,
    val privacySettings: PrivacySettingsUi = PrivacySettingsUi(),
    val labLines: List<String> = emptyList(),
    val visualStyle: JimmVisualStyle = JimmVisualStyle.NEO_JIMM_PRO,
    val darkTheme: Boolean = true,
    val metrics: JimmMetrics = JimmMetrics(),
)

/**
 * Единый KMP UDF-контроллер экранов входа, списка чатов, переписки, карточки контакта и Lab.
 * Не знает о конкретных реализациях oscar-core — работает только через ProtocolAdapter (ADR-005).
 */
class MessengerStore(
    private val scope: CoroutineScope,
    private val adapterFactory: (LoginConnectionRequest, onLabLine: (String) -> Unit) -> ProtocolAdapter,
    private val timeLabelProvider: () -> String = { "сейчас" },
    private val dateLabelProvider: () -> String = { "Сегодня" },
    private val clockMs: () -> Long = { 0L },
    private val historyStore: ChatHistoryStore = NoOpChatHistoryStore,
    private val soundLibrary: List<SoundPresetUi> = emptyList(),
    private val soundPlayer: (presetId: String, customPath: String?, volume: Float) -> Unit = { _, _, _ -> },
    private val onIncomingNotification: (senderId: String, senderTitle: String, text: String) -> Unit = { _, _, _ -> },
    private val mediaBridge: MediaServiceBridge? = null,
) {
    private val _state = MutableStateFlow(MessengerUiState(soundLibrary = soundLibrary))
    val state: StateFlow<MessengerUiState> = _state.asStateFlow()

    private var adapter: ProtocolAdapter? = null
    private var collectorJobs: List<Job> = emptyList()
    private var reconnectJob: Job? = null
    private var reconnectAttempts: Int = 0
    private var lastLoginRequest: LoginConnectionRequest? = null
    private val earlyAckedCookies = mutableSetOf<String>()
    private val recentSelfOutgoingTexts = ArrayDeque<Pair<String, Long>>()
    private var localMsgCounter: Long = 1L
    private var fallbackSeqTs: Long = 1L
    private var customFolderCounter: Int = 1
    private var preMusicXStatus: String? = null
    private var loadedAccountMeta: Map<String, StoredChatMeta> = emptyMap()
    private val sessionAccounts = linkedMapOf<String, LoginConnectionRequest>()
    private var activeProtocolId: ProtocolId = ProtocolId.OSCAR
    private var preDemoUin: String? = null
    private var preDemoProfile: SelfProfileUi? = null
    private val presenceCache = mutableMapOf<String, TransportEvent.PresenceUpdated>()
    private val pendingMediaPayloads = mutableMapOf<String, MediaUploadPayload>()
    private val activeMediaUploadJobs = mutableMapOf<String, Job>()
    private var noticeDismissJob: Job? = null
    private var lastUserActivityMs: Long = 0L

    private fun showAutoNotice(text: String, autoDismissMs: Long = 3_000L) {
        noticeDismissJob?.cancel()
        _state.update { it.copy(lastNotice = text) }
        noticeDismissJob = scope.launch {
            delay(autoDismissMs)
            _state.update { st -> if (st.lastNotice == text) st.copy(lastNotice = null) else st }
        }
    }

    private fun nextTimestampMs(): Long {
        val now = clockMs()
        return if (now > 0L) now else fallbackSeqTs++
    }

    private fun activeAccountKey(): String {
        val st = _state.value
        val uin = st.selfUin.trim().ifEmpty { "default" }
        return if (st.isDemoMode) "demo-$uin" else "${activeProtocolId.value}-$uin"
    }

    fun connectLive(request: LoginConnectionRequest, preserveHistory: Boolean = false) {
        reconnectJob?.cancel()
        reconnectJob = null
        disconnect()
        lastLoginRequest = request
        if (!preserveHistory) {
            reconnectAttempts = 0
            presenceCache.clear()
        }
        activeProtocolId = request.protocolId

        val uin = request.uin.trim()
        val accId = "${request.protocolId.value}-$uin"
        val accKey = "${request.protocolId.value}:$uin@${request.host}:${request.port}"
        sessionAccounts[accKey] = request
        val externalAccounts = _state.value.savedAccounts.filter { it.id !in sessionAccounts.keys }
        val liveAccounts = sessionAccounts.map { (k, r) ->
            SavedAccountUi(k, r.protocolId, r.uin.trim(), r.host, r.port, r.useTls, active = k == accKey)
        }
        val accountList = liveAccounts + externalAccounts

        // Мгновенно подгружаем локальную историю, черновики, архив и пины (ADR-003)
        val restoredMessages: Map<String, List<MessageUi>>
        val restoredDrafts: Map<String, String>
        if (!preserveHistory) {
            loadedAccountMeta = historyStore.loadAccountChatMeta(accId)
            val rawMsgs = historyStore.loadAccountMessages(accId, limitPerChat = 200)
            restoredMessages = rawMsgs.mapValues { (_, records) -> records.map { it.toUi() } }
            restoredDrafts = loadedAccountMeta.values.filter { it.draft.isNotEmpty() }.associate { it.chatId to it.draft }
            val maxUidNum = rawMsgs.values.flatten()
                .mapNotNull { it.uid.removePrefix("msg-").toLongOrNull() }
                .maxOrNull() ?: 0L
            if (maxUidNum >= localMsgCounter) localMsgCounter = maxUidNum + 1L
        } else {
            restoredMessages = _state.value.messagesByContact
            restoredDrafts = _state.value.draftsByContact
        }

        _state.update {
            it.copy(
                isConnecting = true,
                isReconnecting = preserveHistory,
                isManualOffline = false,
                isOnlineConnected = false,
                isDemoMode = false,
                isMediaAvailable = request.protocolId == ProtocolId.OSCAR && isJimmOnlineHost(request.host) && mediaBridge != null,
                mediaUploadingLabel = null,
                connectionError = null,
                lastNotice = null,
                showSettingsModal = if (preserveHistory) it.showSettingsModal else false,
                showArchivedChats = if (preserveHistory) it.showArchivedChats else false,
                selfUin = uin,
                selfServerLabel = "${if (request.useTls) "TLS" else "TCP (open)"} · ${request.host}:${request.port}",
                savedAccounts = accountList,
                contacts = if (preserveHistory) it.contacts else emptyList(),
                activeContactId = if (preserveHistory) it.activeContactId else null,
                messagesByContact = restoredMessages,
                draftsByContact = restoredDrafts,
                replyTargetByContact = if (preserveHistory) it.replyTargetByContact else emptyMap(),
                labLines = if (preserveHistory) {
                    (it.labLines + "→ RECONNECT ${request.host}:${request.port}").takeLast(120)
                } else {
                    listOf(
                        "→ CONNECT ${request.host}:${request.port} tls=${request.useTls} uin=$uin",
                        "· HISTORY loaded chats=${restoredMessages.size} drafts=${restoredDrafts.size}",
                    )
                },
            )
        }
        val created = adapterFactory(request) { line -> appendLabLine(line) }
        adapter = created

        val stateJob = scope.launch {
            created.connectionState.collect { st ->
                when (st) {
                    AdapterConnectionState.Connecting -> _state.update {
                        it.copy(isConnecting = true, isOnlineConnected = false, connectionError = null)
                    }
                    is AdapterConnectionState.Online -> {
                        reconnectAttempts = 0
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                isReconnecting = false,
                                isOnlineConnected = true,
                                isLoggedIn = true,
                                selfUin = st.selfAddress,
                                capabilities = st.capabilities,
                                connectionError = null,
                                lastNotice = null,
                                contacts = it.contacts.map { c ->
                                    if (c.id == st.selfAddress) c.copy(statusCode = it.selfMainStatus) else c
                                },
                            )
                        }
                    }
                    is AdapterConnectionState.Error -> {
                        val wasLoggedIn = _state.value.isLoggedIn && !_state.value.isDemoMode
                        presenceCache.clear()
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                isReconnecting = false,
                                isOnlineConnected = false,
                                connectionError = st.reason,
                                lastNotice = if (wasLoggedIn) "Нет связи: ${st.reason}" else null,
                                contacts = if (it.isDemoMode) it.contacts else it.contacts.map { c -> c.copy(statusCode = "OFFLINE", isTyping = false) },
                            )
                        }
                        appendLabLine("! ERROR: ${st.reason}")
                        if (wasLoggedIn) scheduleAutoReconnect()
                    }
                    AdapterConnectionState.Disconnected -> {
                        presenceCache.clear()
                        _state.update {
                            it.copy(
                                isConnecting = false,
                                isOnlineConnected = false,
                                contacts = if (it.isDemoMode) it.contacts else it.contacts.map { c -> c.copy(statusCode = "OFFLINE", isTyping = false) },
                            )
                        }
                    }
                }
            }
        }
        val eventsJob = scope.launch {
            created.events.collect { handleTransportEvent(it) }
        }
        val connectJob = scope.launch { created.connect() }
        collectorJobs = listOf(stateJob, eventsJob, connectJob)
    }

    fun disconnectManual() {
        reconnectJob?.cancel()
        reconnectJob = null
        disconnect()
        presenceCache.clear()
        _state.update {
            it.copy(
                isManualOffline = true,
                isConnecting = false,
                isReconnecting = false,
                isOnlineConnected = false,
                connectionError = null,
                contacts = if (it.isDemoMode) it.contacts else it.contacts.map { c -> c.copy(statusCode = "OFFLINE", isTyping = false) },
            )
        }
        appendLabLine("· MANUAL OFFLINE (сокет закрыт пользователем)")
        showAutoNotice("Отключено от сервера (офлайн)", 2_400L)
    }

    fun reconnectNow() {
        val req = lastLoginRequest ?: return
        reconnectAttempts = 0
        _state.update { it.copy(isManualOffline = false) }
        connectLive(req, preserveHistory = true)
    }

    fun recordUserActivity() {
        val now = clockMs()
        if (now > 0L) lastUserActivityMs = now
    }

    fun checkAutoLockIfNeeded() {
        val st = _state.value
        val pc = st.passcodeSettings
        if (!pc.enabled || pc.saltHash.isNullOrBlank() || st.isAppLocked || st.isDemoMode) return
        if (pc.autoLockMinutes <= 0) return
        val now = clockMs()
        if (now <= 0L) return
        if (lastUserActivityMs <= 0L) {
            lastUserActivityMs = now
            return
        }
        val elapsedMs = now - lastUserActivityMs
        if (elapsedMs >= pc.autoLockMinutes * 60_000L) {
            _state.update { it.copy(isAppLocked = true, showPresenceSheet = false) }
        }
    }

    fun lockAppNow() {
        val st = _state.value
        if (st.passcodeSettings.enabled && !st.passcodeSettings.saltHash.isNullOrBlank()) {
            _state.update { it.copy(isAppLocked = true, showPresenceSheet = false) }
        }
    }

    fun verifyAndUnlock(pin: String): Boolean {
        val st = _state.value
        val ok = PasscodeHasher.verifyPasscode(pin, st.passcodeSettings.saltHash)
        if (ok) {
            recordUserActivity()
            _state.update { it.copy(isAppLocked = false) }
        }
        return ok
    }

    fun setPasscode(pin: String, saltHex: String = PasscodeHasher.generateSaltHex()) {
        val clean = pin.trim()
        if (clean.length < 4) return
        val hash = PasscodeHasher.hashPasscode(clean, saltHex = saltHex)
        recordUserActivity()
        _state.update {
            it.copy(
                passcodeSettings = it.passcodeSettings.copy(enabled = true, saltHash = hash),
                isAppLocked = false,
            )
        }
        showAutoNotice("Код-пароль включён", 2_600L)
    }

    fun disablePasscode() {
        _state.update {
            it.copy(
                passcodeSettings = it.passcodeSettings.copy(enabled = false, saltHash = null),
                isAppLocked = false,
            )
        }
        showAutoNotice("Код-пароль отключён", 2_400L)
    }

    fun setAutoLockMinutes(minutes: Int) {
        recordUserActivity()
        _state.update { it.copy(passcodeSettings = it.passcodeSettings.copy(autoLockMinutes = minutes.coerceIn(0, 120))) }
    }

    fun setHideNotificationTextWhenLocked(hide: Boolean) {
        _state.update { it.copy(passcodeSettings = it.passcodeSettings.copy(hideNotificationText = hide)) }
    }

    fun forgotPasscodeAndLogout() {
        _state.update {
            it.copy(
                passcodeSettings = it.passcodeSettings.copy(enabled = false, saltHash = null),
                isAppLocked = false,
            )
        }
        logout()
    }

    fun dismissNotice() {
        noticeDismissJob?.cancel()
        _state.update { it.copy(lastNotice = null) }
    }

    fun setChatSortModeWithNotice(mode: ChatSortMode) {
        setChatSortMode(mode)
        showAutoNotice("Сортировка: ${mode.label}", 2_000L)
    }

    fun refreshFromPull() {
        val st = _state.value
        if (st.isDemoMode) {
            showAutoNotice("Демо-список обновлён", 1_800L)
            return
        }
        reconnectNow()
        showAutoNotice("Обновляем соединение…", 2_200L)
    }

    private fun scheduleAutoReconnect() {
        val req = lastLoginRequest ?: return
        if (_state.value.isManualOffline) return
        if (reconnectJob?.isActive == true || reconnectAttempts >= 3) return
        val delaysMs = longArrayOf(3_000L, 6_000L, 12_000L)
        val waitMs = delaysMs[reconnectAttempts.coerceIn(0, delaysMs.lastIndex)]
        reconnectAttempts++
        reconnectJob = scope.launch {
                    // Не показываем лишний red notice "Потеряна связь", т.к. статус уже виден в шапке!
                    _state.update { it.copy(isReconnecting = true) }
            delay(waitMs)
            if (_state.value.isLoggedIn && !_state.value.isDemoMode && !_state.value.isManualOffline && !_state.value.isOnlineConnected) {
                connectLive(req, preserveHistory = true)
            }
        }
    }

    fun enterDemoMode(@Suppress("UNUSED_PARAMETER") ignoredUin: String = "") {
        disconnect()
        if (!_state.value.isDemoMode) {
            preDemoUin = _state.value.selfUin
            preDemoProfile = _state.value.selfProfile
        }
        val demoSelfUin = "100500"
        val alexPeer = PeerId(ProtocolId.OSCAR, "900901")
        val katePeer = PeerId(ProtocolId.MESH, "mesh:0x4B12")
        val qipPeer = PeerId(ProtocolId.OSCAR, "31337")
        val selfPeer = PeerId(ProtocolId.OSCAR, demoSelfUin)
        val savedPeer = ContactUi(
            id = selfPeer.rawAddress,
            peerId = selfPeer,
            displayName = "Избранное",
            groupId = "all",
            statusCode = "ONLINE",
            xStatus = "Заметки",
            clientLabel = "Сохранённые сообщения",
            isPinned = true,
        )
        val demoContacts = listOf(savedPeer) + listOf(
            ContactUi(
                id = alexPeer.rawAddress,
                peerId = alexPeer,
                displayName = "Алексей (Мета-контакт)",
                groupId = "work",
                statusCode = "ONLINE",
                xStatus = "💻 Кодю KMP",
                clientLabel = "Jimbo · JOP/1 E2E",
                capabilitiesSummary = "Jimbo v$APP_VERSION_NAME · JOP/1 · UTF-16BE · BART",
                routes = listOf(alexPeer, PeerId(ProtocolId.XMPP, "alex@jabber.org"), PeerId(ProtocolId.MESH, "LAN Direct")),
            ),
            ContactUi(
                id = katePeer.rawAddress,
                peerId = katePeer,
                displayName = "Катя · Семья",
                groupId = "family",
                statusCode = "ONLINE",
                xStatus = "🎧 Музыка",
                clientLabel = "Jimbo · Mesh Direct",
                capabilitiesSummary = "LAN/BLE Mesh · JOP/1 E2E",
                routes = listOf(katePeer, PeerId(ProtocolId.OSCAR, "900902")),
                unreadCount = 1,
            ),
            ContactUi(
                id = qipPeer.rawAddress,
                peerId = qipPeer,
                displayName = "XaTTaB (31337)",
                groupId = "work",
                statusCode = "AWAY",
                xStatus = "🛠 Паяю",
                clientLabel = "QIP 2005 (CP1251)",
                capabilitiesSummary = "563fc8090b6f41bd · Legacy CP1251",
            ),
        )
        _state.update {
            it.copy(
                isLoggedIn = true,
                isDemoMode = true,
                isConnecting = false,
                isOnlineConnected = false,
                isReconnecting = false,
                selfUin = demoSelfUin,
                selfProfile = SelfProfileUi(nickname = "Джимбо-Демо"),
                selfServerLabel = "DEMO · локальный",
                connectionError = null,
                lastNotice = null,
                showSettingsModal = false,
                showContactDrawer = false,
                showPresenceSheet = false,
                showArchivedChats = false,
                searchQuery = "",
                folders = listOf(FolderUi("all", "Все"), FolderUi("work", "Работа"), FolderUi("family", "Семья")),
                selectedFolderIndex = 0,
                contacts = demoContacts,
                activeContactId = alexPeer.rawAddress,
                draftsByContact = emptyMap(),
                replyTargetByContact = emptyMap(),
                highlightMessageUid = null,
                pendingSharedText = null,
                messagesByContact = mapOf(
                    alexPeer.rawAddress to listOf(
                        MessageUi("demo-1", "demo-1", false, "Привет! Это живой Compose Multiplatform клиент Jimbo.", ProtocolId.OSCAR, "14:01"),
                        MessageUi("demo-2", "demo-2", true, "Отлично! Кликни по аватарке сверху — откроется карточка контакта, а слева есть ⚙ Настройки и Lab.", ProtocolId.OSCAR, "14:02", ackLevel = 2, tags = listOf("🤝 Договорённость")),
                    ),
                    katePeer.rawAddress to listOf(
                        MessageUi("demo-3", "demo-3", false, "LAN/BLE Mesh готов к работе без интернета ✨", ProtocolId.MESH, "13:50"),
                    ),
                    qipPeer.rawAddress to listOf(
                        MessageUi("demo-4", "demo-4", false, "О-оу! Проверка совместимости со старым QIP 2005 (CP1251).", ProtocolId.OSCAR, "12:15"),
                    ),
                ),
                labLines = listOf(
                    "← FLAP ch=01 seq=100 HELLO (demo)",
                    "→ SNAC 0x0017/0x0002 BUCP_LOGIN tlv[0x0025]=[REDACTED]",
                    "← SNAC 0x0017/0x0003 BOS_REDIRECT tlv[0x0006]=[REDACTED]",
                    "← SNAC 0x0013/0x0006 SSI_ROSTER (items=3)",
                ),
            )
        }
    }

    fun sendMessage(text: String) {
        val activeId = _state.value.activeContactId ?: return
        sendMessageTo(activeId, text)
    }

    fun sendMessageTo(contactId: String, text: String) {
        val clean = text.trim()
        val cur = _state.value
        val active = cur.contacts.firstOrNull { it.id == contactId } ?: return
        if (clean.isEmpty()) return

        val replyTarget = cur.replyTargetByContact[contactId]
        val replyPreview = replyTarget?.text?.lines()?.firstOrNull()?.take(80)
        val replyAuthor = replyTarget?.let { if (it.outgoing) "Вы" else active.displayName }
        // Для обратной совместимости со старыми клиентами (QIP/J2ME/Jimm) отправляем читаемую цитату `> ...`
        val wireText = if (replyPreview != null && !clean.startsWith("> ")) "> $replyPreview\n$clean" else clean

        val route = active.routes.getOrElse(active.activeRouteIndex) { active.peerId }
        val localUid = "msg-${localMsgCounter++}"
        val ts = nextTimestampMs()
        val msg = MessageUi(
            uid = localUid,
            protocolMsgId = localUid,
            outgoing = true,
            text = clean,
            protocolId = route.protocolId,
            timeLabel = timeLabelProvider(),
            dateLabel = dateLabelProvider(),
            timestampMs = ts,
            ackLevel = if (cur.isDemoMode) 2 else 0,
            replyToUid = replyTarget?.uid,
            replyToAuthor = replyAuthor,
            replyToPreview = replyPreview,
        )
        _state.update { st ->
            st.copy(
                draftsByContact = st.draftsByContact - contactId,
                replyTargetByContact = st.replyTargetByContact - contactId,
            )
        }
        appendMessage(active.id, msg)
        persistChatMetaFor(active.id, draftOverride = "")
        if (active.id == cur.selfUin) {
            if (recentSelfOutgoingTexts.size >= 20) recentSelfOutgoingTexts.removeFirst()
            recentSelfOutgoingTexts.addLast(wireText.trim() to localMsgCounter)
        }
        playSoundIfAllowed(SoundEffect.OUTGOING_SEND, contactMuted = false)

        val liveAdapter = adapter
        if (liveAdapter != null && !cur.isDemoMode) {
            if (!cur.isOnlineConnected) {
                updateMessageCookieAndAck(active.id, localUid, localUid, ackLevel = -1)
                _state.update { it.copy(lastNotice = "Не отправлено: нет связи с сервером") }
                appendLabLine("! SEND SKIPPED (offline): ${active.id}")
                return
            }
            scope.launch {
                val res = liveAdapter.send(
                    OutboundMessage(
                        accountId = liveAdapter.accountId,
                        peerId = route,
                        clientMessageId = ClientMessageId(localUid),
                        text = wireText,
                    )
                )
                res.onSuccess { cookieId ->
                    val alreadyAcked = earlyAckedCookies.remove(cookieId.value)
                    // Не ставим ложную галочку ✓ при локальной постановке в очередь — ждём реального SERVER_ACK (0x0004/0x000C)
                    updateMessageCookieAndAck(
                        contactId = active.id,
                        uidOrCookie = localUid,
                        newCookie = cookieId.value,
                        ackLevel = if (alreadyAcked) 1 else 0,
                    )
                }.onFailure { err ->
                    val reason = err.message ?: "ошибка отправки"
                    updateMessageCookieAndAck(active.id, localUid, localUid, ackLevel = -1)
                    _state.update { it.copy(lastNotice = "Не отправлено: $reason") }
                    appendLabLine("! SEND FAILED: $reason")
                }
            }
        }
    }

    fun retryMessage(contactId: String, msg: MessageUi) {
        deleteMessagesLocal(contactId, setOf(msg.uid))
        selectContact(contactId)
        sendMessageTo(contactId, msg.text)
    }

    fun addOrOpenContactByUin(uin: String) {
        val clean = uin.trim()
        if (clean.isEmpty()) return
        val existing = _state.value.contacts.firstOrNull { it.id == clean }
        if (existing != null) {
            selectContact(existing.id)
            return
        }
        val peer = PeerId(activeProtocolId, clean)
        val label = if (activeProtocolId == ProtocolId.OSCAR) "UIN $clean" else clean
        val created = ContactUi(id = clean, peerId = peer, displayName = label, groupId = "all")
        _state.update { it.copy(contacts = listOf(created) + it.contacts, activeContactId = clean, showContactDrawer = false) }
    }

    fun openSavedMessages() {
        val self = _state.value.selfUin.trim()
        if (self.isEmpty()) return
        ensureSavedMessagesContact(self)
        selectContact(self)
    }

    fun sendBotCommandTo(uin: String, commandText: String, displayName: String? = null) {
        val cleanUin = uin.trim()
        val cleanCmd = commandText.trim()
        if (cleanUin.isEmpty() || cleanCmd.isEmpty()) return
        if (_state.value.contacts.none { it.id == cleanUin }) {
            val peer = PeerId(ProtocolId.OSCAR, cleanUin)
            val created = ContactUi(
                id = cleanUin,
                peerId = peer,
                displayName = displayName ?: "UIN $cleanUin",
                groupId = "all",
            )
            _state.update { it.copy(contacts = listOf(created) + it.contacts) }
        }
        selectContact(cleanUin)
        sendMessage(cleanCmd)
    }

    private fun ensureSavedMessagesContact(selfUin: String) {
        if (selfUin.isBlank()) return
        _state.update { st ->
            if (st.contacts.any { it.id == selfUin }) st
            else {
                val peer = PeerId(ProtocolId.OSCAR, selfUin)
                val saved = ContactUi(
                    id = selfUin,
                    peerId = peer,
                    displayName = "Избранное",
                    groupId = "all",
                    statusCode = "ONLINE",
                    xStatus = "Заметки",
                    clientLabel = "Сохранённые сообщения (синхронизация через сервер)",
                    isPinned = true,
                )
                st.copy(contacts = listOf(saved) + st.contacts)
            }
        }
    }

    fun selectFolder(index: Int) = _state.update { it.copy(selectedFolderIndex = index) }
    fun setChatSortMode(mode: ChatSortMode) = _state.update { it.copy(chatSortMode = mode) }
    fun toggleShowArchived(show: Boolean) = _state.update { it.copy(showArchivedChats = show) }

    fun updateSearch(query: String) {
        val q = query.trim().lowercase()
        val st = _state.value
        val hits = if (q.length < 2) {
            emptyList()
        } else {
            val contactNames = st.contacts.associate { it.id to it.displayName }
            val seen = mutableSetOf<String>()
            val memHits = st.messagesByContact.flatMap { (chatId, list) ->
                val title = contactNames[chatId] ?: chatId
                list.asReversed()
                    .filter { it.text.lowercase().contains(q) }
                    .map { m ->
                        seen += "$chatId|${m.uid}"
                        GlobalSearchHitUi(chatId, title, m.uid, m.text, m.timeLabel, m.outgoing)
                    }
            }
            val dbHits = if (!st.isDemoMode) {
                historyStore.searchMessages(activeAccountKey(), q, limit = 30)
                    .filter { seen.add("${it.chatId}|${it.uid}") }
                    .map { r ->
                        GlobalSearchHitUi(
                            chatId = r.chatId,
                            chatTitle = contactNames[r.chatId] ?: r.chatId,
                            messageUid = r.uid,
                            text = r.text,
                            timeLabel = r.timeLabel,
                            outgoing = r.outgoing,
                        )
                    }
            } else emptyList()
            (memHits + dbHits).take(30)
        }
        _state.update { it.copy(searchQuery = query, globalSearchHits = hits) }
    }

    fun openGlobalSearchHit(hit: GlobalSearchHitUi) {
        if (_state.value.contacts.none { it.id == hit.chatId }) {
            addOrOpenContactByUin(hit.chatId)
        }
        selectContact(hit.chatId)
        _state.update { it.copy(highlightMessageUid = hit.messageUid) }
    }

    fun clearHighlightMessage() = _state.update { it.copy(highlightMessageUid = null) }

    fun jumpToMessage(messageUid: String) {
        _state.update { it.copy(highlightMessageUid = messageUid) }
        scope.launch {
            delay(2_200L)
            _state.update { st ->
                if (st.highlightMessageUid == messageUid) st.copy(highlightMessageUid = null) else st
            }
        }
    }

    fun queueSharedText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _state.update { it.copy(pendingSharedText = clean, showSettingsModal = false, showContactDrawer = false) }
    }

    fun cancelSharedText() = _state.update { it.copy(pendingSharedText = null) }

    fun saveSelfProfileToServer() {
        val p = _state.value.selfProfile
        val current = adapter ?: run {
            _state.update { it.copy(lastNotice = "Нет активного подключения для сохранения анкеты") }
            return
        }
        scope.launch {
            current.saveProfile(p.nickname, p.firstName, p.lastName, p.city, p.about)
                .onSuccess {
                    appendLabLine("→ META SetBasicInfo + SetNotes отправлено")
                    _state.update { it.copy(lastNotice = "Анкета отправлена на сервер…") }
                }
                .onFailure { err ->
                    _state.update { it.copy(lastNotice = "Анкета: ${err.message}") }
                }
        }
    }

    fun requestOwnProfileFromServer() {
        val current = adapter ?: return
        val uin = _state.value.selfUin.trim()
        if (uin.isEmpty()) return
        scope.launch {
            current.requestProfile(uin)
            appendLabLine("→ META FullUserInfo запрошено для $uin")
        }
    }

    fun uploadSelfAvatarToServer(imageBytes: ByteArray) {
        val current = adapter ?: run {
            _state.update {
                it.copy(
                    selfProfile = it.selfProfile.copy(avatarSyncStatus = AvatarSyncStatus.FAILED),
                    lastNotice = "Нет активного подключения для загрузки аватара",
                )
            }
            return
        }
        _state.update {
            it.copy(selfProfile = it.selfProfile.copy(avatarSyncStatus = AvatarSyncStatus.UPLOADING))
        }
        scope.launch {
            current.uploadAvatar(imageBytes)
                .onSuccess { hashHex ->
                    appendLabLine("← BART upload OK hash=$hashHex")
                    _state.update {
                        it.copy(
                            selfProfile = it.selfProfile.copy(
                                avatarSyncStatus = AvatarSyncStatus.SYNCED,
                                avatarServerHash = hashHex,
                            ),
                        )
                    }
                    showAutoNotice("Аватар загружен на сервер (BART MD5: ${hashHex.take(10)}…)", 3_800L)
                }
                .onFailure { err ->
                    appendLabLine("! BART upload failed: ${err.message}")
                    _state.update {
                        it.copy(
                            selfProfile = it.selfProfile.copy(avatarSyncStatus = AvatarSyncStatus.FAILED),
                            lastNotice = "Ошибка загрузки аватара: ${err.message}",
                        )
                    }
                }
        }
    }

    fun updateDraft(contactId: String, text: String) {
        _state.update { st ->
            val next = if (text.isEmpty()) st.draftsByContact - contactId else st.draftsByContact + (contactId to text)
            st.copy(draftsByContact = next)
        }
        persistChatMetaFor(contactId, draftOverride = text)
    }

    fun setReplyTarget(contactId: String, msg: MessageUi?) = _state.update { st ->
        val next = if (msg == null) st.replyTargetByContact - contactId else st.replyTargetByContact + (contactId to msg)
        st.copy(replyTargetByContact = next)
    }

    fun selectContact(contactId: String?) = _state.update { st ->
        val prev = st.activeContactId
        val shared = st.pendingSharedText
        val nextDrafts = if (contactId != null && !shared.isNullOrBlank()) {
            val prevDraft = st.draftsByContact[contactId].orEmpty()
            val merged = if (prevDraft.isBlank()) shared else "$prevDraft\n$shared"
            st.draftsByContact + (contactId to merged)
        } else {
            st.draftsByContact
        }
        st.copy(
            activeContactId = contactId,
            highlightMessageUid = if (prev != contactId) null else st.highlightMessageUid,
            pendingSharedText = if (contactId != null && shared != null) null else shared,
            draftsByContact = nextDrafts,
            showContactDrawer = false,
            contacts = st.contacts.map { c ->
                when {
                    c.id == contactId -> c.copy(unreadCount = 0)
                    c.id == prev && prev != contactId -> c.copy(firstUnreadUid = null)
                    else -> c
                }
            },
        )
    }

    fun markContactRead(contactId: String) = _state.update { st ->
        st.copy(contacts = st.contacts.map { if (it.id == contactId) it.copy(unreadCount = 0, firstUnreadUid = null) else it })
    }

    fun toggleArchiveContact(contactId: String) {
        _state.update { st ->
            st.copy(contacts = st.contacts.map { if (it.id == contactId) it.copy(isArchived = !it.isArchived) else it })
        }
        persistChatMetaFor(contactId)
    }

    fun setNowPlayingEnabled(enabled: Boolean) {
        _state.update { st ->
            if (!enabled) {
                val restored = preMusicXStatus ?: st.selfXStatus
                preMusicXStatus = null
                st.copy(nowPlayingEnabled = false, selfXStatus = restored)
            } else {
                val track = st.nowPlayingTrack?.takeIf { it.isNotBlank() }
                val nextX = if (track != null) {
                    if (preMusicXStatus == null) preMusicXStatus = st.selfXStatus
                    "🎧 ${track.take(36)}"
                } else st.selfXStatus
                st.copy(nowPlayingEnabled = true, selfXStatus = nextX)
            }
        }
    }

    fun updateNowPlayingTrack(track: String?) {
        val clean = track?.trim()?.takeIf { it.isNotEmpty() }
        _state.update { st ->
            val nextX = if (st.nowPlayingEnabled) {
                if (clean != null) {
                    if (preMusicXStatus == null) preMusicXStatus = st.selfXStatus
                    "🎧 ${clean.take(36)}"
                } else {
                    val restored = preMusicXStatus ?: st.selfXStatus
                    preMusicXStatus = null
                    restored
                }
            } else st.selfXStatus
            st.copy(nowPlayingTrack = clean, selfXStatus = nextX)
        }
    }

    fun toggleContactDrawer(show: Boolean) = _state.update { it.copy(showContactDrawer = show) }
    fun toggleSettingsModal(show: Boolean) = _state.update { it.copy(showSettingsModal = show) }
    fun togglePresenceSheet(show: Boolean) = _state.update { it.copy(showPresenceSheet = show) }
    fun setSelfXStatus(label: String) {
        preMusicXStatus = null
        _state.update { it.copy(selfXStatus = label, showPresenceSheet = false) }
    }
    fun setSelfMainStatus(code: String) {
        _state.update { it.copy(selfMainStatus = code) }
        val live = adapter
        if (live != null && !_state.value.isDemoMode) {
            scope.launch { live.setStatus(code) }
            appendLabLine("→ SET_STATUS $code")
        }
    }
    fun switchActiveContactRoute(routeIndex: Int) = _state.update { st ->
        val id = st.activeContactId ?: return@update st
        st.copy(contacts = st.contacts.map { c ->
            if (c.id == id && routeIndex in c.routes.indices) c.copy(activeRouteIndex = routeIndex) else c
        })
    }
    fun toggleMessageTag(contactId: String, messageUid: String, tag: String) {
        var packedTags: List<String> = emptyList()
        _state.update { st ->
            val list = st.messagesByContact[contactId].orEmpty().map { m ->
                if (m.uid != messageUid) m
                else {
                    val nextTags = if (tag in m.tags) m.tags - tag else m.tags + tag
                    packedTags = packTagsAndReactions(nextTags, m.reactions)
                    m.copy(tags = nextTags)
                }
            }
            st.copy(messagesByContact = st.messagesByContact + (contactId to list))
        }
        if (!_state.value.isDemoMode) {
            historyStore.updateMessageTags(activeAccountKey(), contactId, messageUid, packedTags)
        }
    }

    fun toggleMessageReaction(contactId: String, messageUid: String, emoji: String) {
        var packedTags: List<String> = emptyList()
        _state.update { st ->
            val list = st.messagesByContact[contactId].orEmpty().map { m ->
                if (m.uid != messageUid) m
                else {
                    val nextReactions = if (emoji in m.reactions) m.reactions - emoji else m.reactions + emoji
                    packedTags = packTagsAndReactions(m.tags, nextReactions)
                    m.copy(reactions = nextReactions)
                }
            }
            st.copy(messagesByContact = st.messagesByContact + (contactId to list))
        }
        if (!_state.value.isDemoMode) {
            historyStore.updateMessageTags(activeAccountKey(), contactId, messageUid, packedTags)
        }
    }

    fun saveMessageToFavorites(sourceContactId: String, msg: MessageUi) {
        val st = _state.value
        val favId = st.selfUin
        val sourceContact = st.contacts.firstOrNull { it.id == sourceContactId }
        val payload = if (!msg.outgoing && sourceContact != null && sourceContactId != favId) {
            "🔖 ${sourceContact.displayName}:\n${msg.text}"
        } else {
            msg.text
        }
        sendMessageTo(favId, payload)
        showAutoNotice("Сохранено в Избранное", 2_600L)
    }

    fun forwardMessageTo(sourceContactId: String, targetContactId: String, msg: MessageUi) {
        val st = _state.value
        val target = st.contacts.firstOrNull { it.id == targetContactId } ?: return
        val source = st.contacts.firstOrNull { it.id == sourceContactId }
        val payload = when {
            targetContactId == st.selfUin && !msg.outgoing && source != null ->
                "🔖 ${source.displayName}:\n${msg.text}"
            !msg.outgoing && source != null ->
                "↪ Переслано от ${source.displayName}:\n${msg.text}"
            else -> msg.text
        }
        sendMessageTo(targetContactId, payload)
        showAutoNotice("Переслано → ${target.displayName}", 2_600L)
    }

    fun uploadAndSendMedia(payload: MediaUploadPayload, durationSec: Int = 0) {
        val st = _state.value
        val contactId = st.activeContactId ?: return
        val contact = st.contacts.firstOrNull { it.id == contactId } ?: return
        val bridge = mediaBridge ?: run {
            _state.update { it.copy(lastNotice = "Загрузка медиа недоступна на этой платформе") }
            return
        }
        if (st.isDemoMode) {
            _state.update { it.copy(lastNotice = "В демо-режиме отправка медиа на jimm.online отключена") }
            return
        }
        val req = lastLoginRequest ?: run {
            _state.update { it.copy(lastNotice = "Нет активной сессии для загрузки медиа") }
            return
        }
        if (!isJimmOnlineHost(req.host) || req.protocolId != ProtocolId.OSCAR) {
            _state.update { it.copy(lastNotice = "Медиа-API доступен только на сервере icq.jimm.online") }
            return
        }
        if (!st.isOnlineConnected) {
            _state.update { it.copy(lastNotice = "Нет связи с сервером — дождитесь подключения") }
            return
        }
        if (payload.bytes.size > 10 * 1024 * 1024) {
            _state.update { it.copy(lastNotice = "Файл больше лимита 10 МБ (ограничение jimm.online)") }
            return
        }

        // Оптимистично кладём пузырь СРАЗУ в чат — видно, что отправляется, можно отменить или повторить!
        val localUid = "msg-${localMsgCounter++}"
        val previewBytes = if (payload.kind == MediaKind.PHOTO) payload.bytes else null
        val route = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
        val localMedia = LocalMediaUi(
            kind = payload.kind,
            fileName = payload.fileName,
            sizeBytes = payload.bytes.size,
            previewBytes = previewBytes,
            waveform = payload.waveform,
            durationSec = durationSec,
            status = LocalMediaUploadStatus.UPLOADING,
        )
        val optimisticMsg = MessageUi(
            uid = localUid,
            protocolMsgId = localUid,
            outgoing = true,
            text = "⏳ ${payload.kind.labelRu}: ${payload.fileName}",
            protocolId = route.protocolId,
            timeLabel = timeLabelProvider(),
            dateLabel = dateLabelProvider(),
            timestampMs = nextTimestampMs(),
            ackLevel = 0,
            localMedia = localMedia,
        )
        pendingMediaPayloads[localUid] = payload
        _state.update { cur ->
            val list = cur.messagesByContact[contactId].orEmpty() + optimisticMsg
            cur.copy(messagesByContact = cur.messagesByContact + (contactId to list))
        }
        launchMediaUploadJob(contactId, localUid, payload, req, bridge, route)
    }

    fun cancelMediaUpload(contactId: String, messageUid: String) {
        activeMediaUploadJobs.remove(messageUid)?.cancel()
        pendingMediaPayloads.remove(messageUid)
        _state.update { st ->
            val list = st.messagesByContact[contactId].orEmpty().filterNot { it.uid == messageUid }
            st.copy(
                messagesByContact = st.messagesByContact + (contactId to list),
                mediaUploadingLabel = null,
            )
        }
    }

    fun retryMediaUpload(contactId: String, messageUid: String) {
        val payload = pendingMediaPayloads[messageUid] ?: return
        val req = lastLoginRequest ?: return
        val bridge = mediaBridge ?: return
        val contact = _state.value.contacts.firstOrNull { it.id == contactId } ?: return
        val route = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
        _state.update { st ->
            val list = st.messagesByContact[contactId].orEmpty().map { m ->
                if (m.uid == messageUid && m.localMedia != null) {
                    m.copy(
                        ackLevel = 0,
                        localMedia = m.localMedia.copy(status = LocalMediaUploadStatus.UPLOADING, errorText = null),
                    )
                } else m
            }
            st.copy(messagesByContact = st.messagesByContact + (contactId to list))
        }
        launchMediaUploadJob(contactId, messageUid, payload, req, bridge, route)
    }

    private fun launchMediaUploadJob(
        contactId: String,
        localUid: String,
        payload: MediaUploadPayload,
        req: LoginConnectionRequest,
        bridge: MediaServiceBridge,
        route: PeerId,
    ) {
        val job = scope.launch {
            val authRes = bridge.ensureAuth(req.uin, req.password)
            if (authRes.isFailure) {
                val msg = authRes.exceptionOrNull()?.message ?: "ошибка входа в медиа-API"
                appendLabLine("! MEDIA AUTH FAILED: $msg")
                markMediaUploadFailed(contactId, localUid, msg)
                return@launch
            }
            val uploadRes = bridge.upload(recipientUin = contactId, payload = payload)
            activeMediaUploadJobs.remove(localUid)
            uploadRes
                .onSuccess { ref ->
                    appendLabLine("← MEDIA upload OK ${ref.kind.apiValue} id=${ref.id}")
                    pendingMediaPayloads.remove(localUid)
                    var finalized: MessageUi? = null
                    _state.update { st ->
                        val list = st.messagesByContact[contactId].orEmpty().map { m ->
                            if (m.uid != localUid) m
                            else m.copy(text = ref.url, ackLevel = 0, localMedia = null).also { finalized = it }
                        }
                        st.copy(messagesByContact = st.messagesByContact + (contactId to list))
                    }
                    finalized?.let { fm ->
                        if (!_state.value.isDemoMode) {
                            historyStore.upsertMessage(fm.toRecord(activeAccountKey(), contactId))
                        }
                        persistChatMetaFor(contactId)
                        if (contactId == _state.value.selfUin) {
                            if (recentSelfOutgoingTexts.size >= 20) recentSelfOutgoingTexts.removeFirst()
                            recentSelfOutgoingTexts.addLast(ref.url.trim() to localMsgCounter)
                        }
                        playSoundIfAllowed(SoundEffect.OUTGOING_SEND, contactMuted = false)
                        val liveAdapter = adapter
                        if (liveAdapter != null && _state.value.isOnlineConnected) {
                            val res = liveAdapter.send(
                                OutboundMessage(
                                    accountId = liveAdapter.accountId,
                                    peerId = route,
                                    clientMessageId = ClientMessageId(localUid),
                                    text = ref.url,
                                ),
                            )
                            res.onSuccess { cookieId ->
                                val alreadyAcked = earlyAckedCookies.remove(cookieId.value)
                                updateMessageCookieAndAck(contactId, localUid, cookieId.value, if (alreadyAcked) 1 else 0)
                            }.onFailure { err ->
                                updateMessageCookieAndAck(contactId, localUid, localUid, ackLevel = -1)
                                _state.update { it.copy(lastNotice = "Не отправлено: ${err.message}") }
                            }
                        }
                    }
                }
                .onFailure { err ->
                    val msg = err.message ?: "ошибка загрузки файла"
                    appendLabLine("! MEDIA upload FAILED: $msg")
                    markMediaUploadFailed(contactId, localUid, msg)
                }
        }
        activeMediaUploadJobs[localUid] = job
    }

    private fun markMediaUploadFailed(contactId: String, messageUid: String, errorText: String) {
        activeMediaUploadJobs.remove(messageUid)
        _state.update { st ->
            val list = st.messagesByContact[contactId].orEmpty().map { m ->
                if (m.uid == messageUid && m.localMedia != null) {
                    m.copy(
                        ackLevel = -1,
                        localMedia = m.localMedia.copy(status = LocalMediaUploadStatus.FAILED, errorText = errorText),
                    )
                } else m
            }
            st.copy(messagesByContact = st.messagesByContact + (contactId to list))
        }
    }

    suspend fun ensureMediaAuthForPlayback(): Boolean {
        val bridge = mediaBridge ?: return false
        if (bridge.isAuthenticated) return true
        val req = lastLoginRequest ?: return false
        if (req.protocolId != ProtocolId.OSCAR || !isJimmOnlineHost(req.host)) return false
        return bridge.ensureAuth(req.uin, req.password).isSuccess
    }

    suspend fun fetchMediaMeta(ref: MediaRef): Result<MediaMeta> {
        val bridge = mediaBridge ?: return Result.failure(IllegalStateException("Медиа-сервис недоступен"))
        if (!ensureMediaAuthForPlayback()) return Result.failure(IllegalStateException("Требуется авторизация jimm.online"))
        return bridge.fetchMeta(ref.id)
    }

    suspend fun fetchMediaPreviewBytes(ref: MediaRef): Result<ByteArray> {
        val bridge = mediaBridge ?: return Result.failure(IllegalStateException("Медиа-сервис недоступен"))
        if (!ensureMediaAuthForPlayback()) return Result.failure(IllegalStateException("Требуется авторизация jimm.online"))
        return bridge.downloadPreview(ref.id)
    }

    suspend fun fetchMediaFileBytes(ref: MediaRef): Result<ByteArray> {
        val bridge = mediaBridge ?: return Result.failure(IllegalStateException("Медиа-сервис недоступен"))
        if (!ensureMediaAuthForPlayback()) return Result.failure(IllegalStateException("Требуется авторизация jimm.online"))
        return bridge.downloadFile(ref.id)
    }

    fun deleteMessagesLocal(contactId: String, uids: Set<String>) {
        if (uids.isEmpty()) return
        _state.update { st ->
            val remaining = st.messagesByContact[contactId].orEmpty().filterNot { it.uid in uids }
            st.copy(messagesByContact = st.messagesByContact + (contactId to remaining))
        }
        if (!_state.value.isDemoMode) {
            historyStore.deleteMessages(activeAccountKey(), contactId, uids)
        }
    }
    fun switchSavedAccount(accountId: String) {
        val req = sessionAccounts[accountId] ?: return
        connectLive(req)
    }

    fun registerPendingProtocolAccount(protocolId: ProtocolId, address: String, host: String, port: Int, useTls: Boolean) {
        val clean = address.trim()
        if (clean.isEmpty()) return
        val id = "${protocolId.value}:$clean"
        val item = SavedAccountUi(
            id = id,
            protocolId = protocolId,
            uin = clean,
            host = host.trim().ifBlank { protocolId.value },
            port = port,
            useTls = useTls,
            active = false,
            statusNote = "Адаптер ${protocolId.value.uppercase()} (очередь v2.0)",
        )
        _state.update { st ->
            st.copy(savedAccounts = st.savedAccounts.filterNot { it.id == id } + item)
        }
    }

    fun toggleMuteContact(contactId: String) {
        _state.update { st ->
            st.copy(contacts = st.contacts.map { if (it.id == contactId) it.copy(isMuted = !it.isMuted) else it })
        }
        persistChatMetaFor(contactId)
    }

    fun togglePinContact(contactId: String) {
        _state.update { st ->
            st.copy(contacts = st.contacts.map { if (it.id == contactId) it.copy(isPinned = !it.isPinned) else it })
        }
        persistChatMetaFor(contactId)
    }

    fun moveContactToFolder(contactId: String, folderId: String) = _state.update { st ->
        st.copy(contacts = st.contacts.map { if (it.id == contactId) it.copy(groupId = folderId) else it })
    }

    fun createFolder(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val id = "custom-${customFolderCounter++}"
        _state.update { st ->
            if (st.folders.any { it.title.equals(clean, ignoreCase = true) }) st
            else st.copy(folders = st.folders + FolderUi(id = id, title = clean, isCustom = true))
        }
    }

    fun deleteFolder(folderId: String) = _state.update { st ->
        if (folderId == "all") return@update st
        val updatedFolders = st.folders.filterNot { it.id == folderId }
        val updatedContacts = st.contacts.map { if (it.groupId == folderId) it.copy(groupId = "all") else it }
        st.copy(
            folders = updatedFolders,
            selectedFolderIndex = st.selectedFolderIndex.coerceIn(0, (updatedFolders.lastIndex).coerceAtLeast(0)),
            contacts = updatedContacts,
        )
    }

    fun banContact(contactId: String, reason: String = "В чёрном списке") = _state.update { st ->
        val c = st.contacts.firstOrNull { it.id == contactId }
        val entry = BannedEntryUi(contactId, c?.displayName ?: contactId, reason)
        val banned = (st.privacySettings.banned.filterNot { it.address == contactId }) + entry
        st.copy(
            privacySettings = st.privacySettings.copy(banned = banned),
            activeContactId = if (st.activeContactId == contactId) null else st.activeContactId,
            showContactDrawer = if (st.activeContactId == contactId) false else st.showContactDrawer,
        )
    }

    fun banManualAddress(address: String) {
        val clean = address.trim()
        if (clean.isEmpty()) return
        banContact(clean, "Добавлен вручную")
    }

    fun unbanContact(address: String) = _state.update { st ->
        st.copy(privacySettings = st.privacySettings.copy(banned = st.privacySettings.banned.filterNot { it.address == address }))
    }

    fun deleteContact(contactId: String) = _state.update { st ->
        st.copy(
            contacts = st.contacts.filterNot { it.id == contactId },
            messagesByContact = st.messagesByContact - contactId,
            activeContactId = if (st.activeContactId == contactId) null else st.activeContactId,
            showContactDrawer = if (st.activeContactId == contactId) false else st.showContactDrawer,
        )
    }

    fun updateSoundSettings(transform: (SoundSettingsUi) -> SoundSettingsUi) = _state.update { st ->
        st.copy(soundSettings = transform(st.soundSettings))
    }

    fun testSound(effect: SoundEffect = SoundEffect.INCOMING_UH_OH) {
        val s = _state.value.soundSettings
        val vol = (s.volumePercent / 100f).coerceIn(0.05f, 1f)
        val (id, path) = when (effect) {
            SoundEffect.INCOMING_UH_OH -> s.incomingSoundId to s.incomingCustomWav
            SoundEffect.OUTGOING_SEND -> s.outgoingSoundId to s.outgoingCustomWav
            SoundEffect.BUDDY_ONLINE -> s.onlineSoundId to s.onlineCustomWav
        }
        soundPlayer(id, path, vol)
    }

    fun previewSoundPreset(presetId: String) {
        val vol = (_state.value.soundSettings.volumePercent / 100f).coerceIn(0.05f, 1f)
        soundPlayer(presetId, null, vol)
    }

    fun setCustomKolobokDir(dirPath: String?) = _state.update { it.copy(customKolobokDir = dirPath) }

    fun updatePrivacySettings(transform: (PrivacySettingsUi) -> PrivacySettingsUi) = _state.update { st ->
        st.copy(privacySettings = transform(st.privacySettings))
    }

    fun updateSelfProfile(transform: (SelfProfileUi) -> SelfProfileUi) = _state.update { st ->
        st.copy(selfProfile = transform(st.selfProfile))
    }

    fun clearLabLines() = _state.update { it.copy(labLines = emptyList()) }

    fun setThemeStyle(style: JimmVisualStyle, dark: Boolean) = _state.update { it.copy(visualStyle = style, darkTheme = dark) }
    fun setDensityMode(mode: JimmDensityMode) = _state.update { it.copy(metrics = it.metrics.copy(density = mode)) }
    fun setProtocolBadgeStyle(style: ProtocolBadgeStyle) = _state.update {
        it.copy(metrics = it.metrics.copy(protocolBadgeStyle = style, showProtocolBadges = style != ProtocolBadgeStyle.HIDDEN))
    }
    fun setKolobokSize(dp: Int) = _state.update { it.copy(metrics = it.metrics.copy(kolobokSizeDp = dp.coerceIn(22, 52))) }
    fun toggleKolobokAnimation() = _state.update { it.copy(metrics = it.metrics.copy(animateKoloboks = !it.metrics.animateKoloboks)) }
    fun toggleInstantSendSmileys() = _state.update { it.copy(metrics = it.metrics.copy(instantSendSmileys = !it.metrics.instantSendSmileys)) }
    fun toggleProtocolBadges() = _state.update { it.copy(metrics = it.metrics.copy(showProtocolBadges = !it.metrics.showProtocolBadges)) }
    fun toggleReducedMotion() = _state.update { it.copy(metrics = it.metrics.copy(reducedMotion = !it.metrics.reducedMotion)) }

    private fun playSoundIfAllowed(effect: SoundEffect, contactMuted: Boolean) {
        val s = _state.value.soundSettings
        if (!s.enabled || s.dndSilent || contactMuted) return
        val allowed = when (effect) {
            SoundEffect.INCOMING_UH_OH -> s.classicUhOh
            SoundEffect.OUTGOING_SEND -> s.playOnSend
            SoundEffect.BUDDY_ONLINE -> s.playOnOnline
        }
        if (allowed) {
            val (id, path) = when (effect) {
                SoundEffect.INCOMING_UH_OH -> s.incomingSoundId to s.incomingCustomWav
                SoundEffect.OUTGOING_SEND -> s.outgoingSoundId to s.outgoingCustomWav
                SoundEffect.BUDDY_ONLINE -> s.onlineSoundId to s.onlineCustomWav
            }
            soundPlayer(id, path, (s.volumePercent / 100f).coerceIn(0f, 1f))
        }
    }

    fun applyInitialSnapshot(transform: (MessengerUiState) -> MessengerUiState) {
        _state.update(transform)
    }

    fun applyThemeAndPrefs(
        selfUin: String,
        selfXStatus: String,
        selfProfile: SelfProfileUi,
        visualStyle: JimmVisualStyle,
        darkTheme: Boolean,
        metrics: JimmMetrics,
        soundSettings: SoundSettingsUi,
        privacySettings: PrivacySettingsUi,
        customKolobokDir: String?,
        customFolders: List<FolderUi>,
        chatSortMode: ChatSortMode = ChatSortMode.ACTIVITY,
        nowPlayingEnabled: Boolean = false,
        passcodeSettings: PasscodeSettingsUi = PasscodeSettingsUi(),
    ) {
        _state.update { st ->
            val mergedFolders = (st.folders + customFolders).distinctBy { it.id }
            val startLocked = passcodeSettings.enabled && !passcodeSettings.saltHash.isNullOrBlank()
            st.copy(
                selfUin = selfUin.ifBlank { st.selfUin },
                selfXStatus = selfXStatus.ifBlank { st.selfXStatus },
                selfProfile = selfProfile,
                visualStyle = visualStyle,
                darkTheme = darkTheme,
                metrics = metrics,
                soundSettings = soundSettings,
                privacySettings = privacySettings,
                customKolobokDir = customKolobokDir,
                folders = mergedFolders,
                chatSortMode = chatSortMode,
                nowPlayingEnabled = nowPlayingEnabled,
                passcodeSettings = passcodeSettings,
                isAppLocked = startLocked,
            )
        }
    }

    fun logout() {
        reconnectJob?.cancel()
        reconnectJob = null
        lastLoginRequest = null
        activeMediaUploadJobs.values.forEach { it.cancel() }
        activeMediaUploadJobs.clear()
        pendingMediaPayloads.clear()
        noticeDismissJob?.cancel()
        presenceCache.clear()
        mediaBridge?.clearAuth()
        disconnect()
        val restoreUin = preDemoUin
        val restoreProfile = preDemoProfile
        preDemoUin = null
        preDemoProfile = null
        _state.update {
            it.copy(
                isLoggedIn = false,
                isDemoMode = false,
                isOnlineConnected = false,
                isConnecting = false,
                isReconnecting = false,
                selfUin = restoreUin ?: it.selfUin,
                selfProfile = restoreProfile ?: it.selfProfile,
                connectionError = null,
                lastNotice = null,
                showSettingsModal = false,
                showContactDrawer = false,
                showPresenceSheet = false,
                showArchivedChats = false,
                searchQuery = "",
                contacts = emptyList(),
                activeContactId = null,
                messagesByContact = emptyMap(),
                draftsByContact = emptyMap(),
                replyTargetByContact = emptyMap(),
                highlightMessageUid = null,
            )
        }
    }

    fun disconnect() {
        val current = adapter
        adapter = null
        collectorJobs.forEach { it.cancel() }
        collectorJobs = emptyList()
        if (current != null) {
            scope.launch { runCatching { current.disconnect() } }
        }
    }

    private fun handleTransportEvent(event: TransportEvent) {
        when (event) {
            is TransportEvent.RosterSynced -> {
                val folders = listOf(FolderUi("all", "Все")) + event.groups.map { FolderUi(it.id, it.name) }
                val selfUin = _state.value.selfUin.trim()
                val existingHistory = _state.value.messagesByContact
                val savedEntry = if (selfUin.isNotBlank() && activeProtocolId == ProtocolId.OSCAR) {
                    val m = loadedAccountMeta[selfUin]
                    val lastTs = maxOf(m?.lastActivityMs ?: 0L, existingHistory[selfUin]?.lastOrNull()?.timestampMs ?: 0L)
                    val selfOnlineCode = if (_state.value.isOnlineConnected || _state.value.isDemoMode) {
                        _state.value.selfMainStatus
                    } else "OFFLINE"
                    listOf(
                        ContactUi(
                            id = selfUin,
                            peerId = PeerId(ProtocolId.OSCAR, selfUin),
                            displayName = "Избранное",
                            groupId = "all",
                            statusCode = selfOnlineCode,
                            xStatus = "Заметки",
                            clientLabel = "Сохранённые сообщения",
                            isPinned = m?.isPinned ?: true,
                            isMuted = m?.isMuted ?: false,
                            isArchived = m?.isArchived ?: false,
                            lastActivityMs = lastTs,
                        )
                    )
                } else emptyList()
                val existingById = _state.value.contacts.associateBy { it.id }
                val rosterContacts = event.contacts.map { rc ->
                    val cid = rc.peerId.rawAddress
                    val m = loadedAccountMeta[cid]
                    val cached = presenceCache[cid]
                    val prev = existingById[cid]
                    val lastTs = maxOf(m?.lastActivityMs ?: 0L, existingHistory[cid]?.lastOrNull()?.timestampMs ?: 0L)
                    ContactUi(
                        id = cid,
                        peerId = rc.peerId,
                        displayName = rc.displayName.ifBlank { cid },
                        groupId = rc.groupId ?: "all",
                        statusCode = cached?.statusCode ?: prev?.statusCode ?: "OFFLINE",
                        clientLabel = cached?.clientLabel ?: prev?.clientLabel ?: rc.peerId.protocolId.value.uppercase(),
                        capabilitiesSummary = cached?.capabilitiesSummary ?: prev?.capabilitiesSummary,
                        isPinned = m?.isPinned ?: false,
                        isMuted = m?.isMuted ?: false,
                        isArchived = m?.isArchived ?: false,
                        lastActivityMs = lastTs,
                    )
                }
                val knownIds = (savedEntry + rosterContacts).map { it.id }.toSet()
                val historyOnlyContacts = existingHistory.keys
                    .filter { it !in knownIds }
                    .map { cid ->
                        val m = loadedAccountMeta[cid]
                        ContactUi(
                            id = cid,
                            peerId = PeerId(activeProtocolId, cid),
                            displayName = m?.displayName?.ifBlank { if (activeProtocolId == ProtocolId.OSCAR) "UIN $cid" else cid } ?: if (activeProtocolId == ProtocolId.OSCAR) "UIN $cid" else cid,
                            groupId = "all",
                            isPinned = m?.isPinned ?: false,
                            isMuted = m?.isMuted ?: false,
                            isArchived = m?.isArchived ?: false,
                            lastActivityMs = maxOf(m?.lastActivityMs ?: 0L, existingHistory[cid]?.lastOrNull()?.timestampMs ?: 0L),
                        )
                    }
                val contacts = (savedEntry + rosterContacts + historyOnlyContacts).distinctBy { it.id }
                _state.update { st ->
                    st.copy(
                        folders = folders,
                        contacts = contacts,
                        // После входа не закидываем пользователя в случайный бот/чат (PrivateChats и др.) — оставляем список чатов!
                        activeContactId = st.activeContactId,
                    )
                }
                appendLabLine("← SSI_ROSTER groups=${event.groups.size} contacts=${event.contacts.size}")
            }
            is TransportEvent.PresenceUpdated -> {
                // Кэшируем присутствие ДО прихода SSI_ROSTER (частая гонка на icq.jimm.online)
                presenceCache[event.peer.rawAddress] = event
                _state.update { st ->
                    st.copy(contacts = st.contacts.map { c ->
                        if (c.id == event.peer.rawAddress) c.copy(
                            statusCode = event.statusCode,
                            clientLabel = event.clientLabel ?: c.clientLabel,
                            capabilitiesSummary = event.capabilitiesSummary ?: c.capabilitiesSummary,
                        ) else c
                    })
                }
            }
            is TransportEvent.MessageArrived -> {
                val senderId = event.sender.rawAddress
                val st = _state.value
                // Дедупликация эха при отправке самому себе в «Избранное» (icq.jimm.online возвращает наше сообщение)
                if (senderId == st.selfUin) {
                    val idx = recentSelfOutgoingTexts.indexOfFirst { it.first == event.text.trim() }
                    if (idx >= 0) {
                        recentSelfOutgoingTexts.removeAt(idx)
                        updateMessageCookieAndAck(senderId, event.clientMessageId.value, event.clientMessageId.value, ackLevel = 2)
                        return
                    }
                    ensureSavedMessagesContact(st.selfUin)
                }
                if (st.privacySettings.banned.any { it.address == senderId }) {
                    appendLabLine("🛡 BLOCKED incoming from banned $senderId")
                    return
                }
                if (st.contacts.none { it.id == senderId }) {
                    addOrOpenContactByUin(senderId)
                }
                val isMuted = _state.value.contacts.firstOrNull { it.id == senderId }?.isMuted == true
                val (parsedAuthor, parsedQuote, bodyText) = parseIncomingQuote(event.text)
                appendMessage(
                    senderId,
                    MessageUi(
                        uid = "msg-${localMsgCounter++}",
                        protocolMsgId = event.clientMessageId.value,
                        outgoing = false,
                        text = bodyText,
                        protocolId = event.sender.protocolId,
                        timeLabel = if (event.isOffline) "offline" else timeLabelProvider(),
                        dateLabel = dateLabelProvider(),
                        timestampMs = nextTimestampMs(),
                        replyToAuthor = parsedAuthor,
                        replyToPreview = parsedQuote,
                    ),
                )
                playSoundIfAllowed(SoundEffect.INCOMING_UH_OH, contactMuted = isMuted)
                val stNow = _state.value
                val senderTitle = stNow.contacts.firstOrNull { it.id == senderId }?.displayName ?: senderId
                if (!isMuted && stNow.soundSettings.incomingNotifications) {
                    if (stNow.isAppLocked && stNow.passcodeSettings.hideNotificationText) {
                        onIncomingNotification(senderId, "Jimbo", "Новое сообщение")
                    } else {
                        onIncomingNotification(senderId, senderTitle, event.text)
                    }
                }
            }
            is TransportEvent.MessageAcked -> {
                val matched = updateMessageCookieAndAck(
                    contactId = event.peer.rawAddress,
                    uidOrCookie = event.clientMessageId.value,
                    newCookie = event.clientMessageId.value,
                    ackLevel = if (event.deliveredToClient) 2 else 1,
                )
                if (!matched) {
                    earlyAckedCookies += event.clientMessageId.value
                }
            }
            is TransportEvent.TypingUpdated -> {
                _state.update { st ->
                    st.copy(contacts = st.contacts.map { c ->
                        if (c.id == event.peer.rawAddress) c.copy(isTyping = event.isTyping) else c
                    })
                }
            }
            is TransportEvent.DiagnosticNotice -> {
                appendLabLine("! ${event.message}")
                if (event.message.startsWith("OSCAR ") || event.message.contains("error", ignoreCase = true) || event.message.startsWith("BART")) {
                    _state.update { it.copy(lastNotice = event.message) }
                }
            }
            is TransportEvent.ProfileSynced -> {
                if (event.address == _state.value.selfUin) {
                    _state.update { st ->
                        val p = st.selfProfile
                        st.copy(
                            selfProfile = p.copy(
                                nickname = event.nickname.ifEmpty { p.nickname },
                                firstName = event.firstName.ifEmpty { p.firstName },
                                lastName = event.lastName.ifEmpty { p.lastName },
                                city = event.city.ifEmpty { p.city },
                                about = event.about.ifEmpty { p.about },
                            ),
                            lastNotice = "Анкета получена с сервера",
                        )
                    }
                }
            }
            is TransportEvent.ProfileSaved -> {
                _state.update { it.copy(lastNotice = event.detail) }
            }
        }
    }

    private fun appendMessage(contactId: String, message: MessageUi) {
        val ts = if (message.timestampMs > 0L) message.timestampMs else nextTimestampMs()
        val stamped = if (message.timestampMs > 0L) message else message.copy(timestampMs = ts)
        _state.update { st ->
            val updated = st.messagesByContact[contactId].orEmpty() + stamped
            val bumpUnread = !stamped.outgoing && st.activeContactId != contactId
            st.copy(
                messagesByContact = st.messagesByContact + (contactId to updated),
                contacts = st.contacts.map { c ->
                    if (c.id == contactId) {
                        c.copy(
                            unreadCount = if (bumpUnread) c.unreadCount + 1 else c.unreadCount,
                            firstUnreadUid = if (bumpUnread && c.firstUnreadUid == null) stamped.uid else c.firstUnreadUid,
                            lastActivityMs = maxOf(c.lastActivityMs, ts),
                        )
                    } else c
                },
            )
        }
        if (!_state.value.isDemoMode) {
            historyStore.upsertMessage(stamped.toRecord(activeAccountKey(), contactId))
            persistChatMetaFor(contactId)
        }
    }

    private fun updateMessageCookieAndAck(contactId: String, uidOrCookie: String, newCookie: String, ackLevel: Int): Boolean {
        var matched = false
        var finalAck = ackLevel
        _state.update { st ->
            val list = st.messagesByContact[contactId].orEmpty().map { m ->
                if (m.uid == uidOrCookie || (m.outgoing && m.protocolMsgId == uidOrCookie)) {
                    matched = true
                    finalAck = if (ackLevel < 0) -1 else maxOf(m.ackLevel.coerceAtLeast(0), ackLevel)
                    m.copy(protocolMsgId = newCookie, ackLevel = finalAck)
                } else m
            }
            st.copy(messagesByContact = st.messagesByContact + (contactId to list))
        }
        if (matched && !_state.value.isDemoMode) {
            historyStore.updateMessageAck(activeAccountKey(), contactId, uidOrCookie, newCookie, finalAck)
        }
        return matched
    }

    private fun persistChatMetaFor(contactId: String, draftOverride: String? = null) {
        val st = _state.value
        if (st.isDemoMode) return
        val c = st.contacts.firstOrNull { it.id == contactId } ?: return
        val draft = draftOverride ?: st.draftsByContact[contactId].orEmpty()
        val meta = StoredChatMeta(
            accountId = activeAccountKey(),
            chatId = contactId,
            displayName = c.displayName,
            draft = draft,
            isArchived = c.isArchived,
            isPinned = c.isPinned,
            isMuted = c.isMuted,
            lastActivityMs = c.lastActivityMs,
        )
        loadedAccountMeta = loadedAccountMeta + (contactId to meta)
        historyStore.upsertChatMeta(meta)
    }

    private fun packTagsAndReactions(tags: List<String>, reactions: List<String>): List<String> =
        tags.filterNot { it.startsWith("rx:") } + reactions.distinct().map { "rx:$it" }

    private fun StoredMessageRecord.toUi(): MessageUi {
        val (rxRaw, plainTags) = tags.partition { it.startsWith("rx:") }
        return MessageUi(
            uid = uid,
            protocolMsgId = protocolMsgId,
            outgoing = outgoing,
            text = text,
            protocolId = ProtocolId(protocolId),
            timeLabel = timeLabel,
            dateLabel = dateLabel,
            timestampMs = timestampMs,
            ackLevel = ackLevel,
            tags = plainTags,
            reactions = rxRaw.map { it.removePrefix("rx:") }.distinct(),
            replyToUid = replyToUid,
            replyToAuthor = replyToAuthor,
            replyToPreview = replyToPreview,
        )
    }

    private fun MessageUi.toRecord(accountId: String, chatId: String): StoredMessageRecord = StoredMessageRecord(
        accountId = accountId,
        chatId = chatId,
        uid = uid,
        protocolMsgId = protocolMsgId,
        outgoing = outgoing,
        text = text,
        protocolId = protocolId.value,
        timeLabel = timeLabel,
        dateLabel = dateLabel,
        timestampMs = timestampMs,
        ackLevel = ackLevel,
        tags = packTagsAndReactions(tags, reactions),
        replyToUid = replyToUid,
        replyToAuthor = replyToAuthor,
        replyToPreview = replyToPreview,
    )

    private fun parseIncomingQuote(raw: String): Triple<String?, String?, String> {
        val lines = raw.lines()
        if (lines.size >= 2 && lines[0].startsWith("> ")) {
            val quoteBody = lines[0].removePrefix("> ").trim()
            val rest = lines.drop(1).joinToString("\n").trimStart()
            if (rest.isNotEmpty() && quoteBody.isNotEmpty()) {
                val colon = quoteBody.indexOf(':')
                return if (colon in 1..24) {
                    Triple(quoteBody.substring(0, colon).trim(), quoteBody.substring(colon + 1).trim(), rest)
                } else {
                    Triple("Цитата", quoteBody, rest)
                }
            }
        }
        return Triple(null, null, raw)
    }

    private fun appendLabLine(line: String) {
        _state.update { st -> st.copy(labLines = (st.labLines + line).takeLast(120)) }
    }
}
