package dev.jimmnext.protocols.matrix

import dev.jimmnext.domain.AccountId
import dev.jimmnext.domain.AdapterConnectionState
import dev.jimmnext.domain.ClientMessageId
import dev.jimmnext.domain.OutboundMessage
import dev.jimmnext.domain.PeerId
import dev.jimmnext.domain.ProtocolAdapter
import dev.jimmnext.domain.ProtocolCapabilities
import dev.jimmnext.domain.ProtocolId
import dev.jimmnext.domain.RosterContact
import dev.jimmnext.domain.RosterGroup
import dev.jimmnext.domain.TransportEvent
import dev.jimmnext.protocols.codec.JsonValue
import dev.jimmnext.protocols.codec.MiniJson
import dev.jimmnext.protocols.codec.UrlCodecLite
import dev.jimmnext.protocols.transport.SimpleHttpClient
import dev.jimmnext.protocols.transport.createPlatformHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pure-KMP адаптер Matrix Client-Server API v3 без сторонних библиотек (0 КБ Ktor/OkHttp/Rust SDK).
 *
 * Особенности:
 * - Работает с любым self-hosted сервером (`Conduit`, `Synapse`, `Dendrite`) и федерацией.
 * - `access_token` живёт строго в RAM и маскируется (`[REDACTED]`) в Lab-логах.
 * - Запрещает передачу пароля по открытому `http://` на внешние адреса (только localhost/LAN).
 * - E2EE-комнаты в MVP честно помечаются заглушкой вместо тихого пропуска сообщений.
 */
class MatrixProtocolAdapter(
    override val accountId: AccountId,
    private val userInput: String,
    private val password: String,
    private val host: String,
    private val port: Int,
    private val useTls: Boolean,
    private val scope: CoroutineScope,
    private val http: SimpleHttpClient = createPlatformHttpClient(),
    private val onLabLine: (String) -> Unit = {},
) : ProtocolAdapter {

    override val protocolId: ProtocolId = ProtocolId.MATRIX

    private val _connectionState = MutableStateFlow<AdapterConnectionState>(AdapterConnectionState.Disconnected)
    override val connectionState: StateFlow<AdapterConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: SharedFlow<TransportEvent> = _events.asSharedFlow()

    private var accessToken: String? = null
    private var selfUserId: String = ""
    private var syncToken: String? = null
    private var syncJob: Job? = null
    private var txnSeq = 1
    private val roomNames = linkedMapOf<String, String>()
    private val seenEventIds = mutableSetOf<String>()

    private val baseUrl: String by lazy {
        val raw = host.trim().trimEnd('/')
        when {
            raw.startsWith("https://") || raw.startsWith("http://") -> raw
            else -> {
                val scheme = if (useTls) "https" else "http"
                val defaultPort = if (useTls) 443 else 80
                if (port == defaultPort || port <= 0) "$scheme://$raw" else "$scheme://$raw:$port"
            }
        }
    }

    override suspend fun connect() {
        val cleanUser = userInput.trim()
        if (cleanUser.isBlank() || password.isBlank()) {
            _connectionState.value = AdapterConnectionState.Error("Укажите логин и пароль Matrix", recoverable = false)
            return
        }
        if (baseUrl.startsWith("http://") && !isLocalOrLanHost(baseUrl)) {
            _connectionState.value = AdapterConnectionState.Error(
                "HTTP без TLS разрешён только для localhost/LAN — включите HTTPS",
                recoverable = false,
            )
            return
        }

        _connectionState.value = AdapterConnectionState.Connecting
        try {
            val loginBody = MiniJson.obj(
                "type" to "m.login.password",
                "identifier" to mapOf(
                    "type" to "m.id.user",
                    "user" to cleanUser,
                ),
                "password" to password,
                "initial_device_display_name" to "Jimbo",
            )
            onLabLine("→ MATRIX POST $baseUrl/_matrix/client/v3/login user=$cleanUser pwd=[REDACTED]")
            val resp = http.request("POST", "$baseUrl/_matrix/client/v3/login", body = loginBody)
            if (resp.statusCode !in 200..299) {
                val errMsg = parseMatrixError(resp.body) ?: "HTTP ${resp.statusCode}"
                _connectionState.value = AdapterConnectionState.Error("Matrix login: $errMsg", recoverable = resp.statusCode >= 500)
                return
            }
            val json = MiniJson.parseObject(resp.body).getOrThrow()
            val token = json.str("access_token") ?: error("Ответ login не содержит access_token")
            selfUserId = json.str("user_id") ?: cleanUser
            accessToken = token
            onLabLine("← MATRIX login OK user=$selfUserId token=[REDACTED]")

            _connectionState.value = AdapterConnectionState.Online(
                selfAddress = selfUserId,
                capabilities = MATRIX_CAPS,
            )
            syncJob = scope.launch { syncLoop() }
        } catch (t: Throwable) {
            _connectionState.value = AdapterConnectionState.Error(t.message ?: "Ошибка подключения Matrix")
        }
    }

    private suspend fun syncLoop() {
        var initial = true
        while (scope.isActive) {
            val token = accessToken ?: break
            val url = buildString {
                append(baseUrl).append("/_matrix/client/v3/sync?timeout=")
                append(if (initial) "0" else "20000")
                val since = syncToken
                if (since != null) {
                    append("&since=").append(UrlCodecLite.encodeComponent(since))
                }
            }
            try {
                val resp = http.request(
                    method = "GET",
                    url = url,
                    headers = mapOf("Authorization" to "Bearer $token"),
                    readTimeoutMs = 30_000,
                )
                if (resp.statusCode == 401) {
                    _connectionState.value = AdapterConnectionState.Error("Токен Matrix истёк или отозван", recoverable = false)
                    break
                }
                if (resp.statusCode !in 200..299) {
                    onLabLine("! MATRIX sync HTTP ${resp.statusCode}")
                    delay(3_000L)
                    continue
                }
                val json = MiniJson.parseObject(resp.body).getOrThrow()
                syncToken = json.str("next_batch") ?: syncToken
                processSync(json, emitHistoryAsOffline = initial)
                initial = false
            } catch (t: Throwable) {
                if (!scope.isActive || accessToken == null) break
                onLabLine("! MATRIX sync err: ${t.message}")
                delay(3_000L)
            }
        }
    }

    private fun processSync(root: JsonValue.Obj, emitHistoryAsOffline: Boolean) {
        val joinObj = root.obj("rooms")?.obj("join") ?: return
        var rosterChanged = false

        joinObj.entries.forEach { (roomId, rawRoom) ->
            val room = rawRoom as? JsonValue.Obj ?: return@forEach
            val stateEvents = room.obj("state")?.arr("events")?.items.orEmpty()
            val timelineEvents = room.obj("timeline")?.arr("events")?.items.orEmpty()

            val prevName = roomNames[roomId]
            val resolvedName = extractRoomName(stateEvents + timelineEvents) ?: prevName ?: roomId
            if (prevName == null || resolvedName != prevName) {
                roomNames[roomId] = resolvedName
                rosterChanged = true
            }

            // Timeline сообщения
            timelineEvents.forEach { rawEv ->
                val ev = rawEv as? JsonValue.Obj ?: return@forEach
                val type = ev.str("type") ?: return@forEach
                val sender = ev.str("sender").orEmpty()
                val eventId = ev.str("event_id") ?: return@forEach
                if (!seenEventIds.add(eventId)) return@forEach
                if (seenEventIds.size > 4_000) seenEventIds.clear()

                val originTsSec = ev.long("origin_server_ts")?.let { it / 1000L }
                when (type) {
                    "m.room.message" -> {
                        if (sender == selfUserId && !emitHistoryAsOffline) return@forEach
                        val content = ev.obj("content") ?: return@forEach
                        val body = content.str("body") ?: return@forEach
                        val displayBody = if (sender == selfUserId) "Я: $body" else body
                        _events.tryEmit(
                            TransportEvent.MessageArrived(
                                accountId = accountId,
                                sender = PeerId(ProtocolId.MATRIX, roomId),
                                clientMessageId = ClientMessageId(eventId),
                                text = displayBody,
                                isOffline = emitHistoryAsOffline,
                                timestampSec = originTsSec,
                            ),
                        )
                    }
                    "m.room.encrypted" -> {
                        if (sender == selfUserId && !emitHistoryAsOffline) return@forEach
                        _events.tryEmit(
                            TransportEvent.MessageArrived(
                                accountId = accountId,
                                sender = PeerId(ProtocolId.MATRIX, roomId),
                                clientMessageId = ClientMessageId(eventId),
                                text = "[Зашифрованное сообщение Matrix E2EE — ключ пока не поддерживается]",
                                isOffline = emitHistoryAsOffline,
                                timestampSec = originTsSec,
                            ),
                        )
                    }
                }
            }

            // Индикатор набора (ephemeral m.typing)
            val ephemeral = room.obj("ephemeral")?.arr("events")?.items.orEmpty()
            ephemeral.forEach { rawEp ->
                val ep = rawEp as? JsonValue.Obj ?: return@forEach
                if (ep.str("type") == "m.typing") {
                    val userIds = ep.obj("content")?.arr("user_ids")?.items
                        ?.mapNotNull { (it as? JsonValue.Str)?.value }
                        .orEmpty()
                    val someoneTyping = userIds.any { it != selfUserId }
                    _events.tryEmit(TransportEvent.TypingUpdated(accountId, PeerId(ProtocolId.MATRIX, roomId), someoneTyping))
                }
            }
        }

        if (rosterChanged || emitHistoryAsOffline) {
            val contacts = roomNames.map { (id, name) ->
                RosterContact(
                    peerId = PeerId(ProtocolId.MATRIX, id),
                    displayName = name,
                    groupId = "Matrix",
                )
            }
            onLabLine("← MATRIX synced ${contacts.size} rooms")
            _events.tryEmit(
                TransportEvent.RosterSynced(
                    accountId = accountId,
                    groups = listOf(RosterGroup("Matrix", "Matrix")),
                    contacts = contacts,
                ),
            )
            contacts.forEach { c ->
                _events.tryEmit(TransportEvent.PresenceUpdated(accountId, c.peerId, "online"))
            }
        }
    }

    private fun extractRoomName(events: List<JsonValue>): String? {
        var roomTitle: String? = null
        var otherMember: String? = null
        events.forEach { raw ->
            val ev = raw as? JsonValue.Obj ?: return@forEach
            when (ev.str("type")) {
                "m.room.name" -> ev.obj("content")?.str("name")?.takeIf { it.isNotBlank() }?.let { roomTitle = it }
                "m.room.member" -> {
                    val stateKey = ev.str("state_key").orEmpty()
                    if (stateKey.isNotEmpty() && stateKey != selfUserId) {
                        val dn = ev.obj("content")?.str("displayname")?.takeIf { it.isNotBlank() }
                        otherMember = dn ?: stateKey
                    }
                }
            }
        }
        return roomTitle ?: otherMember
    }

    override suspend fun send(message: OutboundMessage): Result<ClientMessageId> = runCatching {
        val token = accessToken ?: error("Matrix не подключён")
        val roomId = message.peerId.rawAddress.trim()
        val txnId = "${message.clientMessageId.value}_${txnSeq++}"
        val encRoom = UrlCodecLite.encodeComponent(roomId)
        val encTxn = UrlCodecLite.encodeComponent(txnId)
        val url = "$baseUrl/_matrix/client/v3/rooms/$encRoom/send/m.room.message/$encTxn"
        val body = MiniJson.obj("msgtype" to "m.text", "body" to message.text)
        onLabLine("→ MATRIX PUT send room=$roomId len=${message.text.length}")
        val resp = http.request(
            method = "PUT",
            url = url,
            headers = mapOf("Authorization" to "Bearer $token"),
            body = body,
        )
        if (resp.statusCode !in 200..299) {
            val err = parseMatrixError(resp.body) ?: "HTTP ${resp.statusCode}"
            error("Matrix send: $err")
        }
        val eventId = MiniJson.parseObject(resp.body).getOrNull()?.str("event_id")
        if (eventId != null) seenEventIds += eventId
        _events.tryEmit(TransportEvent.MessageAcked(accountId, message.peerId, message.clientMessageId, deliveredToClient = true))
        message.clientMessageId
    }

    override suspend fun sendTyping(peer: PeerId, isTyping: Boolean) {
        val token = accessToken ?: return
        val encRoom = UrlCodecLite.encodeComponent(peer.rawAddress.trim())
        val encUser = UrlCodecLite.encodeComponent(selfUserId)
        val url = "$baseUrl/_matrix/client/v3/rooms/$encRoom/typing/$encUser"
        val body = MiniJson.obj("typing" to isTyping, "timeout" to if (isTyping) 20_000 else 0)
        runCatching {
            http.request("PUT", url, headers = mapOf("Authorization" to "Bearer $token"), body = body, readTimeoutMs = 5_000)
        }
    }

    override suspend fun disconnect() {
        syncJob?.cancel()
        syncJob = null
        val token = accessToken
        accessToken = null
        if (token != null) {
            runCatching {
                http.request(
                    method = "POST",
                    url = "$baseUrl/_matrix/client/v3/logout",
                    headers = mapOf("Authorization" to "Bearer $token"),
                    body = "{}",
                    connectTimeoutMs = 3_000,
                    readTimeoutMs = 3_000,
                )
            }
        }
        _connectionState.value = AdapterConnectionState.Disconnected
    }

    private fun parseMatrixError(body: String): String? =
        MiniJson.parseObject(body).getOrNull()?.str("error")

    private fun isLocalOrLanHost(url: String): Boolean {
        val hostPart = url.removePrefix("http://").substringBefore('/').substringBefore(':').lowercase()
        return hostPart == "localhost" ||
            hostPart == "127.0.0.1" ||
            hostPart == "10.0.2.2" ||
            hostPart.startsWith("192.168.") ||
            hostPart.startsWith("10.")
    }

    companion object {
        val MATRIX_CAPS = ProtocolCapabilities(
            supportsCloudHistory = true,
            supportsPacketLab = true,
            maxPlaintextBytes = 32_000,
        )
    }
}
