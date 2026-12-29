package dev.jimmnext.protocols.mesh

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
import dev.jimmnext.protocols.codec.MiniJson
import dev.jimmnext.protocols.transport.LanMeshDriver
import dev.jimmnext.protocols.transport.createPlatformLanMeshDriver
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
 * Pure-KMP бессерверный локальный адаптер `JIMBO-LAN/1` (0 КБ сторонних библиотек):
 * - Автообнаружение соседей в одной Wi-Fi / LAN-сети через UDP broadcast маяки (порт 49519);
 * - Прямая доставка сообщений по TCP JSON-lines (порт 49520 или ephemeral при занятом порте) с ACK;
 * - Поддержка прямого адреса `IP:PORT` в полях Сервер/Порт (когда роутер режет broadcast).
 * - Честное предупреждение: работает без интернета и без E2EE в локальной сети.
 */
class LanMeshProtocolAdapter(
    override val accountId: AccountId,
    private val displayName: String,
    private val directPeerHost: String = "",
    private val preferredPort: Int = DEFAULT_TCP_PORT,
    private val scope: CoroutineScope,
    private val driver: LanMeshDriver = createPlatformLanMeshDriver(),
    private val onLabLine: (String) -> Unit = {},
) : ProtocolAdapter {

    override val protocolId: ProtocolId = ProtocolId.MESH

    private val _connectionState = MutableStateFlow<AdapterConnectionState>(AdapterConnectionState.Disconnected)
    override val connectionState: StateFlow<AdapterConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 128)
    override val events: SharedFlow<TransportEvent> = _events.asSharedFlow()

    private data class LanPeer(val id: String, val name: String, val host: String, val port: Int)

    private val peers = linkedMapOf<String, LanPeer>()
    private val seenMessageIds = mutableSetOf<String>()
    private var beaconJob: Job? = null
    private var boundPort: Int = 0
    private val selfId: String = "lan-${displayName.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").ifEmpty { "node" }}"

    override suspend fun connect() {
        _connectionState.value = AdapterConnectionState.Connecting
        try {
            val portToBind = if (preferredPort in 1024..65535 && directPeerHost.isBlank()) preferredPort else DEFAULT_TCP_PORT
            boundPort = driver.start(
                selfId = selfId,
                selfName = displayName.ifBlank { selfId },
                preferredTcpPort = portToBind,
                onPeerSeen = { peerId, peerName, host, tcpPort ->
                    registerPeer(peerId, peerName, host, tcpPort)
                },
                onFrameReceived = { remoteHost, line ->
                    handleIncomingFrame(remoteHost, line)
                },
            )
            onLabLine("→ MESH JIMBO-LAN/1 listening tcp=:$boundPort id=$selfId")
            _connectionState.value = AdapterConnectionState.Online(
                selfAddress = "${displayName.ifBlank { selfId }} (:$boundPort)",
                capabilities = MESH_CAPS,
            )
            _events.tryEmit(
                TransportEvent.DiagnosticNotice(
                    accountId,
                    "LAN Mesh активен (порт $boundPort). Локальная сеть без сервера и E2EE.",
                ),
            )

            val directTarget = parseDirectTarget()
            beaconJob = scope.launch {
                while (isActive) {
                    runCatching {
                        driver.broadcastBeacon(selfId, displayName.ifBlank { selfId }, boundPort, directTarget)
                    }
                    delay(5_000L)
                }
            }
        } catch (t: Throwable) {
            _connectionState.value = AdapterConnectionState.Error(t.message ?: "Ошибка запуска LAN Mesh")
        }
    }

    private fun parseDirectTarget(): Pair<String, Int>? {
        val h = directPeerHost.trim()
        if (h.isBlank() || h.equals("lan-mesh", ignoreCase = true)) return null
        val p = if (preferredPort in 1..65535) preferredPort else DEFAULT_TCP_PORT
        return h to p
    }

    private fun registerPeer(peerId: String, peerName: String, host: String, tcpPort: Int) {
        if (peerId == selfId || peerId.isBlank() || host.isBlank() || tcpPort !in 1..65535) return
        val existing = peers[peerId]
        val updated = LanPeer(peerId, peerName.ifBlank { peerId }, host, tcpPort)
        if (existing == updated) return
        peers[peerId] = updated
        onLabLine("← MESH peer $peerId ($peerName) @ $host:$tcpPort")
        emitRoster()
        _events.tryEmit(TransportEvent.PresenceUpdated(accountId, PeerId(ProtocolId.MESH, peerId), "online", clientLabel = "JIMBO-LAN/1"))
    }

    private fun emitRoster() {
        val contacts = peers.values.map { p ->
            RosterContact(
                peerId = PeerId(ProtocolId.MESH, p.id),
                displayName = "${p.name} (${p.host})",
                groupId = "LAN",
            )
        }
        _events.tryEmit(
            TransportEvent.RosterSynced(
                accountId = accountId,
                groups = listOf(RosterGroup("LAN", "Локальная сеть")),
                contacts = contacts,
            ),
        )
    }

    private fun handleIncomingFrame(remoteHost: String, line: String) {
        val json = MiniJson.parseObject(line).getOrNull() ?: return
        when (json.str("t")) {
            "hello" -> {
                val id = json.str("id") ?: return
                if (id == selfId) return
                val name = json.str("name") ?: id
                val port = json.long("p")?.toInt() ?: return
                val isReply = json.long("r") == 1L
                registerPeer(id, name, remoteHost, port)
                if (!isReply && boundPort > 0) {
                    scope.launch {
                        val reply = MiniJson.obj(
                            "v" to 1,
                            "t" to "hello",
                            "r" to 1,
                            "id" to selfId,
                            "name" to displayName.ifBlank { selfId },
                            "p" to boundPort,
                        )
                        driver.sendLine(remoteHost, port, reply, timeoutMs = 2_000)
                    }
                }
            }
            "msg" -> {
                val msgId = json.str("id") ?: return
                val fromId = json.str("from") ?: return
                val fromName = json.str("name") ?: fromId
                val fromPort = json.long("p")?.toInt() ?: DEFAULT_TCP_PORT
                val text = json.str("text") ?: return
                if (!seenMessageIds.add(msgId)) return
                if (seenMessageIds.size > 4_000) seenMessageIds.clear()
                registerPeer(fromId, fromName, remoteHost, fromPort)
                onLabLine("← MESH msg from=$fromId len=${text.length}")
                _events.tryEmit(
                    TransportEvent.MessageArrived(
                        accountId = accountId,
                        sender = PeerId(ProtocolId.MESH, fromId),
                        clientMessageId = ClientMessageId(msgId),
                        text = text,
                        isOffline = false,
                    ),
                )
            }
            "typing" -> {
                val fromId = json.str("from") ?: return
                val active = json.bool("on") ?: false
                _events.tryEmit(TransportEvent.TypingUpdated(accountId, PeerId(ProtocolId.MESH, fromId), active))
            }
        }
    }

    override suspend fun send(message: OutboundMessage): Result<ClientMessageId> = runCatching {
        val peer = peers[message.peerId.rawAddress] ?: error("Пир ${message.peerId.rawAddress} не найден в локальной сети")
        val payload = MiniJson.obj(
            "v" to 1,
            "t" to "msg",
            "id" to message.clientMessageId.value,
            "from" to selfId,
            "name" to displayName.ifBlank { selfId },
            "p" to boundPort,
            "text" to message.text,
        )
        onLabLine("→ MESH msg to=${peer.id}@${peer.host}:${peer.port} len=${message.text.length}")
        val acked = driver.sendLine(peer.host, peer.port, payload)
        if (!acked) error("Пир не ответил ACK (${peer.host}:${peer.port})")
        _events.tryEmit(TransportEvent.MessageAcked(accountId, message.peerId, message.clientMessageId, deliveredToClient = true))
        message.clientMessageId
    }

    override suspend fun sendTyping(peer: PeerId, isTyping: Boolean) {
        val target = peers[peer.rawAddress] ?: return
        val payload = MiniJson.obj("v" to 1, "t" to "typing", "from" to selfId, "on" to isTyping)
        runCatching { driver.sendLine(target.host, target.port, payload, timeoutMs = 1_500) }
    }

    override suspend fun disconnect() {
        beaconJob?.cancel()
        beaconJob = null
        driver.stop()
        _connectionState.value = AdapterConnectionState.Disconnected
    }

    companion object {
        const val DEFAULT_TCP_PORT = 49_520
        val MESH_CAPS = ProtocolCapabilities(
            supportsPacketLab = true,
            maxPlaintextBytes = 12_000,
        )
    }
}
