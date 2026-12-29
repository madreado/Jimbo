package dev.jimmnext.protocols

import dev.jimmnext.domain.AccountId
import dev.jimmnext.domain.AdapterConnectionState
import dev.jimmnext.domain.ClientMessageId
import dev.jimmnext.domain.OutboundMessage
import dev.jimmnext.domain.PeerId
import dev.jimmnext.domain.ProtocolId
import dev.jimmnext.domain.TransportEvent
import dev.jimmnext.protocols.codec.Base64Lite
import dev.jimmnext.protocols.codec.JsonValue
import dev.jimmnext.protocols.codec.MiniJson
import dev.jimmnext.protocols.codec.UrlCodecLite
import dev.jimmnext.protocols.codec.XmlLite
import dev.jimmnext.protocols.matrix.MatrixProtocolAdapter
import dev.jimmnext.protocols.mesh.LanMeshProtocolAdapter
import dev.jimmnext.protocols.transport.SimpleHttpClient
import dev.jimmnext.protocols.transport.SimpleHttpResponse
import dev.jimmnext.protocols.transport.TextSocket
import dev.jimmnext.protocols.transport.TextSocketFactory
import dev.jimmnext.protocols.xmpp.XmppProtocolAdapter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProtocolsTest {

    @Test
    fun `MiniJson handles Unicode Cyrillic escapes nested structures and rejects invalid input`() {
        val raw = MiniJson.obj(
            "text" to "Привет \"мир\"!\nСтрока\\2",
            "num" to 42,
            "ok" to true,
            "list" to listOf("a", "b"),
            "nested" to mapOf("k" to "v"),
        )
        val parsed = MiniJson.parseObject(raw).getOrThrow()
        assertEquals("Привет \"мир\"!\nСтрока\\2", parsed.str("text"))
        assertEquals(42L, parsed.long("num"))
        assertEquals(true, parsed.bool("ok"))
        assertEquals(2, parsed.arr("list")?.items?.size)
        assertEquals("v", parsed.obj("nested")?.str("k"))

        // \uXXXX escape (кириллица 'П' = 041F)
        assertEquals("П", (MiniJson.parse("\"\\u041F\"").getOrThrow() as JsonValue.Str).value)
        // Trailing garbage rejected
        assertTrue(MiniJson.parse("{} garbage").isFailure)
        // Deep nesting DoS rejected
        val deep = "[".repeat(80) + "]".repeat(80)
        assertTrue(MiniJson.parse(deep).isFailure)
    }

    @Test
    fun `XmlLite StanzaBuffer handles split chunks entities and stream tags`() {
        val buf = XmlLite.StanzaBuffer()
        buf.append("<?xml version='1.0'?><stream:stream from='example.org' ")
        assertEquals(null, buf.nextStanza())
        buf.append("id='s1'><stream:features><starttls xmlns='urn:ietf:params:xml:ns:xmpp-tls'/></stream:features>")
        assertTrue(buf.nextStanza()!!.startsWith("<stream:stream"))
        val features = buf.nextStanza()!!
        assertTrue(XmlLite.hasTag(features, "starttls"))

        buf.append("<message from='bob@ex.org/res' id='m1'><body>Привет &amp; &lt;test&gt; &#1044;</body></message>")
        val msg = buf.nextStanza()!!
        assertEquals("bob@ex.org/res", XmlLite.attr(msg, "from"))
        assertEquals("Привет & <test> Д", XmlLite.childText(msg, "body"))

        assertEquals("AHVzZXIAcGFzcw==", Base64Lite.encode("\u0000user\u0000pass".encodeToByteArray()))
        assertEquals("%21room%3Aexample.org", UrlCodecLite.encodeComponent("!room:example.org"))
    }

    @Test
    fun `XmppProtocolAdapter completes STARTTLS SASL bind roster message typing and masks secrets`() = runBlocking {
        val fakeSock = FakeXmppSocket()
        val lab = mutableListOf<String>()
        val events = mutableListOf<TransportEvent>()
        val adapter = XmppProtocolAdapter(
            accountId = AccountId("xmpp-alice@example.org"),
            jidInput = "alice@example.org",
            password = "SUPER_SECRET_XMPP_PASS",
            host = "example.org",
            port = 5222,
            useTls = true,
            scope = this,
            socketFactory = object : TextSocketFactory {
                override suspend fun connect(host: String, port: Int, directTls: Boolean, connectTimeoutMs: Long, readTimeoutMs: Long): TextSocket = fakeSock
            },
            onLabLine = { lab += it },
        )
        val collector = launch { adapter.events.collect { events += it } }

        // Сценарные ответы сервера
        fakeSock.pushServer(
            "<stream:stream from='example.org' id='1'>" +
                "<stream:features><starttls xmlns='urn:ietf:params:xml:ns:xmpp-tls'/></stream:features>",
        )
        fakeSock.onClientWrite = { xml ->
            when {
                xml.contains("<starttls") -> fakeSock.pushServer("<proceed xmlns='urn:ietf:params:xml:ns:xmpp-tls'/>")
                xml.contains("<stream:stream") && fakeSock.isTls && !fakeSock.sentSaslFeatures -> {
                    fakeSock.sentSaslFeatures = true
                    fakeSock.pushServer(
                        "<stream:stream from='example.org' id='2'>" +
                            "<stream:features><mechanisms xmlns='urn:ietf:params:xml:ns:xmpp-sasl'><mechanism>PLAIN</mechanism></mechanisms></stream:features>",
                    )
                }
                xml.contains("<auth") -> fakeSock.pushServer("<success xmlns='urn:ietf:params:xml:ns:xmpp-sasl'/>")
                xml.contains("<stream:stream") && fakeSock.sentSaslFeatures && !fakeSock.sentBindFeatures -> {
                    fakeSock.sentBindFeatures = true
                    fakeSock.pushServer("<stream:stream from='example.org' id='3'><stream:features><bind xmlns='urn:ietf:params:xml:ns:xmpp-bind'/></stream:features>")
                }
                xml.contains("id='bind_1'") -> fakeSock.pushServer(
                    "<iq type='result' id='bind_1'><bind xmlns='urn:ietf:params:xml:ns:xmpp-bind'><jid>alice@example.org/Jimbo</jid></bind></iq>",
                )
                xml.contains("id='roster_1'") -> fakeSock.pushServer(
                    "<iq type='result' id='roster_1'><query xmlns='jabber:iq:roster'><item jid='bob@example.org' name='Bob'><group>Friends</group></item></query></iq>" +
                        "<presence from='bob@example.org/phone'><show>away</show></presence>" +
                        "<message from='bob@example.org/phone' id='in-1'><body>Привет по XMPP!</body><composing xmlns='http://jabber.org/protocol/chatstates'/></message>" +
                        "<iq type='get' from='example.org' id='srv-ping'><ping xmlns='urn:xmpp:ping'/></iq>",
                )
            }
        }

        adapter.connect()
        assertTrue(adapter.connectionState.value is AdapterConnectionState.Online)
        assertTrue(fakeSock.isTls)

        withTimeout(3_000) {
            while (events.none { it is TransportEvent.MessageArrived }) delay(20)
        }
        assertTrue(events.any { it is TransportEvent.RosterSynced && it.contacts.single().displayName == "Bob" })
        assertTrue(events.any { it is TransportEvent.PresenceUpdated && it.statusCode == "away" })
        assertTrue(events.any { it is TransportEvent.MessageArrived && it.text == "Привет по XMPP!" })
        assertTrue(events.any { it is TransportEvent.TypingUpdated && it.isTyping })
        assertTrue(fakeSock.written.any { it.contains("id='srv-ping'") && it.contains("type='result'") })

        // Отправка сообщения
        val sendRes = adapter.send(OutboundMessage(adapter.accountId, PeerId(ProtocolId.XMPP, "bob@example.org"), ClientMessageId("out-1"), "О-оу <XMPP>!"))
        assertTrue(sendRes.isSuccess)
        assertTrue(fakeSock.written.any { it.contains("О-оу &lt;XMPP&gt;!") })

        // Секреты замаскированы в Lab-логах
        assertTrue(lab.none { it.contains("SUPER_SECRET_XMPP_PASS") })
        assertTrue(lab.any { it.contains("[REDACTED]") })

        adapter.disconnect()
        collector.cancel()
    }

    @Test
    fun `XmppProtocolAdapter refuses plaintext password auth to remote host`() = runBlocking {
        val fakeSock = FakeXmppSocket()
        val adapter = XmppProtocolAdapter(
            accountId = AccountId("xmpp-a@remote.example"),
            jidInput = "a@remote.example",
            password = "secret",
            host = "remote.example",
            port = 5222,
            useTls = false,
            scope = this,
            socketFactory = object : TextSocketFactory {
                override suspend fun connect(host: String, port: Int, directTls: Boolean, connectTimeoutMs: Long, readTimeoutMs: Long): TextSocket = fakeSock
            },
        )
        fakeSock.pushServer("<stream:stream><stream:features><mechanisms><mechanism>PLAIN</mechanism></mechanisms></stream:features>")
        adapter.connect()
        assertTrue(adapter.connectionState.value is AdapterConnectionState.Error)
        assertTrue(fakeSock.written.none { it.contains("<auth") })
    }

    @Test
    fun `MatrixProtocolAdapter logs in syncs rooms sends URL-encoded message handles E2EE and blocks remote http`() = runBlocking {
        val lab = mutableListOf<String>()
        val events = mutableListOf<TransportEvent>()
        var sentUrl = ""
        var loggedOut = false
        val syncGate = CompletableDeferred<Unit>()

        val fakeHttp = object : SimpleHttpClient {
            private var syncCount = 0
            override suspend fun request(method: String, url: String, headers: Map<String, String>, body: String?, connectTimeoutMs: Int, readTimeoutMs: Int): SimpleHttpResponse {
                return when {
                    url.endsWith("/login") -> SimpleHttpResponse(
                        200,
                        """{"user_id":"@alice:local","access_token":"SECRET_MATRIX_TOKEN_999"}""",
                    )
                    url.contains("/sync") -> {
                        if (syncCount++ == 0) {
                            SimpleHttpResponse(
                                200,
                                """
                                {"next_batch":"s1","rooms":{"join":{"!abc:local":{
                                  "state":{"events":[{"type":"m.room.name","content":{"name":"Тест-комната"}}]},
                                  "timeline":{"events":[
                                    {"type":"m.room.message","event_id":"${'$'}e1","sender":"@bob:local","origin_server_ts":1700000000000,"content":{"msgtype":"m.text","body":"Привет Matrix!"}},
                                    {"type":"m.room.encrypted","event_id":"${'$'}e2","sender":"@bob:local","origin_server_ts":1700000001000,"content":{}}
                                  ]},
                                  "ephemeral":{"events":[{"type":"m.typing","content":{"user_ids":["@bob:local"]}}]}
                                }}}}
                                """.trimIndent(),
                            )
                        } else {
                            syncGate.await()
                            SimpleHttpResponse(200, """{"next_batch":"s2"}""")
                        }
                    }
                    method == "PUT" && url.contains("/send/") -> {
                        sentUrl = url
                        SimpleHttpResponse(200, """{"event_id":"${'$'}out1"}""")
                    }
                    url.endsWith("/logout") -> {
                        loggedOut = true
                        SimpleHttpResponse(200, "{}")
                    }
                    else -> SimpleHttpResponse(404, "{}")
                }
            }
        }

        val adapter = MatrixProtocolAdapter(
            accountId = AccountId("matrix-@alice:local"),
            userInput = "@alice:local",
            password = "SECRET_MATRIX_PASSWORD",
            host = "localhost",
            port = 8008,
            useTls = false,
            scope = this,
            http = fakeHttp,
            onLabLine = { lab += it },
        )
        val collector = launch { adapter.events.collect { events += it } }

        adapter.connect()
        assertTrue(adapter.connectionState.value is AdapterConnectionState.Online)
        withTimeout(3_000) {
            while (events.count { it is TransportEvent.MessageArrived } < 2) delay(20)
        }
        assertTrue(events.any { it is TransportEvent.RosterSynced && it.contacts.single().displayName == "Тест-комната" })
        assertTrue(events.any { it is TransportEvent.MessageArrived && it.text == "Привет Matrix!" })
        assertTrue(events.any { it is TransportEvent.MessageArrived && it.text.contains("E2EE") })
        assertTrue(events.any { it is TransportEvent.TypingUpdated && it.isTyping })

        val res = adapter.send(OutboundMessage(adapter.accountId, PeerId(ProtocolId.MATRIX, "!abc:local"), ClientMessageId("tx1"), "Ответ!"))
        assertTrue(res.isSuccess)
        assertTrue(sentUrl.contains("%21abc%3Alocal"))

        assertTrue(lab.none { it.contains("SECRET_MATRIX_TOKEN_999") || it.contains("SECRET_MATRIX_PASSWORD") })
        syncGate.complete(Unit)
        adapter.disconnect()
        assertTrue(loggedOut)
        collector.cancel()

        // Блокировка открытого HTTP на публичном хосте
        val insecure = MatrixProtocolAdapter(
            accountId = AccountId("matrix-x"),
            userInput = "x",
            password = "y",
            host = "public.matrix.example",
            port = 8008,
            useTls = false,
            scope = this,
            http = fakeHttp,
        )
        insecure.connect()
        assertTrue(insecure.connectionState.value is AdapterConnectionState.Error)
    }

    @Test
    fun `LanMeshProtocolAdapter discovers peers and delivers Cyrillic messages with real loopback TCP ACK`() = runBlocking {
        val aliceEvents = mutableListOf<TransportEvent>()
        val bobEvents = mutableListOf<TransportEvent>()

        val bob = LanMeshProtocolAdapter(
            accountId = AccountId("mesh-bob"),
            displayName = "Bob",
            directPeerHost = "",
            preferredPort = 0,
            scope = this,
        )
        val bobJob = launch { bob.events.collect { bobEvents += it } }
        bob.connect()
        val bobPort = (bob.connectionState.value as AdapterConnectionState.Online).selfAddress
            .substringAfter(":", "").substringBefore(")").toInt()
        assertTrue(bobPort > 0)

        val alice = LanMeshProtocolAdapter(
            accountId = AccountId("mesh-alice"),
            displayName = "Alice",
            directPeerHost = "127.0.0.1",
            preferredPort = bobPort,
            scope = this,
        )
        val aliceJob = launch { alice.events.collect { aliceEvents += it } }
        alice.connect()

        withTimeout(4_000) {
            while (aliceEvents.none { it is TransportEvent.RosterSynced && it.contacts.any { c -> c.peerId.rawAddress == "lan-bob" } }) {
                delay(30)
            }
        }

        val sendRes = alice.send(
            OutboundMessage(alice.accountId, PeerId(ProtocolId.MESH, "lan-bob"), ClientMessageId("mesh-msg-1"), "Привет по LAN Mesh без сервера!"),
        )
        assertTrue(sendRes.isSuccess)
        withTimeout(3_000) {
            while (aliceEvents.none { it is TransportEvent.MessageAcked && it.deliveredToClient }) delay(10)
        }

        val arrived = withTimeout(3_000) {
            while (bobEvents.none { it is TransportEvent.MessageArrived }) delay(20)
            bobEvents.first { it is TransportEvent.MessageArrived } as TransportEvent.MessageArrived
        }
        assertEquals("Привет по LAN Mesh без сервера!", arrived.text)

        alice.disconnect()
        bob.disconnect()
        aliceJob.cancel()
        bobJob.cancel()
    }

    private class FakeXmppSocket : TextSocket {
        private val incoming = Channel<String>(Channel.UNLIMITED)
        val written = mutableListOf<String>()
        var onClientWrite: ((String) -> Unit)? = null
        var sentSaslFeatures = false
        var sentBindFeatures = false
        override var isTls: Boolean = false
            private set
        override var isOpen: Boolean = true
            private set

        fun pushServer(data: String) {
            incoming.trySend(data)
        }

        override suspend fun readChunk(maxBytes: Int): String? =
            if (!isOpen) null else incoming.receiveCatching().getOrNull()

        override suspend fun write(text: String) {
            written += text
            onClientWrite?.invoke(text)
        }

        override suspend fun upgradeToTls(sniHost: String, port: Int) {
            isTls = true
        }

        override suspend fun close() {
            isOpen = false
            incoming.close()
        }
    }
}
