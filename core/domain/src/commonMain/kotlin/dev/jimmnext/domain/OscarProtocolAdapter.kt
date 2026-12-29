package dev.jimmnext.domain

import dev.jimmnext.oscar.handlers.PresenceStatus
import dev.jimmnext.oscar.handlers.TypingState
import dev.jimmnext.oscar.session.OscarEvent
import dev.jimmnext.oscar.session.OscarSession
import dev.jimmnext.oscar.session.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Базовый определитель клиента по 16-байтным OSCAR Capabilities UUID (задел под Этап 3).
 */
object OscarClientFingerprint {
    fun identify(capabilitiesHex: List<String>): String? {
        if (capabilitiesHex.isEmpty()) return null
        val joined = capabilitiesHex.joinToString(",").lowercase()
        return when {
            "4a696d6d" in joined -> "Jimm"
            "563fc8090b6f41bd" in joined -> "QIP 2005"
            "51495020" in joined -> "QIP Infium"
            "4d6972616e6461" in joined -> "Miranda"
            "0946134e4c7f11d18222444553540000" in joined -> "ICQ / UTF-8"
            else -> "OSCAR Client (${capabilitiesHex.size} caps)"
        }
    }
}

/**
 * Адаптер, связывающий готовое ядро OscarSession с протокольно-нейтральным контрактом ProtocolAdapter (ADR-005).
 * UI и репозитории работают только через ProtocolAdapter и не зависят напрямую от классов oscar-core.
 */
class OscarProtocolAdapter(
    override val accountId: AccountId,
    private val session: OscarSession,
    private val scope: CoroutineScope,
    private val pipeline: MessageTransformPipeline = PassThroughMessageTransformPipeline,
) : ProtocolAdapter {
    override val protocolId: ProtocolId = ProtocolId.OSCAR

    private val _connectionState = MutableStateFlow<AdapterConnectionState>(AdapterConnectionState.Disconnected)
    override val connectionState: StateFlow<AdapterConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: SharedFlow<TransportEvent> = _events.asSharedFlow()

    private var bridgeJobs: List<Job> = emptyList()

    override suspend fun connect() {
        startBridgeIfNeeded()
        session.connect()
    }

    override suspend fun disconnect() {
        session.disconnect()
        bridgeJobs.forEach { it.cancel() }
        bridgeJobs = emptyList()
    }

    override suspend fun send(message: OutboundMessage): Result<ClientMessageId> = runCatching {
        val transformed = pipeline.transformOutgoing(
            DomainMessageEnvelope(
                accountId = accountId,
                peerId = message.peerId,
                clientMessageId = message.clientMessageId,
                body = message.text,
                replyToId = message.replyToId,
            )
        )
        val cookieHex = session.sendMessage(
            recipientUin = message.peerId.rawAddress,
            text = transformed.body,
            storeIfOffline = message.storeIfOffline,
        )
        ClientMessageId(cookieHex)
    }

    override suspend fun sendTyping(peer: PeerId, isTyping: Boolean) {
        val state = if (isTyping) TypingState.BEGAN else TypingState.FINISHED
        runCatching { session.sendTyping(peer.rawAddress, state) }
    }

    override suspend fun setStatus(statusCode: String) {
        val status = runCatching { PresenceStatus.valueOf(statusCode.uppercase()) }.getOrDefault(PresenceStatus.ONLINE)
        runCatching { session.setStatus(status) }
    }

    suspend fun setPresence(status: PresenceStatus) {
        runCatching { session.setStatus(status) }
    }

    override suspend fun uploadAvatar(imageBytes: ByteArray): Result<String> =
        session.uploadAvatar(imageBytes).mapCatching { reply ->
            if (!reply.isSuccess) error(reply.errorMessage())
            reply.bartId.hashHex
        }

    override suspend fun saveProfile(
        nickname: String,
        firstName: String,
        lastName: String,
        city: String,
        about: String,
    ): Result<Unit> = runCatching {
        session.updateMetaProfile(nickname, firstName, lastName, city, about)
    }

    override suspend fun requestProfile(address: String) {
        runCatching { session.requestMetaUserInfo(address) }
    }

    private fun startBridgeIfNeeded() {
        if (bridgeJobs.any { it.isActive }) return
        val stateJob = scope.launch {
            session.state.collect { st ->
                _connectionState.value = when (st) {
                    SessionState.Disconnected -> AdapterConnectionState.Disconnected
                    SessionState.ConnectingAuthorizer,
                    SessionState.Authenticating,
                    is SessionState.ConnectingBos,
                    SessionState.NegotiatingBos -> AdapterConnectionState.Connecting
                    is SessionState.Online -> AdapterConnectionState.Online(
                        selfAddress = st.screenName,
                        capabilities = ProtocolCapabilities.OSCAR_BASE,
                    )
                    is SessionState.Failed -> AdapterConnectionState.Error(st.reason)
                }
            }
        }
        val eventJob = scope.launch {
            session.events.collect { ev -> mapEvent(ev) }
        }
        bridgeJobs = listOf(stateJob, eventJob)
    }

    private suspend fun mapEvent(event: OscarEvent) {
        when (event) {
            is OscarEvent.RosterLoaded -> {
                _events.emit(
                    TransportEvent.RosterSynced(
                        accountId = accountId,
                        groups = event.roster.groups.map { RosterGroup(it.groupId.toString(), it.name) },
                        contacts = event.roster.contacts.map {
                            RosterContact(
                                peerId = PeerId(ProtocolId.OSCAR, it.uin),
                                displayName = it.displayName,
                                groupId = it.groupId.toString(),
                                awaitingAuth = it.awaitingAuth,
                            )
                        },
                    )
                )
            }
            is OscarEvent.BuddyStatusChanged -> {
                val p = event.presence
                _events.emit(
                    TransportEvent.PresenceUpdated(
                        accountId = accountId,
                        peer = PeerId(ProtocolId.OSCAR, p.uin),
                        statusCode = p.status.name,
                        clientLabel = OscarClientFingerprint.identify(p.capabilitiesHex),
                        capabilitiesSummary = p.capabilitiesHex.take(3).joinToString(" · ").ifBlank { null },
                    )
                )
            }
            is OscarEvent.MessageReceived -> {
                val m = event.message
                val transformed = pipeline.transformIncoming(
                    DomainMessageEnvelope(
                        accountId = accountId,
                        peerId = PeerId(ProtocolId.OSCAR, m.senderUin),
                        clientMessageId = ClientMessageId(m.cookieHex),
                        body = m.text,
                    )
                )
                _events.emit(
                    TransportEvent.MessageArrived(
                        accountId = accountId,
                        sender = transformed.peerId,
                        clientMessageId = transformed.clientMessageId,
                        text = transformed.body,
                        isOffline = m.isOffline,
                        timestampSec = m.offlineTimestampSec,
                    )
                )
            }
            is OscarEvent.MessageServerAcked -> {
                _events.emit(
                    TransportEvent.MessageAcked(
                        accountId = accountId,
                        peer = PeerId(ProtocolId.OSCAR, event.ack.recipientUin),
                        clientMessageId = ClientMessageId(event.ack.cookieHex),
                        deliveredToClient = false,
                    )
                )
            }
            is OscarEvent.TypingChanged -> {
                _events.emit(
                    TransportEvent.TypingUpdated(
                        accountId = accountId,
                        peer = PeerId(ProtocolId.OSCAR, event.notification.senderUin),
                        isTyping = event.notification.state == TypingState.BEGAN,
                    )
                )
            }
            is OscarEvent.ServiceError -> {
                val hint = when (event.error.errorCode) {
                    0x0004 -> "Пользователь не в сети или недоступен"
                    0x0009 -> "Неподдерживаемый клиент / неизвестный получатель"
                    0x000A -> "Превышена частота запросов (rate limit)"
                    0x000E -> "Запрос отклонён сервером"
                    0x0010 -> "Доступ ограничен или собеседник недоступен"
                    else -> "код ${event.error.errorCode}"
                }
                _events.emit(
                    TransportEvent.DiagnosticNotice(
                        accountId,
                        "OSCAR fam=0x${event.error.family.toString(16)}: $hint (code=${event.error.errorCode})",
                    )
                )
            }
            is OscarEvent.ProtocolWarning -> {
                _events.emit(TransportEvent.DiagnosticNotice(accountId, event.message))
            }
            is OscarEvent.MetaBasicInfoReceived -> {
                val i = event.info
                _events.emit(
                    TransportEvent.ProfileSynced(
                        accountId = accountId,
                        address = i.uin,
                        nickname = i.nickname,
                        firstName = i.firstName,
                        lastName = i.lastName,
                        city = i.city,
                        about = i.about,
                    ),
                )
            }
            is OscarEvent.MetaNotesReceived -> {
                _events.emit(
                    TransportEvent.ProfileSynced(
                        accountId = accountId,
                        address = event.uin,
                        about = event.notes,
                    ),
                )
            }
            is OscarEvent.MetaUpdateAcked -> {
                val label = if (event.field == "basic") "Анкета" else "О себе"
                _events.emit(
                    TransportEvent.ProfileSaved(
                        accountId = accountId,
                        success = event.success,
                        detail = if (event.success) "$label сохранено на сервере" else "$label отклонено сервером",
                    ),
                )
            }
            is OscarEvent.MetaSearchHitReceived -> {
                val h = event.hit
                _events.emit(
                    TransportEvent.DiagnosticNotice(
                        accountId,
                        "Найден UIN ${h.uin}: ${h.nickname.ifBlank { h.firstName }}",
                    ),
                )
            }
            is OscarEvent.BartAvatarUploaded -> {
                val r = event.reply
                _events.emit(
                    TransportEvent.DiagnosticNotice(
                        accountId,
                        if (r.isSuccess) "BART аватар загружен: ${r.bartId.hashHex}" else "BART отказ: ${r.errorMessage()}",
                    ),
                )
            }
            is OscarEvent.BartAvatarDownloaded,
            is OscarEvent.ServerCapabilitiesNegotiated,
            is OscarEvent.RateLimitChanged,
            OscarEvent.RosterUpToDate -> Unit
        }
    }
}
