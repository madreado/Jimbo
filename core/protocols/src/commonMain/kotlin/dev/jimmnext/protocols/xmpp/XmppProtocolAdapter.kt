package dev.jimmnext.protocols.xmpp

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
import dev.jimmnext.protocols.codec.Base64Lite
import dev.jimmnext.protocols.codec.XmlLite
import dev.jimmnext.protocols.transport.TextSocket
import dev.jimmnext.protocols.transport.TextSocketFactory
import dev.jimmnext.protocols.transport.createPlatformTextSocketFactory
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pure-KMP адаптер XMPP / Jabber (RFC 6120 / RFC 6121) без сторонних библиотек:
 * - STARTTLS (порт 5222) и Direct TLS (XEP-0368, порт 5223);
 * - SASL PLAIN (запрещён без TLS для не-локальных серверов!);
 * - Resource Bind, Session, Roster (`jabber:iq:roster`), Presence;
 * - Сообщения (`type='chat'`), XEP-0085 (`composing`/`paused`), XEP-0199 ping keepalive.
 */
class XmppProtocolAdapter(
    override val accountId: AccountId,
    private val jidInput: String,
    private val password: String,
    private val host: String,
    private val port: Int,
    private val useTls: Boolean,
    private val scope: CoroutineScope,
    private val socketFactory: TextSocketFactory = createPlatformTextSocketFactory(),
    private val onLabLine: (String) -> Unit = {},
) : ProtocolAdapter {

    override val protocolId: ProtocolId = ProtocolId.XMPP

    private val _connectionState = MutableStateFlow<AdapterConnectionState>(AdapterConnectionState.Disconnected)
    override val connectionState: StateFlow<AdapterConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: SharedFlow<TransportEvent> = _events.asSharedFlow()

    private val writeMutex = Mutex()
    private val stanzaBuffer = XmlLite.StanzaBuffer()
    private var socket: TextSocket? = null
    private var readerJob: Job? = null
    private var pingJob: Job? = null
    private var boundJid: String = ""
    private var msgSeq = 1
    private var currentStatusCode = "online"

    private val parsedJid: Pair<String, String> by lazy {
        val clean = jidInput.trim().substringBefore('/')
        if (clean.contains('@')) {
            clean.substringBefore('@') to clean.substringAfter('@').ifBlank { host.trim() }
        } else {
            clean to host.trim()
        }
    }

    private val localUser: String get() = parsedJid.first
    private val domain: String get() = parsedJid.second

    override suspend fun connect() {
        if (localUser.isBlank() || domain.isBlank()) {
            _connectionState.value = AdapterConnectionState.Error("Укажите корректный JID (user@domain)", recoverable = false)
            return
        }
        _connectionState.value = AdapterConnectionState.Connecting
        val directTls = useTls && port == 5223
        try {
            onLabLine("→ XMPP CONNECT $host:$port directTls=$directTls domain=$domain")
            val sock = socketFactory.connect(host = host.trim(), port = port, directTls = directTls)
            socket = sock
            stanzaBuffer.clear()

            if (!performHandshake(sock, directTls)) {
                return
            }

            readerJob = scope.launch { readLoop(sock) }
            pingJob = scope.launch { pingLoop() }
        } catch (t: Throwable) {
            runCatching { socket?.close() }
            socket = null
            _connectionState.value = AdapterConnectionState.Error(t.message ?: "Ошибка подключения XMPP")
        }
    }

    private suspend fun performHandshake(sock: TextSocket, directTls: Boolean): Boolean {
        openStream(sock)

        var tlsUpgraded = directTls
        var authed = false
        var stage = HandshakeStage.FEATURES

        while (true) {
            val stanza = nextStanza(sock) ?: run {
                _connectionState.value = AdapterConnectionState.Error("Сервер XMPP закрыл соединение")
                return false
            }
            if (stanza.startsWith("<stream:stream")) {
                onLabLine("← XMPP <stream:stream>")
                continue
            }
            if (stanza.startsWith("</stream:stream")) {
                _connectionState.value = AdapterConnectionState.Error("Сервер XMPP завершил поток")
                return false
            }

            when (stage) {
                HandshakeStage.FEATURES -> {
                    if (!stanza.startsWith("<stream:features")) continue
                    onLabLine("← XMPP <stream:features> tls=$tlsUpgraded authed=$authed")
                    if (!tlsUpgraded && useTls && XmlLite.hasTag(stanza, "starttls")) {
                        sendRaw(sock, "<starttls xmlns='urn:ietf:params:xml:ns:xmpp-tls'/>", "→ XMPP <starttls/>")
                        stage = HandshakeStage.WAIT_PROCEED
                    } else if (!authed) {
                        if (!tlsUpgraded && !isLocalHost(host)) {
                            _connectionState.value = AdapterConnectionState.Error(
                                "Сервер XMPP не поддерживает TLS — отправка пароля в открытом виде заблокирована",
                                recoverable = false,
                            )
                            sock.close()
                            return false
                        }
                        if (!stanza.contains("PLAIN") && XmlLite.hasTag(stanza, "mechanisms")) {
                            _connectionState.value = AdapterConnectionState.Error(
                                "Сервер XMPP не поддерживает SASL PLAIN",
                                recoverable = false,
                            )
                            sock.close()
                            return false
                        }
                        val saslBytes = ("\u0000$localUser\u0000$password").encodeToByteArray()
                        val b64 = Base64Lite.encode(saslBytes)
                        sendRaw(
                            sock,
                            "<auth xmlns='urn:ietf:params:xml:ns:xmpp-sasl' mechanism='PLAIN'>$b64</auth>",
                            "→ XMPP <auth mechanism='PLAIN'>[REDACTED]</auth>",
                        )
                        stage = HandshakeStage.WAIT_AUTH
                    } else {
                        sendRaw(
                            sock,
                            "<iq type='set' id='bind_1'><bind xmlns='urn:ietf:params:xml:ns:xmpp-bind'><resource>Jimbo</resource></bind></iq>",
                            "→ XMPP <iq bind resource='Jimbo'/>",
                        )
                        stage = HandshakeStage.WAIT_BIND
                    }
                }

                HandshakeStage.WAIT_PROCEED -> {
                    if (stanza.startsWith("<proceed")) {
                        onLabLine("← XMPP <proceed/> → TLS handshake")
                        sock.upgradeToTls(sniHost = domain.ifBlank { host }, port = port)
                        stanzaBuffer.clear()
                        tlsUpgraded = true
                        openStream(sock)
                        stage = HandshakeStage.FEATURES
                    } else if (stanza.startsWith("<failure")) {
                        _connectionState.value = AdapterConnectionState.Error("STARTTLS отклонён сервером")
                        sock.close()
                        return false
                    }
                }

                HandshakeStage.WAIT_AUTH -> {
                    if (stanza.startsWith("<success")) {
                        onLabLine("← XMPP <success/> (SASL OK)")
                        stanzaBuffer.clear()
                        authed = true
                        openStream(sock)
                        stage = HandshakeStage.FEATURES
                    } else if (stanza.startsWith("<failure")) {
                        _connectionState.value = AdapterConnectionState.Error("Неверный логин/пароль XMPP", recoverable = false)
                        sock.close()
                        return false
                    }
                }

                HandshakeStage.WAIT_BIND -> {
                    if (stanza.startsWith("<iq") && XmlLite.attr(stanza, "id") == "bind_1") {
                        if (XmlLite.attr(stanza, "type") == "error") {
                            _connectionState.value = AdapterConnectionState.Error("Ошибка bind ресурса XMPP")
                            sock.close()
                            return false
                        }
                        boundJid = XmlLite.childText(stanza, "jid") ?: "$localUser@$domain/Jimbo"
                        onLabLine("← XMPP bound=$boundJid")
                        sendRaw(
                            sock,
                            "<iq type='set' id='sess_1'><session xmlns='urn:ietf:params:xml:ns:xmpp-session'/></iq>",
                            "→ XMPP <iq session/>",
                        )
                        sendRaw(
                            sock,
                            "<iq type='get' id='roster_1'><query xmlns='jabber:iq:roster'/></iq>",
                            "→ XMPP <iq roster/>",
                        )
                        sendRaw(sock, buildPresenceXml(currentStatusCode), "→ XMPP <presence/>")
                        _connectionState.value = AdapterConnectionState.Online(
                            selfAddress = boundJid.substringBefore('/'),
                            capabilities = XMPP_CAPS,
                        )
                        if (!tlsUpgraded) {
                            _events.tryEmit(TransportEvent.DiagnosticNotice(accountId, "XMPP: локальное соединение без TLS"))
                        }
                        return true
                    }
                }
            }
        }
    }

    private suspend fun readLoop(sock: TextSocket) {
        try {
            while (scope.isActive && sock.isOpen) {
                val stanza = nextStanza(sock) ?: break
                handleStanza(sock, stanza)
            }
            if (_connectionState.value is AdapterConnectionState.Online) {
                _connectionState.value = AdapterConnectionState.Error("XMPP соединение разорвано")
            }
        } catch (t: Throwable) {
            if (_connectionState.value !is AdapterConnectionState.Disconnected) {
                _connectionState.value = AdapterConnectionState.Error(t.message ?: "Сбой чтения XMPP")
            }
        }
    }

    private suspend fun handleStanza(sock: TextSocket, stanza: String) {
        when {
            stanza.startsWith("</stream:stream") -> {
                _connectionState.value = AdapterConnectionState.Error("Сервер закрыл XMPP-поток")
                sock.close()
            }
            stanza.startsWith("<message") -> handleMessage(stanza)
            stanza.startsWith("<presence") -> handlePresence(stanza)
            stanza.startsWith("<iq") -> handleIq(sock, stanza)
        }
    }

    private fun handleMessage(stanza: String) {
        val fromBare = (XmlLite.attr(stanza, "from") ?: return).substringBefore('/')
        val peer = PeerId(ProtocolId.XMPP, fromBare)
        val body = XmlLite.childText(stanza, "body")
        if (!body.isNullOrEmpty()) {
            val id = XmlLite.attr(stanza, "id") ?: "xmpp-${msgSeq++}"
            onLabLine("← XMPP <message from='$fromBare' len=${body.length}>")
            _events.tryEmit(
                TransportEvent.MessageArrived(
                    accountId = accountId,
                    sender = peer,
                    clientMessageId = ClientMessageId(id),
                    text = body,
                    isOffline = XmlLite.hasTag(stanza, "delay"),
                ),
            )
        }
        when {
            XmlLite.hasTag(stanza, "composing") ->
                _events.tryEmit(TransportEvent.TypingUpdated(accountId, peer, true))
            XmlLite.hasTag(stanza, "paused") || XmlLite.hasTag(stanza, "active") || XmlLite.hasTag(stanza, "inactive") ->
                _events.tryEmit(TransportEvent.TypingUpdated(accountId, peer, false))
        }
    }

    private fun handlePresence(stanza: String) {
        val fromBare = (XmlLite.attr(stanza, "from") ?: return).substringBefore('/')
        if (fromBare.equals(boundJid.substringBefore('/'), ignoreCase = true)) return
        val type = XmlLite.attr(stanza, "type")
        val show = XmlLite.childText(stanza, "show")
        val statusCode = when {
            type == "unavailable" -> "offline"
            show == "away" -> "away"
            show == "xa" -> "na"
            show == "dnd" -> "dnd"
            show == "chat" -> "ffc"
            else -> "online"
        }
        _events.tryEmit(
            TransportEvent.PresenceUpdated(
                accountId = accountId,
                peer = PeerId(ProtocolId.XMPP, fromBare),
                statusCode = statusCode,
                xStatusTitle = XmlLite.childText(stanza, "status")?.takeIf { it.isNotBlank() },
            ),
        )
    }

    private suspend fun handleIq(sock: TextSocket, stanza: String) {
        val id = XmlLite.attr(stanza, "id").orEmpty()
        val type = XmlLite.attr(stanza, "type").orEmpty()
        val from = XmlLite.attr(stanza, "from")

        // Ответ на серверный XEP-0199 ping
        if (type == "get" && XmlLite.hasTag(stanza, "ping")) {
            val toAttr = if (!from.isNullOrBlank()) " to='${XmlLite.escape(from)}'" else ""
            sendRaw(sock, "<iq type='result' id='${XmlLite.escape(id)}'$toAttr/>", "→ XMPP pong")
            return
        }

        if (id == "roster_1" && type == "result") {
            val items = XmlLite.findElements(stanza, "item")
            val groups = linkedMapOf<String, RosterGroup>()
            val contacts = items.mapNotNull { itemXml ->
                val jid = XmlLite.attr(itemXml, "jid") ?: return@mapNotNull null
                val name = XmlLite.attr(itemXml, "name")?.takeIf { it.isNotBlank() } ?: jid
                val grp = XmlLite.childText(itemXml, "group")?.takeIf { it.isNotBlank() } ?: "XMPP"
                groups.getOrPut(grp) { RosterGroup(grp, grp) }
                RosterContact(
                    peerId = PeerId(ProtocolId.XMPP, jid),
                    displayName = name,
                    groupId = grp,
                    awaitingAuth = XmlLite.attr(itemXml, "subscription") == "none",
                )
            }
            onLabLine("← XMPP roster synced (${contacts.size} contacts)")
            _events.tryEmit(TransportEvent.RosterSynced(accountId, groups.values.toList(), contacts))
        }
    }

    private suspend fun pingLoop() {
        while (scope.isActive) {
            delay(60_000L)
            val sock = socket ?: break
            if (!sock.isOpen) break
            runCatching {
                sendRaw(
                    sock,
                    "<iq type='get' id='ping_${msgSeq++}'><ping xmlns='urn:xmpp:ping'/></iq>",
                    "→ XMPP ping",
                )
            }.onFailure { break }
        }
    }

    override suspend fun send(message: OutboundMessage): Result<ClientMessageId> = runCatching {
        val sock = socket ?: error("XMPP не подключён")
        val to = message.peerId.rawAddress.trim()
        val id = message.clientMessageId.value
        val xml = "<message type='chat' to='${XmlLite.escape(to)}' id='${XmlLite.escape(id)}'>" +
            "<body>${XmlLite.escape(message.text)}</body>" +
            "<active xmlns='http://jabber.org/protocol/chatstates'/>" +
            "</message>"
        sendRaw(sock, xml, "→ XMPP <message to='$to' len=${message.text.length}>")
        _events.tryEmit(TransportEvent.MessageAcked(accountId, message.peerId, message.clientMessageId, deliveredToClient = false))
        message.clientMessageId
    }

    override suspend fun sendTyping(peer: PeerId, isTyping: Boolean) {
        val sock = socket ?: return
        val tag = if (isTyping) "composing" else "paused"
        runCatching {
            sendRaw(
                sock,
                "<message type='chat' to='${XmlLite.escape(peer.rawAddress)}'><$tag xmlns='http://jabber.org/protocol/chatstates'/></message>",
                "→ XMPP <$tag/>",
            )
        }
    }

    override suspend fun setStatus(statusCode: String) {
        currentStatusCode = statusCode
        val sock = socket ?: return
        runCatching { sendRaw(sock, buildPresenceXml(statusCode), "→ XMPP <presence $statusCode/>") }
    }

    override suspend fun disconnect() {
        pingJob?.cancel()
        pingJob = null
        readerJob?.cancel()
        readerJob = null
        val sock = socket
        socket = null
        if (sock != null) {
            runCatching { sendRaw(sock, "</stream:stream>", "→ XMPP </stream:stream>") }
            runCatching { sock.close() }
        }
        _connectionState.value = AdapterConnectionState.Disconnected
    }

    private suspend fun openStream(sock: TextSocket) {
        val header = "<?xml version='1.0'?>" +
            "<stream:stream to='${XmlLite.escape(domain)}' version='1.0' " +
            "xmlns='jabber:client' xmlns:stream='http://etherx.jabber.org/streams'>"
        sendRaw(sock, header, "→ XMPP <stream:stream to='$domain'>")
    }

    private suspend fun nextStanza(sock: TextSocket): String? {
        while (true) {
            val existing = stanzaBuffer.nextStanza()
            if (existing != null) return existing
            val chunk = sock.readChunk() ?: return null
            if (chunk.isNotEmpty()) stanzaBuffer.append(chunk)
        }
    }

    private suspend fun sendRaw(sock: TextSocket, xml: String, logLine: String) {
        writeMutex.withLock {
            sock.write(xml)
        }
        onLabLine(logLine)
    }

    private fun buildPresenceXml(statusCode: String): String = when (statusCode) {
        "away" -> "<presence><show>away</show></presence>"
        "na" -> "<presence><show>xa</show></presence>"
        "dnd", "occupied" -> "<presence><show>dnd</show></presence>"
        "ffc" -> "<presence><show>chat</show></presence>"
        "invisible" -> "<presence type='unavailable'/>"
        else -> "<presence/>"
    }

    private fun isLocalHost(h: String): Boolean {
        val clean = h.trim().lowercase()
        return clean == "localhost" || clean == "127.0.0.1" || clean == "::1" || clean == "10.0.2.2"
    }

    private enum class HandshakeStage { FEATURES, WAIT_PROCEED, WAIT_AUTH, WAIT_BIND }

    companion object {
        val XMPP_CAPS = ProtocolCapabilities(
            supportsXStatus = false,
            supportsClientFingerprint = false,
            supportsPacketLab = true,
            maxPlaintextBytes = 16_000,
        )
    }
}
